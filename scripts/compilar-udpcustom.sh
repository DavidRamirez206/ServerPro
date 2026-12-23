#!/usr/bin/env bash
# Compila el cliente de UDP Custom para Android. Lo llama Gradle: compilar-udpcustom.sh <carpeta del NDK> <salida>
# Usa Go 1.20 porque la versión de quic-go que necesita no admite otra; se descarga una vez en .gradle/.
set -euo pipefail
raiz=$(cd "$(dirname "$0")/.." && pwd)
ndk=$1 salida=$2 version=1.20.14
export GOPATH="$raiz/.gradle/gopath" GOCACHE="$raiz/.gradle/gocache" GOFLAGS="-mod=readonly -modcacherw"
unset GOROOT

if [[ -z "${GO:-}" ]]; then
  if [[ "$(uname -sm)" != "Linux x86_64" ]]; then
    echo "Instala Go $version y ponlo en la variable GO, por ejemplo GO=\$HOME/go$version/bin/go" >&2; exit 1
  fi
  carpeta="$raiz/.gradle/go-$version" GO="$raiz/.gradle/go-$version/go/bin/go"
  if [[ ! -x "$GO" ]]; then
    temporal=$(mktemp -d); trap 'rm -rf "$temporal"' EXIT
    curl -fsSL --retry 3 "https://go.dev/dl/go$version.linux-amd64.tar.gz" -o "$temporal/go.tgz"
    echo "ff445e48af27f93f66bd949ae060d97991c83e11289009d311f25426258f9c44  $temporal/go.tgz" | sha256sum -c - >/dev/null
    mkdir -p "$carpeta"; tar xzf "$temporal/go.tgz" -C "$carpeta"
  fi
fi

compiladores=("$ndk"/toolchains/llvm/prebuilt/*/bin)
compilar() { # <abi> <arquitectura de Go> <compilador de C>
  CGO_ENABLED=1 GOOS=android GOARCH=$2 GOARM=7 CC="${compiladores[0]}/$3" "$GO" build -C "$raiz/udpcustom" -trimpath \
    -ldflags '-s -w -extldflags=-Wl,-z,max-page-size=16384' -o "$salida/$1/libudpcustom.so" .
}
compilar arm64-v8a arm64 aarch64-linux-android26-clang
compilar armeabi-v7a arm armv7a-linux-androideabi26-clang
