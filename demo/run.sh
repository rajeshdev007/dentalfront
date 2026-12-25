#!/bin/sh
# Applies each demonstration to its own copy, builds it, and reports whether the build passed.
cd "$(dirname "$0")/.." || exit 1
ROOT=$PWD; WORK=$(mktemp -d); LOGS=${1:-$WORK/logs}; mkdir -p "$LOGS"
one() {
  name=$(basename "$1" .patch); copy=$WORK/$name; mkdir "$copy"
  tar -C "$ROOT" --exclude=./target --exclude=./.git -cf - . | tar -C "$copy" -xf -
  (cd "$copy" && patch -s -p1 < "$1" && mvn -q -o verify) > "$LOGS/$name.log" 2>&1 && result=PASSED || result=FAILED
  echo "$name: build $result"
}
n=0
for p in "$ROOT"/demo/*.patch; do
  one "$p" & n=$((n + 1)); [ $((n % 3)) -eq 0 ] && wait
done
wait
echo "Logs: $LOGS"
