#!/bin/bash
# Remove all build artifacts and generated firmware sources, restoring the
# repo to a pristine checkout. Local-only files are kept: local.properties,
# keystore.properties, IDE settings and the wp34s/ submodule checkout.
set -e
cd "$(dirname "$0")"

rm -fR build app/build app/.cxx .gradle
rm -fR patch/wp34s-build-*

(cd patch && ./clean_patch)

find . -path ./wp34s -prune -o -name .DS_Store -type f -delete

echo "clean: done"
