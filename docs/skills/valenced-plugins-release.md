# valenced-plugins-release

Use this skill when changing release, build or CI files, or when a plugin version must be published.

## How releases work

- `.github/workflows/release.yml` runs on every push to `main` and on manual dispatch.
- It plans releases from each `plugins/*/manifest.json` `version`. A version that is not in `pool/` on the `gh-pages` branch gets built and published. The ZIP goes to `pool/`, `index.json` gets updated, and a changelog tag is made.
- A code change with the same version publishes nothing. Always raise the plugin `version` for plugin code changes.
- The repository URL for Valenced is `https://fractal420.github.io/Fractal42O-Plugins-for-Valenced/`.

## Build and workflow rules

- GitHub Actions builds. Do not run `./gradlew packageAllPlugins` on Termux; the Valenced build tool needs `@swc/core`, which has no Android build.
- Keep workflow actions current: `actions/checkout@v7`, `actions/setup-java@v5`, `oven-sh/setup-bun@v2`. Newer versions remove Node 20 deprecation warnings.
- Keep `GRADLE_OPTS: --enable-native-access=ALL-UNNAMED` in the release and validate workflows.
- Kotlin plugins download `app.valenced:api` with the `READ_PACKAGES_TOKEN` secret (classic token with `read:packages`). JS-only plugins build without it.
- `validate.yml` uses `pull_request_target`. It refuses to run unless the repository variable `ACKNOWLEDGE_PR_SECURITY_WARNING` is `true`.
- Toolchain pins are in `gradle/libs.versions.toml`: AGP `9.5.3`, Kotlin `2.4.10`, Valenced API `1.0.0`, compileSdk 36, minSdk 24, Java 25. Do not upgrade them unless the task needs it.
- Termux npm: `.npmrc` has `allow-git=root`. Do not add `legacy-peer-deps=true`; it breaks `@valenced/plugin-cli`. Keep `react-native` at the peer version that `@valenced/types` wants.
- Never put a token or secret in a file, command or report.

## Check after a push

- Follow `valenced-plugins-ci-wait-check`.
- Read the release log for warnings and failed steps.
- A docs or skills only push skips the build steps. Do not wait for a build.
- To test a release, refresh the repository in Valenced, update the plugin, and use the feature.
