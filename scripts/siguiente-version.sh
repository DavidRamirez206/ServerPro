#!/usr/bin/env bash
# Escribe la versión que toca publicar según los commits convencionales desde la última etiqueta, o nada si no toca.
#   feat!: o "BREAKING CHANGE:" -> 2.0.0    feat: -> 1.1.0    fix: o perf: -> 1.0.1    el resto no publica
set -euo pipefail

ultima=$(git describe --tags --abbrev=0 --match 'v[0-9]*.[0-9]*.[0-9]*' 2>/dev/null || true)
IFS=. read -r mayor menor parche <<< "${ultima#v}"
titulos=$(git log --format=%s ${ultima:+"$ultima"..}HEAD)
cuerpos=$(git log --format=%b ${ultima:+"$ultima"..}HEAD)

if grep -qE '^[a-z]+(\([^)]*\))?!: ' <<< "$titulos" || grep -qE '^BREAKING[ -]CHANGE: ' <<< "$cuerpos"; then
    echo "$((${mayor:-0} + 1)).0.0"
elif grep -qE '^feat(\([^)]*\))?: ' <<< "$titulos"; then
    echo "${mayor:-0}.$((${menor:-0} + 1)).0"
elif grep -qE '^(fix|perf)(\([^)]*\))?: ' <<< "$titulos"; then
    echo "${mayor:-0}.${menor:-0}.$((${parche:-0} + 1))"
fi
