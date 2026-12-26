/*
 * The board side of lznet: KataGo's version 7 input features (stones, liberties, history, ladders,
 * area) and the board symmetries. Included by the build next to lznet.c.
 *
 * Boards arrive as size*size bytes, 0 empty, 1 black, 2 white, row by row from the top left.
 */
#include <stddef.h>
#include <stdint.h>

#define API __attribute__((visibility("default")))
void lz_run(int handle, int size, const float *spatial, const float *global, const float *meta,
            float *out);
void *lz_alloc(size_t n);

#define W 21
#define CELLS (W * W)
#define WALL 3
static const int DIR[4] = {-W, 1, W, -1};

typedef struct {
  uint8_t c[CELLS];
  int ko;
} Board;

static int cell(int size, int pos) { return (pos / size + 1) * W + pos % size + 1; }
static int posOf(int size, int cl) { return (cl / W - 1) * size + cl % W - 1; }

static void load(Board *b, const uint8_t *stones, int size, int ko) {
  for (int i = 0; i < CELLS; i++) b->c[i] = WALL;
  for (int p = 0; p < size * size; p++) b->c[cell(size, p)] = stones[p];
  b->ko = ko < 0 ? 0 : cell(size, ko);
}

static uint16_t mark[CELLS];
static uint16_t stamp;
static uint16_t next_stamp(void) {
  if (++stamp == 0) {
    for (int i = 0; i < CELLS; i++) mark[i] = 0;
    stamp = 1;
  }
  return stamp;
}

/* Stones of the group at `at` into group (may be null) and its liberties into libs (may be null). */
static int group_of(const Board *b, int at, int *group, int *ngroup, int *libs, int maxLibs) {
  static int stack[CELLS];
  uint16_t s = next_stamp();
  int top = 0, stones = 0, nl = 0;
  uint8_t col = b->c[at];
  stack[top++] = at;
  mark[at] = s;
  while (top) {
    int p = stack[--top];
    if (group) group[stones] = p;
    stones++;
    for (int d = 0; d < 4; d++) {
      int q = p + DIR[d];
      if (mark[q] == s) continue;
      if (b->c[q] == col) mark[q] = s, stack[top++] = q;
      else if (b->c[q] == 0) {
        mark[q] = s;
        if (nl < maxLibs) libs[nl] = q;
        nl++;
      }
    }
  }
  if (ngroup) *ngroup = stones;
  return nl;
}

static int liberties(const Board *b, int at) { return group_of(b, at, 0, 0, 0, 0); }

/* Plays without suicide. Returns 0 when illegal (the board is then untouched). */
static int play(Board *b, int at, int col) {
  static int group[CELLS];
  if (b->c[at] != 0 || at == b->ko) return 0;
  int opp = 3 - col, taken = 0, lastTaken = 0;
  b->c[at] = (uint8_t)col;
  for (int d = 0; d < 4; d++) {
    int q = at + DIR[d];
    if (b->c[q] != opp) continue;
    int n;
    if (group_of(b, q, group, &n, 0, 0) == 0) {
      for (int i = 0; i < n; i++) b->c[group[i]] = 0;
      taken += n;
      lastTaken = q;
    }
  }
  int n;
  int libs = group_of(b, at, 0, &n, 0, 0);
  if (libs == 0) {
    b->c[at] = 0;
    return 0;
  }
  b->ko = (taken == 1 && n == 1 && libs == 1) ? lastTaken : 0;
  return 1;
}

/* ---- ladders, as KataGo reads them ---- */
#define DEPTH 200
static Board levels[DEPTH + 2];
static int nodes;

/* Is the group at `at` (one or two liberties) captured in a ladder? `run` = its owner moves. */
static int captured(int level, int at, int run) {
  Board *b = &levels[level];
  int col = b->c[at], opp = 3 - col;
  int libs[3], group[CELLS], ng;
  int nl = group_of(b, at, group, &ng, libs, 3);
  if (!run && nl <= 1) return 1;
  if (!run && nl >= 3) return 0;
  if (run && nl >= 2) return 0;
  if (run && b->ko && level > 0) return 0;
  if (level >= DEPTH || nodes > 25000) return 0;
  Board *nb = &levels[level + 1];
  if (run) {
    /* captures of attackers in atari around the group, then the last liberty */
    int moves[24], nm = 0;
    for (int i = 0; i < ng; i++)
      for (int d = 0; d < 4; d++) {
        int q = group[i] + DIR[d], l[1];
        if (b->c[q] != opp || group_of(b, q, 0, 0, l, 1) != 1) continue;
        int dup = 0;
        for (int k = 0; k < nm; k++) dup |= moves[k] == l[0];
        if (!dup && nm < 23) moves[nm++] = l[0];
      }
    int dup = 0;
    for (int k = 0; k < nm; k++) dup |= moves[k] == libs[0];
    if (!dup && nl == 1) moves[nm++] = libs[0];
    for (int k = 0; k < nm; k++) {
      *nb = *b;
      if (level == 0) nb->ko = 0;
      if (!play(nb, moves[k], col)) continue;
      nodes++;
      if (!captured(level + 1, at, 0)) return 0;
    }
    return 1;
  }
  for (int k = 0; k < 2; k++) {
    *nb = *b;
    if (!play(nb, libs[k], opp)) continue;
    nodes++;
    if (captured(level + 1, at, 1)) return 1;
  }
  return 0;
}

