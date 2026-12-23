#!/usr/bin/env bash
# Descarga la lista de anuncios + contenido adulto de StevenBlack/hosts (licencia MIT)
# y la deja como un dominio por línea en los assets de la app.
set -euo pipefail
destino="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/dominios_bloqueados.txt"
tmp="$(mktemp)"
trap 'rm -f "$tmp" "$tmp.lista"' EXIT
curl -fsSL "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/porn/hosts" -o "$tmp"
awk '$1 == "0.0.0.0" && $2 ~ /^[A-Za-z0-9._-]+\.[A-Za-z0-9-]*[A-Za-z][A-Za-z0-9-]*$/ { print tolower($2) }' "$tmp" | LC_ALL=C sort -u > "$tmp.lista"
total="$(wc -l < "$tmp.lista")"
if [ "$total" -lt 50000 ]; then
    echo "La lista descargada parece incompleta ($total dominios); no se reemplaza." >&2
    exit 1
fi
mv "$tmp.lista" "$destino"
chmod 644 "$destino"
echo "$total dominios guardados en $destino"
