@file:JvmName("AppBackup")

package fractal420.valenced.appbackup

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.valenced.Logger
import app.valenced.plugins.PluginScope
import app.valenced.plugins.plugin
import app.valenced.xposed.api.HostScope
import app.valenced.xposed.api.registerNativeAsyncMethod
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val INFO_ENTRY = "backup-info.json"
private const val BACKUP_FORMAT = 1
private const val PICK_REQUEST_CODE = 0x4B21
private const val STAGING_DIR = ".app-backup-staging"
private const val RESTORE_ZIP = "restore.zip"
private const val RESTORE_META = "restore.json"
private const val RESTORE_RESULT = "restore-result.json"
private const val EXTRACT_DIR = "extract"
private const val BUFFER_SIZE = 64 * 1024
private const val MAX_PATH_FILE_BYTES = 16L * 1024 * 1024

private const val SECURE_KEY_FIELD = "secureKey"
private const val KEYSTORE = "AndroidKeyStore"
private const val KEYSTORE_ALIAS = "wasm_storage"
private const val SECURE_KEY_PREFS = "wasm_secure_key.xml"
private const val DATA_KEY_NAME = "data_key"
private const val SHARED_PREFS_DIR = "shared_prefs"

private val EXCLUDED_TOP = setOf(
    "cache",
    "code_cache",
    "lib",
    STAGING_DIR,
    ".app-backup-restore-tmp",
)

@Volatile
private var pickerHookInstalled = false

@Volatile
private var pendingPick: CompletableDeferred<Uri?>? = null

private data class BackupStats(val files: Int, val bytes: Long)

private data class RestoreOutcome(val stats: BackupStats, val note: String)