/* Marks every stone of a laddered group; workingMoves may be null. */
static void ladders(const Board *b, int size, int opp, float *f, int nf, int plane, int movePlane) {
  static uint8_t done[CELLS];
  static int group[CELLS];
  for (int i = 0; i < CELLS; i++) done[i] = 0;
  for (int p = 0; p < size * size; p++) {
    int at = cell(size, p), col = b->c[at];
    if (col == 0 || done[at]) continue;
    int n, libs[3];
    int nl = group_of(b, at, group, &n, libs, 3);
    for (int i = 0; i < n; i++) done[group[i]] = 1;
    if (nl > 2) continue;
    int caught = 0, works[2] = {0, 0};
    nodes = 0;
    levels[0] = *b;
    if (nl == 1) caught = captured(0, at, 1);
    else
      for (int k = 0; k < 2; k++) {
        levels[0] = *b;
        if (!play(&levels[0], libs[k], 3 - col)) continue;
        works[k] = captured(0, at, 1);
        caught |= works[k];
      }
    if (!caught) continue;
    for (int i = 0; i < n; i++) f[posOf(size, group[i]) * nf + plane] = 1;
    if (movePlane && col == opp && nl == 2)
      for (int k = 0; k < 2; k++)
        if (works[k]) f[posOf(size, libs[k]) * nf + movePlane] = 1;
  }
}

/* ---- area: pass-alive groups with what they enclose, one-coloured regions, stones ---- */
static void area_for(const Board *b, int size, int pla, uint8_t *owner) {
  static int16_t region[CELLS], chain[CELLS];
  static int stack[CELLS], list[CELLS];
  static uint8_t alive[CELLS], regionOk[CELLS];
  int nr = 0, nc = 0;
  for (int i = 0; i < CELLS; i++) region[i] = chain[i] = -1;
  for (int p = 0; p < size * size; p++) {
    int at = cell(size, p);
    int own = b->c[at] == pla;
    int16_t *id = own ? chain : region;
    if (id[at] >= 0) continue;
    int top = 0, label = own ? nc++ : nr++;
    stack[top++] = at;
    id[at] = (int16_t)label;
    while (top) {
      int s = stack[--top];
      for (int d = 0; d < 4; d++) {
        int q = s + DIR[d];
        if (b->c[q] == WALL || (b->c[q] == pla) != own || id[q] >= 0) continue;
        id[q] = (int16_t)label;
        stack[top++] = q;
      }
    }
  }
  for (int i = 0; i < nc; i++) alive[i] = 1;
  for (int i = 0; i < nr; i++) regionOk[i] = 1;
  /* Benson: a chain lives with two vital regions; a region counts while all its chains live. */
  for (int changed = 1; changed;) {
    changed = 0;
    for (int c = 0; c < nc; c++) {
      if (!alive[c]) continue;
      int vital = 0;
      for (int r = 0; r < nr && vital < 2; r++) {
        if (!regionOk[r]) continue;
        int touches = 0, isVital = 1;
        for (int p = 0; p < size * size && isVital; p++) {
          int at = cell(size, p);
          if (region[at] != r) continue;
          int adj = 0;
          for (int d = 0; d < 4; d++) adj |= chain[at + DIR[d]] == c;
          touches |= adj;
          if (b->c[at] == 0 && !adj) isVital = 0;
        }
        if (touches && isVital) vital++;
      }
      if (vital < 2) alive[c] = 0, changed = 1;
    }
    for (int p = 0; p < size * size; p++) {
      int at = cell(size, p);
      if (region[at] < 0) continue;
      for (int d = 0; d < 4; d++) {
        int c = chain[at + DIR[d]];
        if (c >= 0 && !alive[c] && regionOk[region[at]]) regionOk[region[at]] = 0, changed = 1;
      }
    }
  }
  for (int r = 0; r < nr; r++) {
    int n = 0, opp = 0, border = 0, inner = 0;
    for (int p = 0; p < size * size; p++) {
      int at = cell(size, p);
      if (region[at] != r) continue;
      list[n++] = p;
      opp |= b->c[at] == 3 - pla;
      int adj = 0;
      for (int d = 0; d < 4; d++) adj |= chain[at + DIR[d]] >= 0;
      border |= adj;
      inner += !adj;
    }
    if (border && (!opp || (regionOk[r] && inner < 2)))
      for (int i = 0; i < n; i++) owner[list[i]] = (uint8_t)pla;
  }
  for (int p = 0; p < size * size; p++) {
    int c = chain[cell(size, p)];
    if (c >= 0 && alive[c]) owner[p] = (uint8_t)pla;
  }
}

