# ADR 0007 — Stable signing certificate for released debug APKs

## Status

Accepted

## Context

CI builds `assembleDebug` on a fresh GitHub-hosted runner and publishes `handnotes-debug.apk`.
Without a pre-existing `~/.android/debug.keystore`, AGP generates a new debug key on each runner,
so every release had a different signing certificate. Android rejects an update when the signing
certificate differs even if `versionCode` increased; installing v1.2.0 over v1.0.0 showed
"App not installed as package conflicts with an existing package."

The v1.0.0 and v1.2.0 certificates (`713b8a...` and `d45726...` SHA-256) were both generated on
ephemeral runners and their private keys were discarded, so they cannot be reused.

## Decision

- Keep one dedicated debug keystore for release builds in the GitHub Actions secret
  `HANDNOTES_DEBUG_KEYSTORE_BASE64`. The keystore file is never committed.
- On pushes to `main` and `v*` tags, CI materializes the keystore at
  `$HOME/.android/debug.keystore` before `:app:assembleDebug`. Pull-request builds use the
  runner-generated key and do not publish.
- CI checks the APK signer certificate against the `HANDNOTES_DEBUG_CERT_SHA256` repository
  variable before publishing. Rotation requires updating the secret and variable together with
  an ADR and an uninstall note in the release instructions.
- The artifact remains a debug-signed APK; this fixes update compatibility of the existing
  release channel, not production-key security.

## Consequences

- Releases share one certificate and install over previous releases without uninstalling.
- Users of v1.0.0 or v1.2.0 must uninstall once before installing 1.2.1. Images remain as plain
  files in the chosen SAF folder and are re-indexed after selecting it again; Room metadata,
  captions, tags, edited OCR text and preferences are cleared by the uninstall.
- A compromised or lost keystore forces a one-time uninstall for all users, so the secret should
  be retained in repository administration.
