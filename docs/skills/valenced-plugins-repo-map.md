# valenced-plugins-repo-map

Use this skill to find the right file or command fast.

## Files

- `plugins/<name>/manifest.json`: plugin `id`, `version`, dependencies, `dist.script`, `dist.android.path` (`plugin.jar`) and `dist.android.class`.
- `plugins/<name>/js/`: TypeScript entry (`index.ts`), settings screen (`settings.tsx`) and native bridge wrappers/types (`native.ts`).
- `plugins/<name>/src/main/kotlin/`: Kotlin native half for Android plugins.
- `plugins/<name>/tsconfig.json`: extends `../../tsconfig.base.json`.
- `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`: Gradle build for plugin ZIPs. Kotlin 2.4.10, AGP 9.5.3, compileSdk 36, minSdk 24, Java 25, Valenced API 1.0.0.
- `package.json`: `bun run build:dev`, `bun run lint`, `bun run lint:types`, `bun run generate-index`, `bun run plan-releases`.
- `tsconfig.base.json`: shared TypeScript settings.
- `types/`: extra type declarations.
- `repo.config.json`: repository metadata for Valenced.
- `.github/workflows/release.yml`: runs on every push to `main`. It plans new manifest versions, builds them, publishes to `pool/` on `gh-pages`, updates `index.json`, and tags changelogs.
- `.github/workflows/validate.yml`: PR validation. `.github/workflows/publish-index.yml`: index deploy.
- `.github/scripts/`: release helper shell scripts.
- `README.md`: plugin tables. Add new plugins under **Original**.
- `AGENTS.md`: repo rules and the skill workflow.
- `docs/skills/`: shared project skills for every agent.

## Plugins

- `plugins/app-backup`: App Backup (`fractal420.app-backup`). Saves the app data folder to a ZIP and restores it at the next app start. Kotlin does the ZIP and restore work; JS drives the settings screen. The staged restore is `<dataDir>/.app-backup-staging`. Restore runs at native plugin start before the app opens data, re-wraps Discord's Android Keystore data key for the target app, and maps package-named preferences. Cache, `code_cache`, `lib` and staging folders are left out.
- `plugins/free-app-icons`: Free App Icons (`fractal420.free-app-icons`). Saves a picked image as a square PNG and pins or updates a home screen shortcut. Kotlin does the image crop and shortcut work.

## Valenced API

- Docs: `https://valenced.app/docs`. Native bridge: `https://valenced.app/docs/plugin-development/api-reference/native`.
- Source: `https://github.com/Valenced/valenced`.
- Native plugin start runs at app boot, before the app opens its data. `scope.appInfo.dataDir` is already available there. `withAppContext` and `withAppActivity` wait for the app objects when they are not ready yet.
- `registerNativeMethod` is for quick calls. `registerNativeAsyncMethod` is for suspending disk or network work.
- `reloadApp()` from `@valenced/modules/native/app` restarts the app through `valenced.app.reload`.

## Commands

Run from the repo root.

- Install: `bun install`
- Lint: `bun run lint`
- Types: `bun run lint:types`
- Dev build: `bun run build:dev`
- Plan releases: `bun run plan-releases`

Do not run `./gradlew packageAllPlugins` on Termux. CI builds the plugin ZIPs.
