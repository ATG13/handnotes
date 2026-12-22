# ADR 0006 — Version bump per change and one git worktree per change

## Status

Accepted

## Context

Every shipped change needs a distinguishable, installable app version, and parallel agent work
must not collide in the primary checkout on `main`. Handnotes is a local Android app whose APK
version is defined in `app/build.gradle.kts`, and the About section previously hardcoded its
version in a string resource.

## Decision

- Versioning is SemVer `MAJOR.MINOR.PATCH` with a monotonically increasing integer `versionCode`:
  - `MAJOR` for breaking storage/note-id/compatibility changes or a release milestone;
    reset `MINOR` and `PATCH`.
  - `MINOR` for user-visible features or behavior; reset `PATCH`.
  - `PATCH` for fixes, refactors, tooling, CI, docs, dependency updates and other internal changes.
- Every change bumps `versionCode` by exactly 1 and advances `appVersionName` in
  `app/build.gradle.kts`; `versionName` and the generated `settings_version` resource (shown in
  Settings → About) both derive from that value, so the UI cannot drift.
- `scripts/check-version-bump.sh` enforces the bump against a base ref; CI runs it on pull
  requests and pushes to `main`.
- Every change is developed and verified in its own git branch and worktree created from `main`
  (T3 Code project default: `defaultThreadEnvMode = worktree`). Only after verification passes is
  the branch fast-forward merged into `main`, then the worktree and branch are removed.

## Consequences

- `versionCode` is a reliable install/upgrade ordering across debug/release channels.
- Version bumps are visible in `git diff`, CI failures, and Settings → About; agents cannot forget
  the bump without failing CI.
- The primary checkout stays clean on `main`; parallel changes do not overwrite each other.
- Every change, including docs/tooling, consumes a version bump and a `versionCode`.
