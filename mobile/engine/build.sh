#!/bin/sh
# Builds web/lznet.wasm (plain SIMD) and web/lznet-relaxed.wasm (fused multiply-add, newer phones).
set -e
cd "$(dirname "$0")"
CC="${CC:-python3 -m ziglang cc}"
FLAGS="-target wasm32-freestanding -O3 -ffast-math -fno-builtin -nostdlib -fvisibility=hidden
  -Wall -Wno-unused-function -Wl,--no-entry -Wl,--export-dynamic -Wl,-z,stack-size=262144"
mkdir -p ../web/engine
$CC $FLAGS -msimd128 lznet.c lzfeatures.c -o ../web/engine/lznet.wasm
$CC $FLAGS -msimd128 -mrelaxed-simd lznet.c lzfeatures.c -o ../web/engine/lznet-relaxed.wasm
ls -l ../web/engine
