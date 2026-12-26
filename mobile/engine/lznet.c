/*
 * lznet: a small, single-threaded KataGo network runner for phones.
 *
 * It runs the convolutional KataGo nets (model versions 8 to 15, the HumanSL net included) from the
 * compact file written by convert_net.py: weights are int8 per output channel, activations are
 * float32. One evaluation of the 18-block HumanSL net costs about 3.4 billion multiply-adds, so a
 * bot that looks once per move barely warms the phone.
 *
 * Layout: activations are [position][channel]. 3x3 convolutions use Winograd F(4x4, 3x3) and build
 * the transformed kernels on the fly, one block of 16 output channels at a time, so the whole model
 * stays at one byte per weight in memory.
 *
 * No libc: the same file builds for wasm32-freestanding and natively for the tests.
 */
#include <stddef.h>
#include <stdint.h>

#define API __attribute__((visibility("default")))
#define INLINE static inline __attribute__((always_inline))

typedef float f4 __attribute__((vector_size(16)));
typedef float f4u __attribute__((vector_size(16), aligned(4)));
typedef int32_t i4 __attribute__((vector_size(16)));
typedef int8_t b4 __attribute__((vector_size(4), aligned(1)));

INLINE f4 ld(const float *p) { return *(const f4u *)p; }
INLINE void st(float *p, f4 v) { *(f4u *)p = v; }
INLINE f4 sp(float x) { return (f4){x, x, x, x}; }
INLINE f4 sel(i4 m, f4 a, f4 b) { return (f4)(((i4)a & m) | ((i4)b & ~m)); }
INLINE f4 maxv(f4 a, f4 b) { return sel(a > b, a, b); }
INLINE f4 minv(f4 a, f4 b) { return sel(a < b, a, b); }
#if defined(__wasm_relaxed_simd__)
#define FMA(acc, a, b) ((f4)__builtin_wasm_relaxed_madd_f32x4((a), (b), (acc)))
#else
#define FMA(acc, a, b) ((acc) + (a) * (b))
#endif
INLINE f4 cvt8(const int8_t *p) { return __builtin_convertvector(*(const b4 *)p, f4); }

static inline float sqrtf_(float x) { return __builtin_sqrtf(x); }

/* ---- memory: a bump allocator over the wasm heap (or a static arena natively) ---- */
#ifdef __wasm__
extern unsigned char __heap_base;
static uintptr_t heap = 0;
API void *lz_alloc(size_t n) {
  if (!heap) heap = ((uintptr_t)&__heap_base + 63) & ~(uintptr_t)63;
  uintptr_t p = heap;
  heap = (heap + n + 63) & ~(uintptr_t)63;
  size_t need = (heap + 65535) >> 16, have = __builtin_wasm_memory_size(0);
  if (need > have && __builtin_wasm_memory_grow(0, need - have) == (size_t)-1) return 0;
  return (void *)p;
}
void *memset(void *d, int c, size_t n) {
  unsigned char *p = d;
  while (n--) *p++ = (unsigned char)c;
  return d;
}
void *memcpy(void *d, const void *s, size_t n) {
  unsigned char *p = d;
  const unsigned char *q = s;
  while (n--) *p++ = *q++;
  return d;
}
#else
#include <stdlib.h>
#include <string.h>
API void *lz_alloc(size_t n) {
  void *p = 0;
  return posix_memalign(&p, 64, n + 64) ? 0 : p;
}
#endif

/* ---- elementwise ---- */
INLINE f4 expv(f4 x) {
  x = maxv(minv(x, sp(20.0f)), sp(-80.0f));
  f4 z = x * sp(1.44269504088896341f);
  i4 k = __builtin_convertvector(z + sel(z < sp(0), sp(-0.5f), sp(0.5f)), i4);
  f4 n = __builtin_convertvector(k, f4);
  f4 r = x - n * sp(0.693359375f) + n * sp(2.12194440e-4f);
  f4 p = sp(1.9875691500e-4f);
  p = p * r + sp(1.3981999507e-3f);
  p = p * r + sp(8.3334519073e-3f);
  p = p * r + sp(4.1665795894e-2f);
  p = p * r + sp(1.6666665459e-1f);
  p = p * r + sp(5.0000001201e-1f);
  p = p * r * r + r + sp(1.0f);
  return p * (f4)((k + 127) << 23);
}

