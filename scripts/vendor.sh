#!/bin/sh
# Usage: scripts/vendor.sh <dir-containing-index.html>
# Downloads the pinned CDN scripts into <dir>/vendor and rewrites index.html to use them (offline-safe).
set -e
D="$1"; mkdir -p "$D/vendor"; i=0
for u in $(grep -oE 'src="https://(cdn\.tailwindcss\.com[^"]*|unpkg\.com/[^"]*)"' "$D/index.html" | sed 's/^src="//;s/"$//'); do
  i=$((i+1)); curl -fsSL "$u" -o "$D/vendor/lib$i.js"
  sed -i "s|$u|./vendor/lib$i.js|" "$D/index.html"
done
echo "vendored $i libraries"