/** Native half of App Backup: zips the app data folder and loads a backup on the next start. */
@Suppress("UNUSED")
val appBackup = plugin {
    start {
        val scope: PluginScope = this
        val log = scope.log
        val late = scope.startedLate
        val dataDir = File(scope.appInfo.dataDir)
        val packageName = scope.appInfo.packageName
        val appContext = AtomicReference<Context?>(null)

        installPickerHook(log)

        // Apply before the app attaches its context, so nothing reads the old data first.
        if (!late) {
            val restored = runCatching { applyPendingRestore(dataDir, packageName, log) }
                .onFailure { log.e("Could not apply the backup", it) }
                .getOrDefault(false)
            if (restored) {
                // Valenced has already read the old plugin states and will save them after plugin
                // loading. Stop now so the old states and theme choices cannot overwrite the backup.
                // The next start reads the restored state.
                log.i("Restore applied. Closing the app before old plugin states are saved.")
                Process.killProcess(Process.myPid())
                return@start
            }
        }

        // A clone or an older backup can keep theme paths that point to another package's
        // folder. Fix them before themes read the files again.
        if (!late) {
            runCatching { repairOldDataPaths(dataDir, log) }
                .onFailure { log.e("Could not check old data paths", it) }
        }

        scope.withAppContext { context ->
            appContext.set(context.applicationContext ?: context)
        }

        // Zips the app data folder to a file the user picks.
        registerNativeAsyncMethod("fractal420.app-backup.save") {
            val context = appContext.get() ?: error("App context is not ready yet")
            val suggested = "valenced-backup-${timestamp()}.zip"
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, suggested)
            }
            val uri = scope.pickUri(intent)
            if (uri == null) {
                null
            } else {
                try {
                    val stats = context.contentResolver.openOutputStream(uri)?.use { output ->
                        writeBackup(context, output)
                    } ?: error("Could not open the backup file for writing")
                    if (verifySavedZip(context, uri) == false) {
                        error(
                            "The backup file is not complete. The storage may be full " +
                                "or the file provider stopped the write.",
                        )
                    }
                    mapOf(
                        "fileName" to displayName(context, uri, suggested),
                        "files" to stats.files,
                        "bytes" to stats.bytes.toDouble(),
                    )
                } catch (e: Throwable) {
                    // Do not leave a broken file in shared storage.
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                    throw e
                }
            }
        }

        // Copies a picked backup into staging. The next start applies it before the app opens its data.
        registerNativeAsyncMethod("fractal420.app-backup.prepareRestore") {
            val context = appContext.get() ?: error("App context is not ready yet")
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
            }
            val uri = scope.pickUri(intent)
            if (uri == null) {
                null
            } else {
                val staging = stagingDir(File(context.applicationInfo.dataDir))
                staging.mkdirs()
                val zipFile = File(staging, RESTORE_ZIP)
                val metaFile = File(staging, RESTORE_META)
                zipFile.delete()
                metaFile.delete()
                File(staging, RESTORE_RESULT).delete()

                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Could not open the backup file")
                try {
                    input.use { source ->
                        zipFile.outputStream().use { target ->
                            source.copyTo(target, BUFFER_SIZE)
                        }
                    }
                    val info = try {
                        readBackupInfo(zipFile)
                    } catch (e: ZipException) {
                        log.w("Picked backup is not a valid ZIP", e)
                        error(
                            "This backup file is damaged or empty (${zipFile.length()} bytes). " +
                                "Make a new backup and try again.",
                        )
                    }
                    val meta = JSONObject().apply {
                        put("fileName", displayName(context, uri, "valenced-backup.zip"))
                        put("createdAt", info.optLong("createdAt", 0L))
                        put("packageName", info.optString("package", ""))
                        put("size", zipFile.length())
                        val secureKey = info.optString(SECURE_KEY_FIELD, "")
                        if (secureKey.isNotEmpty()) put(SECURE_KEY_FIELD, secureKey)
                    }
                    metaFile.writeText(meta.toString())
                    metaToMap(meta)
                } catch (e: Throwable) {
                    zipFile.delete()
                    metaFile.delete()
                    throw e
                }
            }
        }

        // Deletes the staged restore so the next start leaves the data alone.
        registerNativeAsyncMethod("fractal420.app-backup.cancelRestore") {
            val context = appContext.get() ?: error("App context is not ready yet")
            val staging = stagingDir(File(context.applicationInfo.dataDir))
            File(staging, RESTORE_ZIP).delete()
            File(staging, RESTORE_META).delete()
            true
        }

        // Returns the staged restore and the result of the last restore.
        registerNativeAsyncMethod("fractal420.app-backup.getStatus") {
            val context = appContext.get() ?: error("App context is not ready yet")
            statusMap(context)
        }

        // Copies text to the Android clipboard so the user can share an error.
        registerNativeAsyncMethod("fractal420.app-backup.copyText") { args ->
            val text = args.firstOrNull() as? String ?: error("Missing text to copy")
            val context = appContext.get() ?: error("App context is not ready yet")
            withContext(Dispatchers.Main) {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                    ?: error("Clipboard is not available")
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("App Backup", text.take(200_000)),
                )
            }
            true
        }
    }
}

private fun installPickerHook(log: Logger) {
    if (pickerHookInstalled) return
    pickerHookInstalled = true
    try {
        XposedBridge.hookAllMethods(
            Activity::class.java,
            "onActivityResult",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val requestCode = param.args.getOrNull(0) as? Int ?: return
                    if (requestCode != PICK_REQUEST_CODE) return
                    val deferred = pendingPick ?: return
                    pendingPick = null
                    val resultCode = param.args.getOrNull(1) as? Int ?: Activity.RESULT_CANCELED
                    val data = param.args.getOrNull(2) as? Intent
                    val uri = if (resultCode == Activity.RESULT_OK) data?.data else null
                    deferred.complete(uri)
                }
            },
        )
    } catch (e: Throwable) {
        pickerHookInstalled = false
        log.e("Could not hook activity results", e)
    }
}

