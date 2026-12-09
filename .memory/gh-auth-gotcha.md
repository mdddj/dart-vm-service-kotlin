---
name: gh-auth-gotcha
description: A stale GITHUB_TOKEN env var shadows the gh keyring login on this machine
type: reference
---

**Why**: `gh auth status` kept returning 401 even after `gh auth login`, because an exported
`GITHUB_TOKEN` in the shell overrides the token stored in the keyring.

**How to apply**: prefix GitHub CLI commands with `env -u GITHUB_TOKEN -u GH_TOKEN`, e.g.
`env -u GITHUB_TOKEN gh repo create ...`. With that, the keyring account `mdddj` works
(scopes: admin:public_key, gist, read:org, repo) and git push over SSH succeeds.

**Related**: [[dart-vm-kotlin-port]]