/* mish(x) = x tanh(ln(1 + e^x)) = x (e^2 + 2e) / (e^2 + 2e + 2) */
INLINE f4 mishv(f4 x) {
  f4 e = expv(x);
  f4 t = e * (e + sp(2.0f));
  return x * (t / (t + sp(2.0f)));
}

enum { ACT_ID = 0, ACT_RELU = 1, ACT_MISH = 2 };

/* out = act(in * scale + bias), rows of n channels (n is padded to a multiple of 4) */
static void norm_act(const float *in, float *out, int area, int n, const float *scale,
                     const float *bias, int act) {
  for (int p = 0; p < area; p++, in += n, out += n) {
    for (int c = 0; c < n; c += 4) {
      f4 v = ld(in + c) * ld(scale + c) + ld(bias + c);
      if (act == ACT_MISH) v = mishv(v);
      else if (act == ACT_RELU) v = maxv(v, sp(0));
      st(out + c, v);
    }
  }
}

/* ---- the one hot loop: out[t][0..16) += sum_k in[t][k] * w[k][0..16) ---- */
INLINE void gemm_n(const float *w, const float *in, int inStride, int k, float *out, int outStride,
                   const int n) {
  f4 a[5][4];
  for (int t = 0; t < n; t++)
    for (int v = 0; v < 4; v++) a[t][v] = sp(0);
  for (int i = 0; i < k; i++, w += 16) {
    f4 w0 = ld(w), w1 = ld(w + 4), w2 = ld(w + 8), w3 = ld(w + 12);
#pragma clang loop unroll(full)
    for (int t = 0; t < n; t++) {
      f4 x = sp(in[t * inStride + i]);
      a[t][0] = FMA(a[t][0], x, w0);
      a[t][1] = FMA(a[t][1], x, w1);
      a[t][2] = FMA(a[t][2], x, w2);
      a[t][3] = FMA(a[t][3], x, w3);
    }
  }
#pragma clang loop unroll(full)
  for (int t = 0; t < n; t++)
    for (int v = 0; v < 4; v++) st(out + t * outStride + 4 * v, a[t][v]);
}

static void gemm(const float *w, const float *in, int inStride, int k, float *out, int outStride,
                 int n) {
  while (n >= 5) {
    gemm_n(w, in, inStride, k, out, outStride, 5);
    in += 5 * inStride, out += 5 * outStride, n -= 5;
  }
  if (n == 4) gemm_n(w, in, inStride, k, out, outStride, 4);
  else if (n == 3) gemm_n(w, in, inStride, k, out, outStride, 3);
  else if (n == 2) gemm_n(w, in, inStride, k, out, outStride, 2);
  else if (n == 1) gemm_n(w, in, inStride, k, out, outStride, 1);
}

/* ---- scratch shared by every model ---- */
#define MAXC 512
static float *wblock, *wino_in, *wino_out;

/* 1x1 convolution. weights: int8 [oc / 16][ic][16] */
static void conv1(const float *in, float *out, int area, int ic, int oc, const float *scale,
                  const int8_t *w) {
  for (int ob = 0; ob < oc; ob += 16) {
    f4 s0 = ld(scale + ob), s1 = ld(scale + ob + 4), s2 = ld(scale + ob + 8),
       s3 = ld(scale + ob + 12);
    float *d = wblock;
    for (int i = 0; i < ic; i++, w += 16, d += 16) {
      st(d, cvt8(w) * s0);
      st(d + 4, cvt8(w + 4) * s1);
      st(d + 8, cvt8(w + 8) * s2);
      st(d + 12, cvt8(w + 12) * s3);
    }
    gemm(wblock, in, ic, ic, out + ob, oc, area);
  }
}

/* One dimension of the F(4,3) kernel transform: 3 values to 6. */
#define KT(a, b, c, o0, o1, o2, o3, o4, o5)                                    \
  {                                                                            \
    f4 s_ = ((a) + (c)) * sp(-1.0f / 6), m_ = (b) * sp(-1.0f / 6);             \
    f4 u_ = (a) * sp(1.0f / 24) + (c) * sp(1.0f / 6), v_ = (b) * sp(1.0f / 12); \
    o0 = (a) * sp(0.25f);                                                      \
    o1 = s_ + m_;                                                              \
    o2 = s_ - m_;                                                              \
    o3 = u_ + v_;                                                              \
    o4 = u_ - v_;                                                              \
    o5 = (c);                                                                  \
  }

