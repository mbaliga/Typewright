#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Builds the browser's compiler (fontc) and checker (Fontspector) into out/compile.wasm and out/check.wasm, which
# app-web's build copies beside its engine scripts.
#
#   native/web-engine/build.sh [--optional]
#
# Needs Rust (rustup reads rust-toolchain.toml). With --optional a machine without it gets a warning and no modules, and
# the web app says it was built without its compiler; without it that is an error.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"
if ! command -v cargo >/dev/null; then
  if [ "${1:-}" = "--optional" ]; then
    echo "warning: the browser engines were not built: cargo was not found." >&2
    exit 0
  fi
  echo "error: cargo was not found (install Rust from https://rustup.rs)." >&2
  exit 1
fi
mkdir -p out
for part in compile check; do
  cargo build --release --locked --target wasm32-wasip1 --no-default-features --features "$part"
  cp "${CARGO_TARGET_DIR:-target}/wasm32-wasip1/release/candlepunch_web_engine.wasm" "out/$part.wasm"
done
ls -l out