private suspend fun HostScope.pickUri(intent: Intent): Uri? {
    if (!pickerHookInstalled) error("The file picker is not available")
    if (pendingPick != null) error("A file picker is already open")

    val deferred = CompletableDeferred<Uri?>()
    pendingPick = deferred
    try {
        withAppActivity { activity ->
            activity.runOnUiThread {
                if (pendingPick !== deferred) return@runOnUiThread
                try {
                    activity.startActivityForResult(intent, PICK_REQUEST_CODE)
                } catch (e: Throwable) {
                    if (pendingPick === deferred) {
                        pendingPick = null
                        deferred.completeExceptionally(e)
                    }
                }
            }
        }
        return deferred.await()
    } finally {
        if (pendingPick === deferred) pendingPick = null
    }
}

private fun timestamp(): String =
    SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

private fun stagingDir(dataDir: File): File =
    File(dataDir, STAGING_DIR)

private fun isExcludedTop(name: String): Boolean =
    name in EXCLUDED_TOP || name.startsWith(".restore-old-")

private fun displayName(context: Context, uri: Uri, fallback: String): String {
    val name = runCatching {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
    return name?.takeIf { it.isNotBlank() } ?: fallback
}

private fun readJson(file: File): JSONObject? {
    if (!file.isFile) return null
    return runCatching { JSONObject(file.readText()) }.getOrNull()
}

private fun metaToMap(json: JSONObject): Map<String, Any?> = mapOf(
    "fileName" to json.optString("fileName", "valenced-backup.zip"),
    "createdAt" to json.optLong("createdAt", 0L).toDouble(),
    "packageName" to json.optString("packageName", ""),
    "size" to json.optLong("size", 0L).toDouble(),
)

private fun resultToMap(json: JSONObject): Map<String, Any?> = mapOf(
    "ok" to json.optBoolean("ok", false),
    "at" to json.optLong("at", 0L).toDouble(),
    "fileName" to json.optString("fileName", ""),
    "files" to json.optInt("files", 0),
    "bytes" to json.optLong("bytes", 0L).toDouble(),
    "error" to json.optString("error", ""),
    "note" to json.optString("note", ""),
)

private fun statusMap(context: Context): Map<String, Any?> {
    val staging = stagingDir(File(context.applicationInfo.dataDir))
    val pending = if (File(staging, RESTORE_ZIP).isFile) {
        readJson(File(staging, RESTORE_META))
    } else {
        null
    }
    val result = readJson(File(staging, RESTORE_RESULT))
    return mapOf(
        "hasPending" to (pending != null),
        "pending" to (pending?.let { metaToMap(it) } ?: emptyMap<String, Any?>()),
        "hasResult" to (result != null),
        "result" to (result?.let { resultToMap(it) } ?: emptyMap<String, Any?>()),
    )
}

private fun readTextLimited(input: InputStream, limit: Int): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (out.size() + count > limit) error("The backup info is too large")
        out.write(buffer, 0, count)
    }
    return String(out.toByteArray(), Charsets.UTF_8)
}

/**
 * Checks that a written document ends with a ZIP end-of-central-directory record.
 * Returns null when the provider cannot give the file size or does not support seek.
 */
private fun verifySavedZip(context: Context, uri: Uri): Boolean? = runCatching {
    val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
        ?: return@runCatching null
    ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
        val size = descriptor.statSize
        if (size < 0) return@runCatching null
        if (size < 22) return@runCatching false
        val tailLength = minOf(size, 65_557L).toInt()
        val tail = ByteArray(tailLength)
        input.channel.position(size - tailLength)
        var read = 0
        while (read < tailLength) {
            val count = input.read(tail, read, tailLength - read)
            if (count < 0) break
            read += count
        }
        for (i in read - 22 downTo 0) {
            if (tail[i] == 0x50.toByte() &&
                tail[i + 1] == 0x4b.toByte() &&
                tail[i + 2] == 0x05.toByte() &&
                tail[i + 3] == 0x06.toByte()
            ) {
                return@runCatching true
            }
        }
        false
    }
}.getOrNull()

