# valenced-plugins-bug-hunt

Use this skill when asked to find bugs or weak spots in a plugin or in this repository.

1. Read `valenced-plugins-repo-map`. For a full review, read the plugin files fully. For a focused bug, read the relevant functions and their callers. Use `valenced-plugins-token-light-work` for short reads and output.
2. Check these areas:
   - Manifest: `format` 1, stable `id`, `version` raised on code change, valid dependencies, `dist.script` and `dist.android.path`/`class` exist, README row present.
   - JS/TS: plugin `start`/`stop` cleanup, settings error handling with toasts, native method names and argument/return types match Kotlin, no stale status after an action, `bun run lint` and `bun run lint:types` clean.
   - Native: `start` runs at boot before app data; early work uses `appInfo.dataDir`; methods are registered before JS calls; disk work runs off the main thread where possible; errors are logged; file paths are checked with `canonicalPath`; staging files are cleaned up; swaps roll back on failure; picker hook matches its request code; Android API guard for calls above minSdk 24; exceptions never leave half-restored data.
   - App Backup: ZIP skips `cache`, `code_cache`, `lib` and staging; restore checks `backup-info.json` format and rejects unsafe paths; restore runs before the app reads data; Discord login key migration re-wraps `shared_prefs/wasm_secure_key.xml` `data_key` with the target app's AndroidKeyStore alias `wasm_storage` (AES-GCM, 12-byte IV prefix, Base64 NO_WRAP); `shared_prefs/<source-package>_preferences.xml` is copied to the target package name; staged and temporary folders are removed after restore.
   - Free App Icons: bitmaps are recycled, shortcut updates when already pinned, API 26 guard, square crop and size correct.
   - Release/CI: workflow action versions, Gradle pins, no secrets in files, no direct `./gradlew packageAllPlugins` on Termux.
3. Run the smallest local check when possible. Never claim phone behavior without a device test.
4. Report findings in priority order. For each finding give the file or function and a short fix idea. Ask the user before big changes such as CI, build setup or data formats.
5. When asked to fix, follow `valenced-plugins-fast-change-loop` and bump the plugin `version`.
