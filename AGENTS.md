# Agent Instructions

## Git

- Work directly on the `main` branch. Do not create a separate agent branch.
- Always commit and push changes to `main`.
- Commit and push as Freebuff, not as Fractal420. Use the author name `Freebuff` and the email `noreply@freebuff.com`.
- Do not change the Git user to Fractal420 for commits in this repository.

## Plugins

- Each plugin lives in `plugins/<name>/` with a `manifest.json`.
- JS/TS plugins put their entry at `plugins/<name>/js/index.ts` and have a `tsconfig.json` that extends `../../tsconfig.base.json`.
- The manifest `id` uses the `fractal420.` prefix, and `author` is `Fractal420 (https://github.com/Fractal420 "GitHub")`.
- When you add a plugin, add it to the README table under **Original**.
- When you change a plugin, raise its `version` in `manifest.json` (for example `1.0.0` to `1.0.1`). The release workflow only publishes a version that is not in the pool yet. A code change with the same version publishes nothing.
- Do not change a plugin `id` after it is published. Valenced uses the `id` to track installs and updates.

## Build and release

- GitHub Actions builds and publishes. Do not run `./gradlew packageAllPlugins` on Termux; the Valenced build tool needs `@swc/core`, which has no Android build.
- Every push to `main` runs the **Release plugins** workflow. It builds new plugin versions, puts the ZIPs in `pool/` on the `gh-pages` branch, and updates `index.json`.
- The repository URL for Valenced is `https://fractal420.github.io/Fractal42O-Plugins-for-Valenced/`.
- To test a change, push to `main`, then refresh the repository in Valenced and update the plugin.
- The release workflow needs the `READ_PACKAGES_TOKEN` secret (classic token with `read:packages`). JS-only plugins build without it; plugins with Kotlin native code need it to download `app.valenced:api`. The validate workflow needs the `ACKNOWLEDGE_PR_SECURITY_WARNING` variable set to `true`.

## npm on Termux

- `.npmrc` has `allow-git=root` so npm 12 can fetch the Valenced git dependencies.
- Do not add `legacy-peer-deps=true`. It breaks the nested install of `@valenced/plugin-cli`.
- `react-native` in `package.json` must match the peer version that `@valenced/types` wants.