private fun readBackupInfo(zipFile: File): JSONObject {
    ZipFile(zipFile).use { zip ->
        val entry = zip.getEntry(INFO_ENTRY)
            ?: error("This file is not a Valenced backup")
        val text = zip.getInputStream(entry).use { input ->
            readTextLimited(input, 64 * 1024)
        }
        val info = JSONObject(text)
        if (info.optInt("format", -1) != BACKUP_FORMAT) {
            error("This backup uses a format this plugin does not support")
        }
        return info
    }
}

private fun writeBackup(context: Context, output: OutputStream): BackupStats {
    val dataDir = File(context.applicationInfo.dataDir)
    val canonicalBase = dataDir.canonicalPath
    val buffer = ByteArray(BUFFER_SIZE)
    var files = 0
    var bytes = 0L

    val secureKey = readWasmDataKey(dataDir)

    ZipOutputStream(BufferedOutputStream(output)).use { zip ->
        val info = JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("package", context.packageName)
            put("createdAt", System.currentTimeMillis())
            if (secureKey != null) put(SECURE_KEY_FIELD, secureKey)
        }
        zip.putNextEntry(ZipEntry(INFO_ENTRY))
        zip.write(info.toString().toByteArray(Charsets.UTF_8))
        zip.closeEntry()

        fun addFile(file: File, relativePath: String) {
            zip.putNextEntry(ZipEntry(relativePath))
            file.inputStream().use { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    zip.write(buffer, 0, count)
                    bytes += count
                }
            }
            zip.closeEntry()
            files += 1
        }

        fun walk(dir: File, prefix: String) {
            val children = dir.listFiles()?.sortedBy { it.name } ?: return
            for (child in children) {
                val name = child.name
                if (prefix.isEmpty() && isExcludedTop(name)) continue
                val relative = if (prefix.isEmpty()) name else "$prefix/$name"
                val canonical = try {
                    child.canonicalPath
                } catch (e: IOException) {
                    continue
                }
                if (canonical != canonicalBase &&
                    !canonical.startsWith(canonicalBase + File.separator)
                ) {
                    continue
                }
                if (child.isDirectory) {
                    walk(child, relative)
                } else if (child.isFile) {
                    addFile(child, relative)
                }
            }
        }

        walk(dataDir, "")
    }

    return BackupStats(files, bytes)
}

/** Applies a staged restore. Returns true when a valid backup was applied. */
private fun applyPendingRestore(dataDir: File, packageName: String, log: Logger): Boolean {
    val staging = stagingDir(dataDir)
    val zipFile = File(staging, RESTORE_ZIP)
    if (!zipFile.isFile) return false

    val metaFile = File(staging, RESTORE_META)
    val meta = readJson(metaFile)
    val result = runCatching { restoreFromZip(dataDir, zipFile, meta, packageName, log) }
    val outcome = result.getOrNull()

    val resultJson = JSONObject().apply {
        put("ok", result.isSuccess)
        put("at", System.currentTimeMillis())
        put(
            "fileName",
            meta?.optString("fileName", "")?.takeIf { it.isNotEmpty() } ?: zipFile.name,
        )
        if (outcome != null) {
            put("files", outcome.stats.files)
            put("bytes", outcome.stats.bytes.toDouble())
            if (outcome.note.isNotEmpty()) put("note", outcome.note)
        } else {
            val error = result.exceptionOrNull()
            put("error", error?.message ?: error?.toString() ?: "Restore failed")
        }
    }
    runCatching {
        staging.mkdirs()
        File(staging, RESTORE_RESULT).writeText(resultJson.toString())
    }
    runCatching { metaFile.delete() }
    runCatching { zipFile.delete() }

    if (outcome != null) {
        log.i("Restore applied: ${outcome.stats.files} files, ${outcome.stats.bytes} bytes")
    } else {
        log.e("Restore failed", result.exceptionOrNull())
    }
    return outcome != null
}

