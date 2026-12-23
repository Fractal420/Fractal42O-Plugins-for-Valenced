# valenced-plugins-repo-map

Find the right file, skill or command fast. Read this first for every task.

## Skill routing

Read only the skills the task needs. Do not read every skill.

| Task | Read |
|:--|:--|
| Find files, plugins, commands | this skill |
| Any edit or code change | `valenced-plugins-fast-change-loop` |
| Small output or large repo | `valenced-plugins-token-light-work` |
| Progress updates and final report | `valenced-plugins-work-updates` |
| Wait for GitHub Actions | `valenced-plugins-ci-wait-check` |
| Kotlin native code or JS/native bridge | `valenced-plugins-android-native` |
| Add a plugin | `valenced-plugins-new-plugin` (+ `valenced-plugins-settings-ui` if it has settings) |
| Change a settings screen | `valenced-plugins-settings-ui` |
| Release, build, workflow or toolchain | `valenced-plugins-release` |
| Find bugs or review code | `valenced-plugins-bug-hunt` |

## Files

- `AGENTS.md`: rules and workflow for every agent. `CLAUDE.md` points to it.
- `plugins/<name>/manifest.json`: `id`, `version`, dependencies, `dist.script`, `dist.android.path` (`plugin.jar`), `dist.android.class`.
- `plugins/<name>/js/`: `index.ts` (plugin entry), `settings.tsx` (settings screen), `native.ts` (native wrappers and types).
- `plugins/<name>/src/main/kotlin/`: Kotlin native code.
- `plugins/<name>/tsconfig.json`: extends `../../tsconfig.base.json`.
- `plugins/<name>/build/`: generated output. Do not edit or commit it.
- `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`: Gradle build and toolchain pins.
- `package.json`: scripts (`build:dev`, `lint`, `lint:types`, `generate-index`, `plan-releases`).
- `tsconfig.base.json`, `types/`: shared TypeScript settings and extra types.
- `repo.config.json`: Valenced repository metadata. It has a long base64 icon; do not read the whole file.
- `.github/workflows/`: `release.yml` (push to `main`), `validate.yml` (PRs), `publish-index.yml` (pages).
- `.github/scripts/`: release shell helpers (`checkout-pool.sh`, `plan-releases.sh`, `publish-pool.sh`, `tag-releases.sh`, `regenerate-index.sh`).
- `README.md`: plugin tables. Add new plugins under **Original**.
- `docs/skills/`: shared project skills. Read one only when needed.

## Plugins

- `plugins/app-backup` (`fractal420.app-backup`, version `1.0.7`): App Backup. Saves app data to a ZIP and restores it on the next start. Kotlin does ZIP, restore, save verification and clipboard; JS is the settings screen with the error copy row. Staging is `<dataDir>/.app-backup-staging`. Restore runs at native `start`, re-wraps Discord's Android Keystore data key, maps package-named preferences and rewrites old data paths in JSON/XML. Native `start` also repairs old Valenced paths in plugin storage at boot, before themes load. After a good restore it kills the process, so the user opens the app again. Skips `cache`, `code_cache`, `lib`, staging and old restore folders. Details: `valenced-plugins-android-native`.
- `plugins/free-app-icons` (`fractal420.free-app-icons`): Free App Icons. Clears Nitro flags on Discord alternate app icons with JS patchers; Kotlin saves a square PNG and pins or updates a home screen shortcut. JS is the settings screen.
- `plugins/chat-bubbles` (`fractal420.chat-bubbles`, version `1.0.13`): Chat Bubbles. JS settings store style, radii, width, opacity, switches and accent color, show a live preview, a color picker with preset swatches, hue/saturation/brightness sliders and a hex field, and send style colors to native `fractal420.chat-bubbles.configure`. Startup waits for saved settings and retries configuration. Kotlin hooks the Discord 358.15 `MessageView` bind (first parameter `Message`, with a `Function0` position supplier) and `MessageContentView` measurement. It styles side bubbles in `MessageAccessoriesView` with Aurora/Glass/Neon drawables, grouped tails, per-person colors, rounded avatars, right-side own avatar, mirrored own header (nickname, badges, time) and reply line, and tap-for-time. Own reply preview is a true mirror of Discord's left layout: `reply_spline`, `reply_leading_views` and `reply_text` are moved to mirrored x positions with `translationX = preview.width - left - right`, the spline is flipped with scaleX -1, the `reply_leading_views` child order is reversed, `reply_text` removes Discord's `LeadingMarginSpan` and adds its own `LeadingMarginSpan.Standard(first, 0)` as a right-side first-line margin with paragraph direction RTL and start alignment changed to end so the first line ends before the mirrored author row and wrapped lines end under the nick, and its left/right padding is swapped. Self-contained: native methods use this plugin's own namespaced names.

## Commands

Run from the repo root. Use `bun install` only when `node_modules` is missing.

- Lint and format check: `bun run lint`
- Type check: `bun run lint:types`
- Format changed files: `./node_modules/.bin/biome check --write <files>`
- Dev build (only when build tool or deps changed): `bun run build:dev`
- Plan releases locally: `bun run plan-releases`

Do not run `./gradlew packageAllPlugins` on Termux. CI builds plugin ZIPs.

## Valenced API

- Docs: `https://valenced.app/docs`. Native bridge: `https://valenced.app/docs/plugin-development/api-reference/native`.
- Source: `https://github.com/Valenced/valenced`.
- Native `start` runs at app boot before the app opens data. `scope.appInfo.dataDir` is ready there; `withAppContext` and `withAppActivity` wait for app objects.
- `registerNativeMethod` for quick calls; `registerNativeAsyncMethod` for suspending disk or network work. JS calls them with `callNativeMethod`.
- `reloadApp()` from `@valenced/modules/native/app` restarts the app.
- Read the docs or source before relying on an API detail not shown here.
