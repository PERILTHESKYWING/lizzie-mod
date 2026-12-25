#!/usr/bin/env python3
"""Turns a KataGo network (.bin.gz or .txt.gz, model versions 8 to 15) into the file lznet.c runs.

Convolution weights become int8 with one scale per output channel, so the 18-block HumanSL network
shrinks from 99 MB to about 28 MB. Everything small (normalisation, dense layers, the first
convolution) stays float32.

    convert_net.py b18c384nbt-humanv0.bin.gz human.lznet
"""
import gzip
import struct
import sys

import numpy as np

ACTIVATIONS = {"ACTIVATION_IDENTITY": 0, "ACTIVATION_RELU": 1, "ACTIVATION_MISH": 2}


class Reader:
    """KataGo's text header with raw float blocks (see cpp/neuralnet/desc.cpp in KataGo)."""

    def __init__(self, path):
        with gzip.open(path, "rb") as f:
            self.data = f.read()
        self.pos = 0
        self.binary = path.endswith(".bin.gz")

    def token(self):
        data, p = self.data, self.pos
        while data[p] in b" \n\t\r":
            p += 1
        end = p
        while data[end] not in b" \n\t\r":
            end += 1
        self.pos = end
        return data[p:end].decode()

    def int(self):
        return int(self.token())

    def float(self):
        return float(self.token())

    def floats(self, n):
        if self.binary:
            start = self.data.index(b"@BIN@", self.pos)
            if start - self.pos > 100:
                raise ValueError("float block not where it should be")
            values = np.frombuffer(self.data, dtype="<f4", count=n, offset=start + 5).copy()
            self.pos = start + 5 + 4 * n
        else:
            values = np.array([float(self.token()) for _ in range(n)], dtype=np.float32)
        if not np.isfinite(values).all():
            raise ValueError("network holds a value that is not finite")
        return values

    def conv(self):
        self.token()
        ky, kx, ic, oc, dy, dx = [self.int() for _ in range(6)]
        if ky != kx or dy != 1 or dx != 1:
            raise ValueError("only square, undilated convolutions are supported")
        return self.floats(ky * kx * ic * oc).reshape(ky, kx, ic, oc)

    def norm(self):
        self.token()
        n, eps = self.int(), self.float()
        has_scale, has_bias = self.int(), self.int()
        mean, var = self.floats(n), self.floats(n)
        scale = self.floats(n) if has_scale else np.ones(n, np.float32)
        bias = self.floats(n) if has_bias else np.zeros(n, np.float32)
        scale = scale / np.sqrt(var + eps)
        return scale, bias - scale * mean

    def activation(self, version):
        self.token()
        return ACTIVATIONS[self.token()] if version >= 11 else 1

    def norm_act(self, version):
        scale, bias = self.norm()
        return scale, bias, self.activation(version)

    def matmul(self):
        self.token()
        ic, oc = self.int(), self.int()
        return self.floats(ic * oc).reshape(ic, oc)

    def matbias(self):
        self.token()
        return self.floats(self.int())


def pad(n, to=16):
    return (n + to - 1) // to * to


