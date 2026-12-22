# valenced-plugins-bug-hunt

Use this skill to find bugs or weak spots in this repository. Source: Clone Keeper's `bug-hunt` skill, fitted to this repo.

## Steps

1. Set the scope: one plugin, one feature, or the whole repo. Read `valenced-plugins-repo-map`.
2. Read the code in scope. Read full plugin files for a full review. Read only the related functions and callers for a focused question.
3. Check each area that is in scope:
   - **Manifest and README**: `format` 1, stable `id`, `version` raised for code changes, valid dependencies, `dist.script` exists, `dist.android.path` and `class` exist for Kotlin, README **Original** row exists.
   - **JS/TS**: plugin `start` returns or registers cleanup; no unhandled promise from a button; errors become critical toasts; status refreshes after an action; native method names, argument arrays and return types match Kotlin; `bun run lint` and `bun run lint:types` pass.
   - **Native**: `start` runs before app data opens; boot work uses `appInfo.dataDir`; `startedLate` is handled; context is ready before use; disk and picker work uses `registerNativeAsyncMethod`; method names are `<id>.<method>`; exceptions are caught and logged; paths use `canonicalPath`; picker hook matches its request code and handles cancel and a second picker; no API call above minSdk 24 without a guard.
   - **App Backup**: ZIP skips `cache`, `code_cache`, `lib`, staging and temp folders; ZIP entries cannot escape the data folder; `backup-info.json` has `format: 1`; staged `restore.json` carries `secureKey`; save checks the ZIP end record and deletes a failed file; restore runs only on normal boot; Discord key re-wrap uses alias `wasm_storage` (AES-GCM, 12-byte IV prefix, Base64 NO_WRAP); package-named preferences map to the target package; old package paths in JSON/XML map to the target data folder; a good restore kills the process before returning from `start` so Valenced cannot save old in-memory states over it; a bad ZIP gives a clear error; failure rolls back; staging is cleaned after a result so restore cannot loop.
   - **Free App Icons**: bitmaps recycle; crop is square; shortcut uses `updateShortcuts` when pinned and API 26 guard is present; JS patchers clean up.
   - **Release and CI**: action versions, Gradle pins, shellcheck-clean scripts, no secrets in files, no `./gradlew packageAllPlugins` on Termux.
4. Run local checks when they add evidence. Do not claim phone behavior without a phone test.
5. Report only real findings. For each: priority, file and function, trigger, result, and a short fix idea.

## Report format

| Priority | Meaning |
|:--|:--|
| P0 | Data loss, crash at boot, secret leak |
| P1 | Wrong result in a normal use path |
| P2 | Edge case or bad UI state |
| P3 | Cleanup or clarity |

Order findings by priority. If you find nothing, say what you checked. Ask before big changes to data formats, CI or build setup. When asked to fix, follow `valenced-plugins-fast-change-loop` and raise the plugin `version`.