/* weights: int8 [ic][9][16] of one output block; result [36][ic][16] */
static void kernel_transform(const int8_t *w, int ic, const float *scale) {
  for (int i = 0; i < ic; i++, w += 9 * 16) {
    for (int v = 0; v < 16; v += 4) {
      f4 s = ld(scale + v), g[3][3], h[6][3];
      for (int y = 0; y < 3; y++)
        for (int x = 0; x < 3; x++) g[y][x] = cvt8(w + (y * 3 + x) * 16 + v) * s;
      for (int x = 0; x < 3; x++)
        KT(g[0][x], g[1][x], g[2][x], h[0][x], h[1][x], h[2][x], h[3][x], h[4][x], h[5][x]);
      for (int y = 0; y < 6; y++) {
        f4 r[6];
        KT(h[y][0], h[y][1], h[y][2], r[0], r[1], r[2], r[3], r[4], r[5]);
        for (int x = 0; x < 6; x++) st(wblock + ((size_t)(y * 6 + x) * ic + i) * 16 + v, r[x]);
      }
    }
  }
}

#define IT(a0, a1, a2, a3, a4, a5, o0, o1, o2, o3, o4, o5)            \
  {                                                                   \
    f4 p_ = (a4)-sp(4.0f) * (a2), q_ = (a3)-sp(4.0f) * (a1);          \
    f4 r_ = (a4) - (a2), s_ = sp(2.0f) * ((a3) - (a1));               \
    o0 = sp(4.0f) * (a0)-sp(5.0f) * (a2) + (a4);                      \
    o1 = p_ + q_;                                                     \
    o2 = p_ - q_;                                                     \
    o3 = r_ + s_;                                                     \
    o4 = r_ - s_;                                                     \
    o5 = sp(4.0f) * (a1)-sp(5.0f) * (a3) + (a5);                      \
  }

#define OT(a0, a1, a2, a3, a4, a5, o0, o1, o2, o3)                    \
  {                                                                   \
    f4 p_ = (a1) + (a2), q_ = (a1) - (a2), r_ = (a3) + (a4), s_ = (a3) - (a4); \
    o0 = (a0) + p_ + r_;                                              \
    o1 = q_ + sp(2.0f) * s_;                                          \
    o2 = p_ + sp(4.0f) * r_;                                          \
    o3 = q_ + sp(8.0f) * s_ + (a5);                                   \
  }

/* 3x3 convolution with zero padding. weights: int8 [oc / 16][ic][9][16] */
static void conv3(const float *in, float *out, int size, int ic, int oc, const float *scale,
                  const int8_t *w) {
  static const float zeros[MAXC];
  const int nt = (size + 3) / 4, tiles = nt * nt;
  for (int ty = 0; ty < nt; ty++)
    for (int tx = 0; tx < nt; tx++) {
      const float *src[6][6];
      for (int y = 0; y < 6; y++)
        for (int x = 0; x < 6; x++) {
          int yy = ty * 4 + y - 1, xx = tx * 4 + x - 1;
          src[y][x] = (yy < 0 || xx < 0 || yy >= size || xx >= size)
                          ? zeros
                          : in + (size_t)(yy * size + xx) * ic;
        }
      float *dst = wino_in + (size_t)(ty * nt + tx) * ic;
      const size_t step = (size_t)tiles * ic;
      for (int c = 0; c < ic; c += 4) {
        f4 h[6][6];
        for (int x = 0; x < 6; x++) {
          f4 a0 = ld(src[0][x] + c), a1 = ld(src[1][x] + c), a2 = ld(src[2][x] + c),
             a3 = ld(src[3][x] + c), a4 = ld(src[4][x] + c), a5 = ld(src[5][x] + c);
          IT(a0, a1, a2, a3, a4, a5, h[0][x], h[1][x], h[2][x], h[3][x], h[4][x], h[5][x]);
        }
        for (int y = 0; y < 6; y++) {
          f4 r[6];
          IT(h[y][0], h[y][1], h[y][2], h[y][3], h[y][4], h[y][5], r[0], r[1], r[2], r[3], r[4],
             r[5]);
          for (int x = 0; x < 6; x++) st(dst + (y * 6 + x) * step + c, r[x]);
        }
      }
    }
  for (int ob = 0; ob < oc; ob += 16, w += (size_t)ic * 9 * 16) {
    kernel_transform(w, ic, scale + ob);
    for (int f = 0; f < 36; f++)
      gemm(wblock + (size_t)f * ic * 16, wino_in + (size_t)f * tiles * ic, ic, ic,
           wino_out + (size_t)f * tiles * 16, 16, tiles);
    for (int ty = 0; ty < nt; ty++)
      for (int tx = 0; tx < nt; tx++) {
        const float *s = wino_out + (size_t)(ty * nt + tx) * 16;
        for (int v = 0; v < 16; v += 4) {
          f4 h[4][6];
          for (int x = 0; x < 6; x++) {
#define S(y) ld(s + (size_t)((y) * 6 + x) * tiles * 16 + v)
            f4 a0 = S(0), a1 = S(1), a2 = S(2), a3 = S(3), a4 = S(4), a5 = S(5);
#undef S
            OT(a0, a1, a2, a3, a4, a5, h[0][x], h[1][x], h[2][x], h[3][x]);
          }
          for (int y = 0; y < 4; y++) {
            int yy = ty * 4 + y;
            if (yy >= size) break;
            f4 r[4];
            OT(h[y][0], h[y][1], h[y][2], h[y][3], h[y][4], h[y][5], r[0], r[1], r[2], r[3]);
            for (int x = 0; x < 4 && tx * 4 + x < size; x++)
              st(out + (size_t)(yy * size + tx * 4 + x) * oc + ob + v, r[x]);
          }
        }
      }
  }
}

