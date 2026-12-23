# valenced-plugins-release

Use this skill for release, build, workflow or toolchain changes, and when a plugin version must be published. Source: this repository's workflows, Gradle files and past CI fixes.

## How releases work

- `.github/workflows/release.yml` runs on every push to `main` and on manual dispatch. It uses concurrency group `publish-pool` and cancels nothing.
- It reads each `plugins/*/manifest.json` version. A version without `<id>@<version>.zip` in `pool/` on the `gh-pages` branch is built and published. Then `index.json` updates and changelogs are tagged.
- `plan-releases.sh` also outputs `tasks`, one `package<PluginName>` Gradle task per planned plugin folder. The build step runs only those tasks instead of `packageAllPlugins`.
- The release workflow sets up Gradle with `gradle/actions/setup-gradle@v6` and runs `./gradlew --no-daemon --build-cache ...`. The build cache keeps compiled Kotlin classes, `dexJar` output and JS bundles between runs. The custom `dexJar` and `buildJs*` tasks opt in with `outputs.cacheIf { true }`; `dexJar` declares SDK, build-tools and resource inputs, and `buildJs*` includes `node_modules/@valenced` so CLI changes invalidate the cache.
- The release workflow also caches Bun dependencies with `actions/cache@v6` (`~/.bun/install/cache` and `node_modules`, keyed on `package.json`). It deletes `node_modules/@valenced` before `bun install` so unpinned git packages refresh.
- The same version publishes nothing. Raise the manifest `version` for every plugin code change. Use patch for fixes, minor for new behavior, major for breaking changes.
- Repository URL for Valenced: `https://fractal420.github.io/Fractal42O-Plugins-for-Valenced/`.
- `.github/workflows/publish-index.yml` is manual only. Use it after editing `repo.config.json` channel overrides or removing a pool artifact. Do not use it for normal releases.
- `.github/workflows/validate.yml` runs on PRs with `pull_request_target` and shellchecks `.github/scripts/*.sh` before building all plugins.

## Build and workflow rules

- GitHub Actions builds. Do not run `./gradlew packageAllPlugins` on Termux; the Valenced build tool needs `@swc/core`, which has no Android build.
- Keep workflow actions current: `actions/checkout@v7`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6`, `oven-sh/setup-bun@v2`, `actions/cache@v6`. Newer versions remove Node 20 warnings.
- Do not enable `actions/setup-java` `cache: gradle` when `setup-gradle` is used; the two caches conflict. `setup-gradle` writes the local Gradle build cache under `~/.gradle/caches/build-cache-1`, so `--build-cache` tasks are restored on later runs.
- Keep `GRADLE_OPTS: --enable-native-access=ALL-UNNAMED` in release and validate workflows.
- Kotlin plugins download `app.valenced:api` with secret `READ_PACKAGES_TOKEN` (classic token, `read:packages` only). JS-only plugins build without it.
- `validate.yml` exits with an error unless variable `ACKNOWLEDGE_PR_SECURITY_WARNING` is `true`.
- Toolchain pins in `gradle/libs.versions.toml`: AGP `9.5.3`, Kotlin `2.4.10`, coroutines `1.11.0`, Xposed `82`, Valenced API `1.0.0`, compileSdk 36, minSdk 24, targetSdk 36, Java 25. Do not upgrade unless the task needs it.
- Termux npm: `.npmrc` has `allow-git=root`. Do not add `legacy-peer-deps=true`; it breaks the nested install of `@valenced/plugin-cli`. Keep `react-native` at the peer version that `@valenced/types` wants.
- Do not put tokens or secrets in files, commands, commits or reports.
- Shell helper changes in `.github/scripts/` must pass `shellcheck`.

## After a push

- Follow `valenced-plugins-ci-wait-check`.
- Read the release log for warnings and failed steps. Report warnings that touch changed files.
- A docs, skills or `AGENTS.md` only push skips the build steps. Do not wait for a build.
- To test a release: refresh the repository in Valenced, update the plugin, then use the feature.