private fun restoreFromZip(
    dataDir: File,
    zipFile: File,
    meta: JSONObject?,
    targetPackage: String,
    log: Logger,
): RestoreOutcome {
    val staging = stagingDir(dataDir)
    val extractDir = File(staging, EXTRACT_DIR)
    extractDir.deleteRecursively()
    if (!extractDir.mkdirs() && !extractDir.isDirectory) {
        error("Could not prepare the restore")
    }

    val buffer = ByteArray(BUFFER_SIZE)
    val extractRoot = extractDir.canonicalPath
    var infoFound = false
    var sourcePackage = meta?.optString("packageName", "").orEmpty()
    var files = 0
    var bytes = 0L

    try {
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                try {
                    val rawName = entry.name.replace('\\', '/')
                    val parts = rawName.split('/').filter { it.isNotEmpty() }
                    if (rawName == INFO_ENTRY) {
                        val text = readTextLimited(input, 64 * 1024)
                        val info = JSONObject(text)
                        if (info.optInt("format", -1) != BACKUP_FORMAT) {
                            error("This backup uses a format this plugin does not support")
                        }
                        if (sourcePackage.isEmpty()) {
                            sourcePackage = info.optString("package", "")
                        }
                        infoFound = true
                    } else if (parts.isNotEmpty() && !rawName.endsWith("/")) {
                        if (parts.any { it == "." || it == ".." }) {
                            error("The backup has an unsafe file path")
                        }
                        if (!isExcludedTop(parts[0])) {
                            val target = File(extractDir, parts.joinToString(File.separator))
                            if (!target.canonicalPath.startsWith(extractRoot + File.separator)) {
                                error("The backup has an unsafe file path")
                            }
                            val parent = target.parentFile
                            if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
                                error("Could not unpack the backup")
                            }
                            var entryBytes = 0L
                            target.outputStream().use { output ->
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                    entryBytes += count
                                }
                            }
                            files += 1
                            bytes += entryBytes
                        }
                    }
                } finally {
                    input.closeEntry()
                }
            }
        }

        if (!infoFound) error("This file is not a Valenced backup")

        // Package-named default preferences change name when the app is cloned.
        remapSharedPrefs(extractDir, sourcePackage, targetPackage)

        // Theme, icon and plugin storage files hold absolute paths to the app data folder.
        val remap = remapDataPaths(extractDir, dataDir.absolutePath, sourcePackage, log)

        // Discord wraps its session data key with an Android Keystore key tied to the app.
        // Re-wrap the saved data key with this app's key so the restored login still decrypts.
        var note = ""
        val secureKey = meta?.optString(SECURE_KEY_FIELD, "").orEmpty()
        if (secureKey.isNotEmpty()) {
            val keyPrefs = File(File(extractDir, SHARED_PREFS_DIR), SECURE_KEY_PREFS)
            if (!rewrapWasmSecureKey(keyPrefs, secureKey)) {
                note = "The restored login key could not be updated for this app. Sign in again."
                log.w(note)
            }
        } else if (sourcePackage.isNotEmpty() && sourcePackage != targetPackage) {
            note = "This backup has no login key. The account may not restore on another app."
            log.w(note)
        }
        if (remap.changed > 0) {
            val pathNote = "Updated old file paths in ${remap.changed} files."
            note = if (note.isEmpty()) pathNote else "$note $pathNote"
        }

        swapRestoredData(dataDir, extractDir)
        extractDir.deleteRecursively()
        return RestoreOutcome(BackupStats(files, bytes), note)
    } catch (e: Throwable) {
        extractDir.deleteRecursively()
        throw e
    }
}

private fun remapSharedPrefs(extractDir: File, sourcePackage: String, targetPackage: String) {
    if (sourcePackage.isEmpty() || targetPackage.isEmpty() || sourcePackage == targetPackage) return
    val prefsDir = File(extractDir, SHARED_PREFS_DIR)
    val entries = prefsDir.listFiles()?.toList() ?: return
    for (entry in entries) {
        if (!entry.isFile) continue
        val name = entry.name
        if (!name.startsWith(sourcePackage)) continue
        val mappedName = targetPackage + name.removePrefix(sourcePackage)
        if (mappedName == name) continue
        runCatching { entry.copyTo(File(prefsDir, mappedName), overwrite = true) }
    }
}