/* Who owns each point if the game stopped now: 0 nobody, 1 black, 2 white. */
API void lz_area(const uint8_t *stones, int size, uint8_t *owner) {
  static Board b;
  load(&b, stones, size, -1);
  for (int p = 0; p < size * size; p++) owner[p] = 0;
  area_for(&b, size, 1, owner);
  area_for(&b, size, 2, owner);
  for (int p = 0; p < size * size; p++)
    if (!owner[p]) owner[p] = stones[p];
}

static int symmetric(int size, int pos, int sym) {
  int x = pos % size, y = pos / size;
  if (sym & 1) y = size - 1 - y;
  if (sym & 2) x = size - 1 - x;
  if (sym & 4) {
    int t = x;
    x = y, y = t;
  }
  return y * size + x;
}

enum { NF = 22, NG = 19 };

/*
 * What the network is told of one position.
 *   stones   three boards of size*size bytes: now, one move ago, two moves ago
 *   moves    the last five moves, newest first: a point, -1 for a pass, -2 for none
 *   ko       the point the side to move may not retake, or -1
 *   komi     white's komi; territory: 0 area scoring, 1 territory scoring with seki tax
 *   out, g   the features of each point, turned by `sym`, and those of the whole board
 */
API void lz_features(int size, const uint8_t *stones, const int *moves, int ko, int toMove,
                     float komi, int territory, int sym, float *out, float *g) {
  static float *turned;
  static Board now, prev, prev2;
  static uint8_t owner[361];
  const int area = size * size, opp = 3 - toMove;
  if (!turned) turned = lz_alloc(361 * NF * 4);
  float *f = sym ? turned : out;
  for (int i = 0; i < area * NF; i++) f[i] = 0;
  for (int i = 0; i < NG; i++) g[i] = 0;
  load(&now, stones, size, ko);
  for (int p = 0; p < area; p++) {
    float *r = f + p * NF;
    int at = cell(size, p);
    r[0] = 1;
    if (!now.c[at]) continue;
    r[now.c[at] == toMove ? 1 : 2] = 1;
    int l = liberties(&now, at);
    if (l <= 3) r[2 + l] = 1;
  }
  if (ko >= 0) f[ko * NF + 6] = 1;
  int turns = 0;
  for (int i = 0; i < 5 && moves[i] != -2; i++, turns++) {
    if (moves[i] == -1) g[i] = 1;
    else f[moves[i] * NF + 9 + i] = 1;
  }
  load(&prev, turns < 1 ? stones : stones + area, size, -1);
  load(&prev2, turns < 1 ? stones : turns < 2 ? stones + area : stones + 2 * area, size, -1);
  ladders(&now, size, opp, f, NF, 14, 17);
  ladders(&prev, size, opp, f, NF, 15, 0);
  ladders(&prev2, size, opp, f, NF, 16, 0);
  float selfKomi = toMove == 2 ? komi : -komi;
  if (!territory) {
    lz_area(stones, size, owner);
    for (int p = 0; p < area; p++)
      if (owner[p]) f[p * NF + (owner[p] == toMove ? 18 : 19)] = 1;
    /* how much the exact komi matters, by its parity (KataGo's triangle wave) */
    float base = area % 2 == 0 ? __builtin_floorf(selfKomi / 2) * 2
                               : __builtin_floorf((selfKomi - 1) / 2) * 2 + 1;
    float d = selfKomi - base;
    g[18] = d < 0.5f ? d : d < 1.5f ? 1 - d : d - 2;
  } else {
    g[9] = 1;
    g[10] = 1;
  }
  g[5] = selfKomi / 20;
  g[14] = moves[0] == -1;
  if (sym)
    for (int p = 0; p < area; p++)
      for (int k = 0; k < NF; k++) out[symmetric(size, p, sym) * NF + k] = f[p * NF + k];
}

/* The answers of the network in the board's own orientation. */
API void lz_turn_back(int size, int sym, const float *raw, float *out) {
  const int area = size * size;
  for (int p = 0; p < area; p++) {
    int q = symmetric(size, p, sym);
    out[p] = raw[q];
    out[area + 10 + p] = raw[area + 10 + q];
  }
  for (int i = area; i < area + 10; i++) out[i] = raw[i];
}

/* Evaluates one position: lz_features and lz_run, with `out` in the board's own orientation. */
API void lz_eval(int handle, int size, const uint8_t *stones, const int *moves, int ko, int toMove,
                 float komi, int territory, const float *meta, int sym, float *out) {
  static float *f, *g, *raw;
  if (!f) f = lz_alloc(361 * NF * 4), g = lz_alloc(NG * 4), raw = lz_alloc(800 * 4);
  lz_features(size, stones, moves, ko, toMove, komi, territory, sym, f, g);
  lz_run(handle, size, f, g, meta, raw);
  lz_turn_back(size, sym, raw, out);
}