class Writer:
    def __init__(self):
        self.out = bytearray()

    def ints(self, *values):
        self.out += struct.pack("<%di" % len(values), *values)

    def block(self, array):
        self.out += b"\0" * (-len(self.out) % 16)
        raw = array.tobytes()
        self.out += raw + b"\0" * (-len(raw) % 4)

    def norm_act(self, layer):
        scale, bias, act = layer
        n = pad(len(scale))
        self.ints(n, act)
        self.block(np.pad(scale, (0, n - len(scale))).astype("<f4"))
        self.block(np.pad(bias, (0, n - len(bias))).astype("<f4"))

    def conv(self, w):
        k, _, ic, oc = w.shape
        if k not in (1, 3):
            raise ValueError("only 1x1 and 3x3 convolutions are supported inside the net")
        w = np.pad(w, ((0, 0), (0, 0), (0, pad(ic) - ic), (0, pad(oc) - oc)))
        ic, oc = w.shape[2:]
        scale = np.abs(w).max(axis=(0, 1, 2)) / 127.0
        scale[scale == 0] = 1.0
        q = np.clip(np.rint(w / scale), -127, 127).astype(np.int8)
        self.ints(k, ic, oc)
        self.block(scale.astype("<f4"))
        # [oc / 16][ic][k * k][16]
        q = q.reshape(k * k, ic, oc // 16, 16).transpose(2, 1, 0, 3)
        self.block(np.ascontiguousarray(q))

    def dense(self, w, bias=None, act=0):
        ic, oc = w.shape
        width = pad(oc)
        self.ints(ic, width, act)
        self.block(np.pad(w, ((0, 0), (0, width - oc))).astype("<f4"))
        bias = np.zeros(oc, np.float32) if bias is None else bias
        self.block(np.pad(bias, (0, width - oc)).astype("<f4"))


def copy_blocks(r, w, version, count):
    for _ in range(count):
        kind = r.token()
        r.token()
        if kind == "ordinary_block":
            w.ints(0)
            w.norm_act(r.norm_act(version))
            w.conv(r.conv())
            w.norm_act(r.norm_act(version))
            w.conv(r.conv())
        elif kind == "gpool_block":
            pre, regular, pooled = r.norm_act(version), r.conv(), r.conv()
            pool_norm, bias = r.norm_act(version), r.matmul()
            w.ints(1, pooled.shape[3])
            w.norm_act(pre)
            w.conv(regular)
            w.conv(pooled)
            w.norm_act(pool_norm)
            w.dense(bias)
            w.norm_act(r.norm_act(version))
            w.conv(r.conv())
        elif kind == "nested_bottleneck_block":
            inner = r.int()
            w.ints(2, inner)
            w.norm_act(r.norm_act(version))
            w.conv(r.conv())
            copy_blocks(r, w, version, inner)
            w.norm_act(r.norm_act(version))
            w.conv(r.conv())
        else:
            raise ValueError("unsupported block kind: " + kind)


def convert(source, target):
    r, w = Reader(source), Writer()
    name, version, nin, nglobal = r.token(), r.int(), r.int(), r.int()
    if not 8 <= version <= 15:
        raise ValueError("unsupported model version %d" % version)
    multipliers = [r.float() for _ in range(7)] if version >= 13 else [20.0] * 4
    if multipliers[:4] != [20.0] * 4:
        raise ValueError("unexpected output multipliers %r" % multipliers)
    has_meta = 0
    if version >= 15:
        has_meta = r.int()
        if any(r.int() for _ in range(7)):
            raise ValueError("network uses an option this converter does not know")
    r.token()
    blocks, channels = r.int(), r.int()
    for _ in range(4):
        r.int()
    if version >= 15 and any(r.int() for _ in range(6)):
        raise ValueError("network uses a trunk option this converter does not know")
    first, global_mul = r.conv(), r.matmul()
    meta = None
    if has_meta:
        r.token()
        meta_inputs = r.int()
        meta = []
        for _ in range(2):
            mul, bias = r.matmul(), r.matbias()
            meta.append((mul, bias, r.activation(version)))
        meta.append((r.matmul(), None, 0))

    w.out += b"LZN1"
    w.ints(version, nin, nglobal, meta_inputs if meta else 0, pad(channels), blocks, 1)
    k, _, ic, oc = first.shape
    w.ints(k, ic, pad(oc))
    w.block(np.pad(first, ((0, 0), (0, 0), (0, 0), (0, pad(oc) - oc))).astype("<f4"))
    w.dense(global_mul)
    for layer in meta or []:
        # inputs are read by their exact count, so only outputs are padded; hidden sizes must fit
        if layer[0].shape[1] % 16:
            raise ValueError("metadata encoder width is not a multiple of 16")
        w.dense(*layer)
    copy_blocks(r, w, version, blocks)
    w.norm_act(r.norm_act(version))

    r.token()  # policy head
    p1, g1 = r.conv(), r.conv()
    g1_norm, bias_mul = r.norm_act(version), r.matmul()
    p1_norm, p2, pass_mul = r.norm_act(version), r.conv(), r.matmul()
    w.ints(g1.shape[3])
    w.conv(p1)
    w.conv(g1)
    w.norm_act(g1_norm)
    w.dense(bias_mul)
    w.norm_act(p1_norm)
    w.conv(p2)
    if version >= 15:
        bias, act = r.matbias(), r.activation(version)
        w.ints(2)
        w.dense(pass_mul, bias, act)
        w.dense(np.pad(second := r.matmul(), ((0, pad(second.shape[0]) - second.shape[0]), (0, 0))))
    else:
        w.ints(1)
        w.dense(pass_mul)

    r.token()  # value head
    v1, v1_norm = r.conv(), r.norm_act(version)
    v2, v2_bias, v2_act = r.matmul(), r.matbias(), r.activation(version)
    v3, v3_bias = r.matmul(), r.matbias()
    sv3, sv3_bias, own = r.matmul(), r.matbias(), r.conv()
    w.ints(v1.shape[3])
    w.conv(v1)
    w.norm_act(v1_norm)
    w.dense(v2, v2_bias, v2_act)
    grow = pad(v2.shape[1]) - v2.shape[1]
    w.dense(np.pad(v3, ((0, grow), (0, 0))), v3_bias)
    w.ints(sv3.shape[1])
    w.dense(np.pad(sv3, ((0, grow), (0, 0))), sv3_bias)
    w.conv(own)
    if r.data[r.pos :].strip():
        raise ValueError("data left over after the network")

    with open(target, "wb") as f:
        f.write(w.out)
    print("%s: version %d, %d blocks, %d channels, %.1f MB" % (
        name, version, blocks, channels, len(w.out) / 1e6))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    convert(sys.argv[1], sys.argv[2])