private data class PathRemapResult(val changed: Int, val skipped: Int)

/** Matches a data path owned by another package that points at Valenced's own files. */
private val OTHER_APP_PATH = Regex(
    """/data/(?:user/[0-9]+|data)/[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+(?=/files/(?:valenced|pyoncord)/)""",
)

/** The same path when Android's JSON writer wrote each slash as `\/`. */
private val OTHER_APP_PATH_ESCAPED = Regex(
    """\\/data\\/(?:user\\/[0-9]+|data)\\/[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+(?=\\/files\\/(?:valenced|pyoncord)\\/)""",
)

/**
 * Rewrites absolute app data paths under another package folder in JSON and XML files.
 * Theme choices, plugin storage and preferences use paths under the old package folder.
 */
private fun remapDataPaths(
    extractDir: File,
    targetDataDir: String,
    sourcePackage: String,
    log: Logger,
): PathRemapResult = rewriteDataPaths(listOf(extractDir), targetDataDir, sourcePackage, log)

/**
 * Fixes old package paths left in plugin storage after a clone or an earlier restore.
 * Runs at boot before plugins load, so restored themes, fonts, icons and backgrounds can load.
 */
private fun repairOldDataPaths(dataDir: File, log: Logger) {
    val roots = listOf(
        File(dataDir, "shared_prefs"),
        File(File(dataDir, "files/valenced/plugins"), "storage"),
        File(dataDir, "files/pyoncord"),
    )
    rewriteDataPaths(roots, dataDir.absolutePath, "", log)
}

private fun rewriteDataPaths(
    roots: List<File>,
    targetDataDir: String,
    sourcePackage: String,
    log: Logger,
): PathRemapResult {
    val replacement = Regex.escapeReplacement(targetDataDir)
    val escapedReplacement = Regex.escapeReplacement(targetDataDir.replace("/", "\\/"))
    val exact = sourcePackage.takeIf { it.isNotEmpty() }?.let {
        Regex(
            """/data/(?:user/[0-9]+|data)/${Regex.escape(it)}(?=[^A-Za-z0-9._-]|$)""",
        )
    }
    val exactEscaped = sourcePackage.takeIf { it.isNotEmpty() }?.let {
        Regex(
            """\\/data\\/(?:user\\/[0-9]+|data)\\/${Regex.escape(it)}(?=[^A-Za-z0-9._-]|$)""",
        )
    }
    var changed = 0
    var skipped = 0

    fun handle(file: File) {
        if (!file.isFile) return
        val name = file.name
        if (!name.endsWith(".json") && !name.endsWith(".xml")) return
        if (file.length() > MAX_PATH_FILE_BYTES) {
            if (name == "state.json" || name == "storage.json") skipped += 1
            return
        }
        val text = runCatching { file.readText() }.getOrNull() ?: return
        var updated = if (exactEscaped != null) exactEscaped.replace(text, escapedReplacement) else text
        if (exact != null) updated = exact.replace(updated, replacement)
        updated = OTHER_APP_PATH_ESCAPED.replace(updated, escapedReplacement)
        updated = OTHER_APP_PATH.replace(updated, replacement)
        if (updated == text) return
        if (runCatching { file.writeText(updated) }.isSuccess) changed += 1
    }

    fun walk(dir: File) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) walk(child) else handle(child)
        }
    }

    roots.forEach(::walk)
    if (changed > 0) log.i("Updated old app data paths in $changed files")
    if (skipped > 0) log.w("Skipped $skipped large theme files while checking old paths")
    return PathRemapResult(changed, skipped)
}

