#!/usr/bin/env bash
# Usage: keep-build.sh <ref> <file>...
# Replaces <ref> with a single commit that holds only these files.
set -euo pipefail
ref=$1
shift
dir=$(mktemp -d)
cp "$@" "$dir"
cd "$dir"
git init -q
git add .
git -c user.name=github-actions -c user.email=github-actions@users.noreply.github.com \
  commit -q -m "Android build $GITHUB_RUN_NUMBER from $GITHUB_SHA"
git push -q -f "https://x-access-token:$GITHUB_TOKEN@github.com/$GITHUB_REPOSITORY" "HEAD:$ref"
