# valenced-plugins-android-native

Use this skill when changing a plugin's Kotlin native half or the JS/native bridge.

## Steps

1. Put Kotlin in `plugins/<name>/src/main/kotlin/...`. Add `dist.android.path` (`plugin.jar`) and `dist.android.class` to `manifest.json`. Keep the plugin `id` stable and raise `version`.
2. Use `@file:JvmName("...")` and expose one `val x = plugin { start { ... } stop { ... } }`. The package and class name must match `dist.android.class`.
3. Native `start` runs at app boot before the app opens its data. Use `scope.appInfo.dataDir` for early file work. `scope.withAppContext` and `scope.withAppActivity` wait for the app context or activity. Do not rely on the context for boot-time restore.
4. Register methods with `registerNativeMethod` (quick calls) or `registerNativeAsyncMethod` (suspending disk or network work). Call them from JS with `callNativeMethod`. Declare types in `js/native.ts` with `declare module '@valenced/modules/native'`.
5. To restart the app after a staged change, call `reloadApp()` from `@valenced/modules/native/app`. It restarts the process, so native `start` runs again.
6. For file pickers, hook `Activity.onActivityResult` and match your request code. Use `ACTION_CREATE_DOCUMENT` to save and `ACTION_OPEN_DOCUMENT` to open.
7. Read the Valenced native docs (`https://valenced.app/docs/plugin-development/api-reference/native`) and source (`https://github.com/Valenced/valenced`) when you depend on lifecycle or bridge details. `scope.appInfo`, `pluginDir` and `storageDir` are available on native `PluginScope`.
8. App Backup restore details: staging is `<dataDir>/.app-backup-staging`. Restore swaps top-level data folders from the ZIP and skips `cache`, `code_cache`, `lib`, staging and old restore folders. Discord stores its session in `shared_prefs/wasm_secure_storage`; its data key is in `shared_prefs/wasm_secure_key.xml` (`data_key`), wrapped by the AndroidKeyStore alias `wasm_storage` (AES-GCM, 12-byte IV prefix, Base64 NO_WRAP). Save stores the raw data key in `backup-info.json`; restore re-wraps it with the target app's key before swapping files. Also copy `shared_prefs/<source-package>_preferences.xml` to the target package name.
9. Check local compile with JDK 25, `kotlinc`, Android 36 `android.jar`, `xposed.jar`, `coroutines.jar` and Valenced API stubs when they exist. Otherwise push and read the Release plugins build log for Kotlin errors and warnings.
10. Never claim device behavior without a device test. Tell the user what to test in Valenced.