private fun swapRestoredData(dataDir: File, extractDir: File) {
    val children = extractDir.listFiles()?.sortedBy { it.name } ?: emptyList()
    if (children.isEmpty()) error("The backup has no app data")

    val moved = mutableListOf<Pair<File, File?>>()
    try {
        for (child in children) {
            val target = File(dataDir, child.name)
            var old: File? = null
            if (target.exists()) {
                val previous = File(dataDir, ".restore-old-${child.name}")
                previous.deleteRecursively()
                if (!target.renameTo(previous)) {
                    error("Could not replace ${child.name}")
                }
                old = previous
            }

            var movedOk = child.renameTo(target)
            if (!movedOk) {
                movedOk = runCatching {
                    child.copyRecursively(target, overwrite = true)
                    child.deleteRecursively()
                    true
                }.getOrDefault(false)
            }
            if (!movedOk) {
                target.deleteRecursively()
                old?.renameTo(target)
                error("Could not restore ${child.name}")
            }
            moved.add(target to old)
        }
    } catch (e: Throwable) {
        for ((target, old) in moved.asReversed()) {
            target.deleteRecursively()
            if (old != null) old.renameTo(target)
        }
        throw e
    }

    for ((_, old) in moved) old?.deleteRecursively()
}

private fun readPrefString(file: File, name: String): String? {
    if (!file.isFile) return null
    val text = runCatching { file.readText() }.getOrNull() ?: return null
    val pattern = Regex("""<string name="${Regex.escape(name)}">([^<]*)</string>""")
    return pattern.find(text)?.groupValues?.get(1)
}

private fun setPrefStringInXml(xml: String, name: String, value: String): String {
    val element = Regex("""<string name="${Regex.escape(name)}">[^<]*</string>""")
    val replacement = """<string name="$name">$value</string>"""
    if (element.containsMatchIn(xml)) {
        return element.replace(xml) { replacement }
    }
    val emptyMap = Regex("""<map\s*/>""")
    if (emptyMap.containsMatchIn(xml)) {
        return emptyMap.replace(xml) { """<map>$replacement</map>""" }
    }
    if (xml.contains("</map>")) {
        return xml.replace("</map>", "$replacement</map>")
    }
    return xml
}

/** Reads the Android Keystore-wrapped data key that protects Discord's secure storage. */
private fun readWasmDataKey(dataDir: File): String? = runCatching {
    val prefsFile = File(File(dataDir, SHARED_PREFS_DIR), SECURE_KEY_PREFS)
    val stored = readPrefString(prefsFile, DATA_KEY_NAME) ?: return@runCatching null
    val wrapped = Base64.decode(stored, Base64.NO_WRAP)
    if (wrapped.size <= 12) return@runCatching null
    val key = getExistingWasmKey() ?: return@runCatching null
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, wrapped, 0, 12))
    val raw = cipher.doFinal(wrapped, 12, wrapped.size - 12)
    Base64.encodeToString(raw, Base64.NO_WRAP)
}.getOrNull()

private fun getExistingWasmKey(): SecretKey? = runCatching {
    val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    val entry = keyStore.getEntry(KEYSTORE_ALIAS, null)
    (entry as? KeyStore.SecretKeyEntry)?.secretKey
}.getOrNull()

private fun getOrCreateWasmKey(): SecretKey? {
    getExistingWasmKey()?.let { return it }
    return runCatching {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        generator.generateKey()
    }.getOrNull()
}

/** Re-encrypts the restored data key with this app's own Android Keystore key. */
private fun rewrapWasmSecureKey(prefsFile: File, rawDataKeyBase64: String): Boolean = runCatching {
    val raw = Base64.decode(rawDataKeyBase64, Base64.NO_WRAP)
    val key = getOrCreateWasmKey() ?: return@runCatching false
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val sealed = cipher.iv + cipher.doFinal(raw)
    val wrapped = Base64.encodeToString(sealed, Base64.NO_WRAP)

    val xml = if (prefsFile.isFile) {
        prefsFile.readText()
    } else {
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n</map>\n"
    }
    val updated = setPrefStringInXml(xml, DATA_KEY_NAME, wrapped)
    if (updated == xml && !xml.contains(wrapped)) return@runCatching false
    prefsFile.parentFile?.mkdirs()
    prefsFile.writeText(updated)
    true
}.getOrDefault(false)