/* The first convolution: any odd kernel, inputs are mostly zero. weights: float [k*k][ic][oc] */
static void conv_sparse(const float *in, float *out, int size, int k, int ic, int oc,
                        const float *w) {
  const int r = k / 2;
  for (int i = 0; i < size * size * oc; i += 4) st(out + i, sp(0));
  for (int y = 0; y < size; y++)
    for (int x = 0; x < size; x++)
      for (int i = 0; i < ic; i++) {
        float v = in[(y * size + x) * ic + i];
        if (v == 0) continue;
        for (int dy = -r; dy <= r; dy++)
          for (int dx = -r; dx <= r; dx++) {
            int oy = y - dy, ox = x - dx;
            if (oy < 0 || ox < 0 || oy >= size || ox >= size) continue;
            const float *ww = w + (size_t)(((dy + r) * k + dx + r) * ic + i) * oc;
            float *o = out + (size_t)(oy * size + ox) * oc;
            for (int c = 0; c < oc; c += 4) st(o + c, ld(o + c) + sp(v) * ld(ww + c));
          }
      }
}

/* KataGo's global pooling: the mean, the mean scaled by board size, and the maximum. The value head
 * takes a second board size term instead of the maximum. */
static void gpool(const float *in, int area, int stride, int n, float *out, int valueHead) {
  for (int c = 0; c < n; c++) {
    float sum = 0, mx = -1e30f;
    for (int p = 0; p < area; p++) {
      float v = in[p * stride + c];
      sum += v;
      if (v > mx) mx = v;
    }
    float mean = sum / area, wide = (sqrtf_((float)area) - 14.0f) * 0.1f;
    out[c] = mean;
    out[n + c] = mean * wide;
    out[2 * n + c] = valueHead ? mean * (wide * wide - 0.1f) : mx;
  }
}

/* ---- the model file, read in the order it is run ---- */
typedef struct {
  const unsigned char *p;
} Rd;
INLINE int ri(Rd *r) {
  int v = *(const int *)r->p;
  r->p += 4;
  return v;
}
INLINE const void *rb(Rd *r, size_t bytes) {
  r->p = (const unsigned char *)(((uintptr_t)r->p + 15) & ~(uintptr_t)15);
  const void *q = r->p;
  r->p += (bytes + 3) & ~(size_t)3;
  return q;
}

typedef struct {
  const unsigned char *base;
  int version, nin, nglobal, nmeta, channels, blocks, policyChannels;
  size_t body;
} Model;

#define MAX_MODELS 4
static Model models[MAX_MODELS];
static int nmodels;
static float *trunk, *t1, *t2, *t3, *vec, *vec2;

/* Scratch rows: 361 positions of at most MAXC channels. */
static int rooms(void) {
  if (trunk) return 1;
  const size_t rows = 361 * MAXC * sizeof(float);
  trunk = lz_alloc(rows), t1 = lz_alloc(rows), t2 = lz_alloc(rows), t3 = lz_alloc(rows);
  vec = lz_alloc(4 * MAXC * sizeof(float)), vec2 = lz_alloc(4 * MAXC * sizeof(float));
  wblock = lz_alloc((size_t)36 * MAXC * 16 * sizeof(float));
  wino_in = lz_alloc((size_t)36 * 25 * MAXC * sizeof(float));
  wino_out = lz_alloc((size_t)36 * 25 * 16 * sizeof(float));
  return wino_out != 0;
}

