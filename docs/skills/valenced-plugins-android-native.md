# valenced-plugins-android-native

Use this skill for a plugin's Kotlin native code or JS/native bridge. Source: App Backup and Free App Icons code, Valenced native docs.

## Files and manifest

- Kotlin: `plugins/<name>/src/main/kotlin/<package path>/<ClassName>.kt`. `src/main/AndroidManifest.xml` only needs `<manifest xmlns:android="http://schemas.android.com/apk/res/android" />` unless the plugin needs Android components.
- Manifest: add `"dist": { "script": "index.js", "android": { "path": "plugin.jar", "class": "fractal420.valenced.<name>.<ClassName>" } }`. Raise `version`; never change `id`.
- Use `@file:JvmName("<ClassName>")`, `package fractal420.valenced.<lowername>`, and one file-level `val <value> = plugin { start { ... } }`. The package and class name must match `dist.android.class`.
- Add types with `@Suppress("UNUSED")` on the top-level `val` (the loader uses it by name).

## Native lifecycle

- `start` runs at app boot before the app opens data. `this` has `appInfo.dataDir`, `appInfo.packageName`, `storageDir`, `pluginDir`, `log`, and `startedLate`.
- Use `appInfo.dataDir` at boot. Do not use `withAppContext` for boot-time file work. Use `withAppContext { context -> ... }` to store the app context for later methods, and `withAppActivity { activity -> ... }` to wait for the current activity.
- If `startedLate` is true, the app is already running. Do not swap data folders then. Apply pending boot work only on a normal boot (App Backup does this).
- Log with `log.i(...)` and `log.e("message", throwable)`. Wrap boot work in `runCatching` so a bad backup cannot crash the app.
- `stop` is only needed to undo hooks or registrations. JS `cleanup` handles JS patchers.

## Bridge methods

- Register inside `start`:
  - `registerNativeAsyncMethod("<plugin-id>.<method>") { args -> ... }` for disk, picker or other suspending work.
  - `registerNativeMethod("<plugin-id>.<method>") { args -> ... }` for quick non-suspending calls.
  - Imports come from `app.valenced.xposed.api`.
- Method names use `<manifest id>.<camelCase>`, for example `fractal420.app-backup.save` and `fractal420.free-app-icons.pinShortcut`.
- Values cross the bridge as JSON-like values. `Map<String, Any?>` becomes an object. Kotlin `Long` becomes a JS `number`.
- JS side in `plugins/<name>/js/native.ts`: wrap each call with `callNativeMethod('<id>.<method>', [args])` and declare it:
  ```ts
  declare module '@valenced/modules/native' {
    interface NativeMethods {
      '<id>.<method>': [[arg: string], ReturnType]
    }
  }
  ```
  Argument array and return type must match Kotlin exactly.
- Report errors with `error("clear message")` or `check(...)`. The JS promise rejects. The settings screen must catch it and show a critical toast.
- Validate arguments: `as? String`, trim, length limits, `File(path).isFile`, and `canonicalPath` checks before reading or writing.

## File pickers

- App Backup pattern in `AppBackup.kt`: install one Xposed hook on `Activity.onActivityResult` with `XposedBridge.hookAllMethods`. Match your request code, ignore others, and complete a `CompletableDeferred<Uri?>`.
- Start the picker with `activity.startActivityForResult(intent, PICK_REQUEST_CODE)` on the UI thread inside `withAppActivity`. Reject a second picker while one is open. Cancel resolves `null`.
- Save with `Intent.ACTION_CREATE_DOCUMENT` plus `EXTRA_TITLE`. Open with `Intent.ACTION_OPEN_DOCUMENT`. Add `CATEGORY_OPENABLE` and set the MIME type.
- Copy picked content right away because URI access is short-lived. Delete partial files when an error occurs.
- Free App Icons uses Discord's bundled `RNCImageCropPicker` from JS instead of a native picker. Native code validates and stores the path.

## Restart

- `reloadApp()` from `@valenced/modules/native/app` restarts the app from JS. The new process runs native `start` again, so a staged restore applies.
- To copy text such as an error, register an async method that uses `context.getSystemService(ClipboardManager::class.java)` and `setPrimaryClip(ClipData.newPlainText(...))` inside `withContext(Dispatchers.Main)`. Limit the text length.

## App Backup invariants

- Staging folder: `<dataDir>/.app-backup-staging` with `restore.zip`, `restore.json`, `restore-result.json` and an `extract/` temp folder. Temp extraction uses `.app-backup-restore-tmp`; old swaps use `.restore-old-...`.
- Backup ZIP: `backup-info.json` at the root with `format: 1`, `package`, `createdAt` and `secureKey` (raw Discord data key when present). Skip top-level `cache`, `code_cache`, `lib`, staging and temp folders. Reject ZIP entries that escape the canonical data directory.
- Discord login: `shared_prefs/wasm_secure_storage` holds the session. The key file is `shared_prefs/wasm_secure_key.xml` (`data_key`), wrapped by the AndroidKeyStore alias `wasm_storage` (AES-GCM, 12-byte IV prefix, Base64 NO_WRAP). Save reads the raw key; restore re-wraps it with the target app's key. Copy `shared_prefs/<source-package>_preferences.xml` to `<target-package>_preferences.xml` safely.
- Save checks that the written document ends with the ZIP end-central-directory record (seek the file descriptor and read the tail), and deletes the document if the write fails. Restore catches `ZipException` and reports a clear damaged or empty file error.
- Boot order matters: Valenced's `pluginLoader` reads plugin states and theme state before it starts external plugins, then its `batchSave` writes the old in-memory plugin states back to disk. After a successful swap, kill the process (`Process.killProcess(Process.myPid())`) before returning from `start`. The next launch then reads the restored plugin states, theme choices and plugin storage. The user must open the app again. Do not try to restore in a live session: old state overwrites the backup.
- Theme, icon, font, background and plugin storage JSON files hold absolute paths under the source package data folder (`/data/user/0/<pkg>` or `/data/data/<pkg>`). When the package or data folder changes, rewrite those paths in restored `.json` and `.xml` files to the target data folder. Keep a lookahead after the package name so `com.discord` does not match `com.discord.clone`. Also rewrite Valenced paths owned by any other package (`/files/valenced/` and `/files/pyoncord/`) to the target data folder, because an old backup or an earlier clone can keep such paths under a different package name. In `start`, after any pending restore, scan `shared_prefs`, `files/valenced/plugins/storage` and `files/pyoncord` and fix those old paths before themes read them. Android's JSON writer can escape every slash as `\/`, so match both `/data/user/...` and `\/data\/user\/...` and write the replacement in the same slash style. Files up to 16 MB are checked; keep the path note in `restore-result.json` so a bad restore is visible.
- Restore runs only at boot (`startedLate` false), before the app opens its data. Save the outcome in `restore-result.json` with `ok`, `at`, `fileName`, `files`, `bytes`, `error`, `note`. Roll back on failure and clean staging after a result so the restore cannot repeat.
- Free App Icons: crop to a centered square and scale to 432 px, recycle bitmaps, guard `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O`, and update the pinned shortcut with `updateShortcuts` when it already exists.

## Checks and test

- Run `bun run lint` and `bun run lint:types` for JS changes.
- Compile Kotlin locally only when JDK 25, `kotlinc`, Android 36 `android.jar`, `xposed.jar`, `coroutines.jar` and Valenced API stubs are available. Otherwise push and let Release plugins compile it.
- Never claim phone behavior without a phone test. Tell the user what to test in Valenced after updating the plugin.
