#!/bin/sh
# Build markdown release notes from conventional-commit subjects.
#
# Usage: ./release-notes.sh [prev-ref] [ref]
#   prev-ref  start of the range (exclusive); empty = whole history
#   ref       end of the range; default HEAD
set -eu
cd "$(dirname "$0")"

PREV=${1:-}
REF=${2:-HEAD}
if [ -n "$PREV" ]; then
    RANGE="$PREV..$REF"
else
    RANGE="$REF"
fi

git log --no-merges --pretty=format:'%s' "$RANGE" | awk '
    /^feat(\([^)]*\))?!?:/ {
        sub(/^feat(\([^)]*\))?!?: */, "")
        feats = feats "- " $0 "\n"
        next
    }
    /^fix(\([^)]*\))?!?:/ {
        sub(/^fix(\([^)]*\))?!?: */, "")
        fixes = fixes "- " $0 "\n"
        next
    }
    {
        others = others "- " $0 "\n"
    }
    END {
        if (feats != "") printf "## Features\n\n%s", feats
        if (fixes != "") printf "\n## Fixes\n\n%s", fixes
        if (others != "") printf "\n## Other\n\n%s", others
    }
'