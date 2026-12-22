# valenced-plugins-new-plugin

Use this skill when adding a new plugin to this repository.

## Steps

1. Pick a new name and a stable `id` with the `fractal420.` prefix (for example `fractal420.app-backup`). Do not reuse or later change an `id`.
2. Create `plugins/<name>/manifest.json`:
   - `format`: `1`
   - `id`, `name`, `description`, `version`: start at `1.0.0`
   - `author`: `Fractal420 (https://github.com/Fractal420 "GitHub")`
   - `dependencies`: `"valenced.api": { "version": ">=1 <2" }`, plus `"discord": { "version": "*" }` when the plugin uses Discord APIs
   - `dist.script`: `index.js`
   - `dist.android`: add `path: "plugin.jar"` and `class` only when the plugin has Kotlin code.
3. Add `plugins/<name>/tsconfig.json` that extends `../../tsconfig.base.json`.
4. Add JS files:
   - `js/index.ts` exports `plugin({ start(...) { ... }, SettingsComponent })` when settings exist.
   - `js/settings.tsx` is the settings screen. Use `@valenced/components/Page`, `@valenced/discord/design` and toasts like existing plugins.
   - `js/native.ts` declares and wraps native methods with `callNativeMethod`.
5. For native code, add `plugins/<name>/src/main/kotlin/...` with `@file:JvmName("...")`, a `val x = plugin { start { ... } }`, and matching package/class in the manifest. Follow `valenced-plugins-android-native`.
6. Add a row to the `README.md` table under **Original** with a link to `plugins/<name>`, a short description and the Settings path.
7. Run `bun run lint` and `bun run lint:types`. For Kotlin, run a local compile with the Valenced API stubs or let the Release plugins build check it.
8. Commit as `Freebuff <noreply@freebuff.com>` with a short message and push to `main`. The release workflow publishes the new `1.0.0` ZIP. Tell the user to refresh the repository in Valenced and enable the plugin.
