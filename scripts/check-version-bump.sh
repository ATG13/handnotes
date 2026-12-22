#!/usr/bin/env bash
# Fails unless appVersionName advances (SemVer) and versionCode increases versus <base-ref>.
# The optional head ref defaults to WORKTREE (the checked-out files) for pre-commit checks.
set -euo pipefail

if [ "$#" -lt 1 ] || [ "$#" -gt 2 ]; then
  echo "Usage: $0 <base-ref> [head-ref|WORKTREE]" >&2
  exit 2
fi

base="$1"
head="${2:-WORKTREE}"
build_file="app/build.gradle.kts"

git rev-parse --verify "${base}^{commit}" >/dev/null
if [ "$head" != "WORKTREE" ]; then
  git rev-parse --verify "${head}^{commit}" >/dev/null
fi

build_file_at() {
  if [ "$1" = "WORKTREE" ]; then
    cat "$build_file"
  else
    git show "$1:$build_file"
  fi
}

version_name() {
  build_file_at "$1" | awk '
    /^val appVersionName = "[0-9]+\.[0-9]+\.[0-9]+"/ {
      line = $0
      sub(/^val appVersionName = "/, "", line)
      sub(/".*/, "", line)
      print line
      found = 1
      exit
    }
    /^[[:space:]]*versionName = "[0-9]+\.[0-9]+\.[0-9]+"/ {
      line = $0
      sub(/^[[:space:]]*versionName = "/, "", line)
      sub(/".*/, "", line)
      fallback = line
    }
    END {
      if (!found && fallback != "") print fallback
    }
  '
}

version_code() {
  build_file_at "$1" | awk '
    /^[[:space:]]*versionCode = [0-9]+/ {
      line = $0
      sub(/^.*versionCode = /, "", line)
      sub(/[^0-9].*$/, "", line)
      print line
      exit
    }
  '
}

base_name="$(version_name "$base")"
head_name="$(version_name "$head")"
base_code="$(version_code "$base")"
head_code="$(version_code "$head")"

if [ -z "$base_name" ] || [ -z "$base_code" ]; then
  echo "Could not read base app version from $base:$build_file" >&2
  exit 1
fi
if ! [[ "$head_name" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Head appVersionName must be SemVer MAJOR.MINOR.PATCH, got '${head_name}'" >&2
  exit 1
fi
if ! [[ "$head_code" =~ ^[0-9]+$ ]]; then
  echo "Head versionCode must be an integer, got '${head_code}'" >&2
  exit 1
fi

if [ "$head_code" -le "$base_code" ]; then
  echo "versionCode must increase: base ${base_code}, head ${head_code}" >&2
  exit 1
fi
if [ "$base_name" = "$head_name" ]; then
  echo "appVersionName must advance: base and head are both ${head_name}" >&2
  exit 1
fi
highest="$(printf '%s\n%s\n' "$base_name" "$head_name" | sort -V | tail -1)"
if [ "$highest" != "$head_name" ]; then
  echo "appVersionName must advance: base ${base_name}, head ${head_name}" >&2
  exit 1
fi

echo "App version bumped: ${base_name} (${base_code}) -> ${head_name} (${head_code})"