/* Returns the model's handle, or -1. */
API int lz_load(const unsigned char *data) {
  Rd r = {data};
  if (ri(&r) != 0x314e5a4c || nmodels >= MAX_MODELS) return -1; /* "LZN1" */
  Model *m = &models[nmodels];
  m->base = data;
  m->version = ri(&r), m->nin = ri(&r), m->nglobal = ri(&r), m->nmeta = ri(&r);
  m->channels = ri(&r), m->blocks = ri(&r), m->policyChannels = ri(&r);
  m->body = (size_t)(r.p - data);
  if (m->channels > MAXC) return -1;
  if (!rooms()) return -1;
  return nmodels++;
}

static void run_norm(Rd *r, const float *in, float *out, int area) {
  int n = ri(r), act = ri(r);
  const float *scale = rb(r, n * 4), *bias = rb(r, n * 4);
  norm_act(in, out, area, n, scale, bias, act);
}

/* Returns the (padded) number of output channels. */
static int run_conv(Rd *r, const float *in, float *out, int size) {
  int k = ri(r), ic = ri(r), oc = ri(r);
  const float *scale = rb(r, oc * 4);
  const int8_t *w = rb(r, (size_t)k * k * ic * oc);
  if (k == 1) conv1(in, out, size * size, ic, oc, scale, w);
  else conv3(in, out, size, ic, oc, scale, w);
  return oc;
}

/* out = in * W + bias, then the activation */
static int run_dense(Rd *r, const float *in, float *out) {
  int ic = ri(r), oc = ri(r), act = ri(r);
  const float *w = rb(r, (size_t)ic * oc * 4), *bias = rb(r, oc * 4);
  for (int c = 0; c < oc; c += 4) st(out + c, ld(bias + c));
  for (int i = 0; i < ic; i++, w += oc)
    if (in[i] != 0)
      for (int c = 0; c < oc; c += 4) st(out + c, ld(out + c) + sp(in[i]) * ld(w + c));
  for (int c = 0; act && c < oc; c += 4)
    st(out + c, act == ACT_MISH ? mishv(ld(out + c)) : maxv(ld(out + c), sp(0)));
  return oc;
}

static void add_rows(float *x, const float *row, int area, int n) {
  for (int p = 0; p < area; p++, x += n)
    for (int c = 0; c < n; c += 4) st(x + c, ld(x + c) + ld(row + c));
}
static void add_to(float *x, const float *y, size_t n) {
  for (size_t i = 0; i < n; i += 4) st(x + i, ld(x + i) + ld(y + i));
}

static void run_blocks(Rd *r, int count, float *x, int size, int depth) {
  const int area = size * size;
  float *a = t2, *b = t3;
  for (int i = 0; i < count; i++) {
    int kind = ri(r);
    if (kind == 2) { /* nested bottleneck */
      int inner = ri(r);
      run_norm(r, x, a, area);
      run_conv(r, a, t1, size);
      run_blocks(r, inner, t1, size, depth + 1);
      run_norm(r, t1, a, area);
      int oc = run_conv(r, a, b, size);
      add_to(x, b, (size_t)area * oc);
    } else if (kind == 1) { /* global pooling */
      int real = ri(r);
      run_norm(r, x, a, area);
      int rc = run_conv(r, a, b, size);
      /* the pooled half reuses the winograd input buffer as its rows */
      float *g = wino_in + (size_t)36 * 25 * (MAXC - 64);
      int gc = run_conv(r, a, g, size);
      run_norm(r, g, g, area);
      gpool(g, area, gc, real, vec, 0);
      run_dense(r, vec, vec2);
      add_rows(b, vec2, area, rc);
      run_norm(r, b, a, area);
      int oc = run_conv(r, a, b, size);
      add_to(x, b, (size_t)area * oc);
    } else {
      run_norm(r, x, a, area);
      run_conv(r, a, b, size);
      run_norm(r, b, a, area);
      int oc = run_conv(r, a, b, size);
      add_to(x, b, (size_t)area * oc);
    }
  }
}

/* A 1x1 convolution at the start of a head, or its rows where the graphics chip has made them. */
static int head_conv(Rd *r, const float *in, float *out, int size, const float **given) {
  if (!*given) return run_conv(r, in, out, size);
  int k = ri(r), ic = ri(r), oc = ri(r);
  rb(r, oc * 4), rb(r, (size_t)k * k * ic * oc);
  const size_t n = (size_t)size * size * oc;
  for (size_t i = 0; i < n; i += 4) st(out + i, ld(*given + i));
  *given += n;
  return oc;
}

/* What becomes of the trunk's last rows; see lz_run for `out`. */
static void run_heads(Rd *r, const float *in, int size, const float *given, float *out) {
  const int area = size * size;

  /* policy head */
  int g = ri(r);
  int pc = head_conv(r, in, t1, size, &given);
  int gc = head_conv(r, in, t2, size, &given);
  run_norm(r, t2, t2, area);
  gpool(t2, area, gc, g, vec, 0);
  run_dense(r, vec, vec2);
  add_rows(t1, vec2, area, pc);
  run_norm(r, t1, t1, area);
  int oc = run_conv(r, t1, t2, size);
  for (int p = 0; p < area; p++) out[p] = t2[p * oc];
  int passLayers = ri(r);
  run_dense(r, vec, vec2);
  if (passLayers == 2) {
    run_dense(r, vec2, vec);
    out[area] = vec[0];
  } else out[area] = vec2[0];

  /* value head */
  g = ri(r);
  gc = head_conv(r, in, t1, size, &given);
  run_norm(r, t1, t1, area);
  gpool(t1, area, gc, g, vec, 1);
  run_dense(r, vec, vec2);
  run_dense(r, vec2, vec);
  for (int i = 0; i < 3; i++) out[area + 1 + i] = vec[i];
  int nsv = ri(r);
  run_dense(r, vec2, vec);
  for (int i = 0; i < 6; i++) out[area + 4 + i] = i < nsv ? vec[i] : 0;
  oc = run_conv(r, t1, t2, size);
  for (int p = 0; p < area; p++) out[area + 10 + p] = t2[p * oc];
}

/*
 * Runs one position.
 *   spatial  [size*size][nin] features, global [nglobal], meta [nmeta] or null
 *   out      policy logits [size*size], pass logit, win/loss/no-result logits [3],
 *            score mean, score stdev, lead, time, two short-term errors [6], ownership [size*size]
 */
API void lz_run(int handle, int size, const float *spatial, const float *global, const float *meta,
                float *out) {
  const Model *m = &models[handle];
  const int area = size * size;
  Rd r = {m->base + m->body};
  {
    int k = ri(&r), ic = ri(&r), oc = ri(&r);
    conv_sparse(spatial, trunk, size, k, ic, oc, rb(&r, (size_t)k * k * ic * oc * 4));
  }
  run_dense(&r, global, vec);
  add_rows(trunk, vec, area, m->channels);
  if (m->nmeta) {
    run_dense(&r, meta, vec);
    run_dense(&r, vec, vec2);
    run_dense(&r, vec2, vec);
    add_rows(trunk, vec, area, m->channels);
  }
  run_blocks(&r, m->blocks, trunk, size, 0);
  run_norm(&r, trunk, trunk, area);
  run_heads(&r, trunk, size, 0, out);
}

/*
 * What the whole board adds to every point of the trunk, for a trunk that runs elsewhere.
 *   part     the model file from the first dense layer on; as far from a multiple of 16 as in the file
 *   out      one row of the trunk's channels
 */
API int lz_start(const unsigned char *part, const float *global, const float *meta, float *out) {
  if (!rooms()) return -1;
  Rd r = {part};
  int n = run_dense(&r, global, out);
  if (meta) {
    run_dense(&r, meta, vec);
    run_dense(&r, vec, vec2);
    run_dense(&r, vec2, vec);
    add_to(out, vec, n);
  }
  return n;
}

/*
 * The heads of one position whose trunk ran elsewhere.
 *   tail     the model file from the policy head on, at an address that is as far from a multiple of
 *            16 as it was in the file
 *   given    the rows of the first convolutions: both of the policy head, then the value head's
 */
API int lz_heads(const unsigned char *tail, int size, const float *given, float *out) {
  if (!rooms()) return -1;
  Rd r = {tail};
  run_heads(&r, 0, size, given, out);
  return 0;
}
