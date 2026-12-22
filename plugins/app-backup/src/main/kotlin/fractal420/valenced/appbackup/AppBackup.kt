@file:JvmName("AppBackup")

package fractal420.valenced.appbackup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CompletableDeferred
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

/** Native half of App Backup: zips the app data folder and loads a backup on the next start. */
@Suppress("UNUSED")
val appBackup = plugin {
    start {
        val scope: PluginScope = this
        val log = scope.log
        val late = scope.startedLate
        val appContext = AtomicReference<Context?>(null)

        installPickerHook(log)

        scope.withAppContext { context ->
            val app = context.applicationContext ?: context
            appContext.set(app)
            if (!late) {
                runCatching { applyPendingRestore(app, log) }
                    .onFailure { log.e("Could not apply the backup", it) }
            }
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
                val stats = context.contentResolver.openOutputStream(uri)?.use { output ->
                    writeBackup(context, output)
                } ?: error("Could not open the backup file for writing")
                mapOf(
                    "fileName" to displayName(context, uri, suggested),
                    "files" to stats.files,
                    "bytes" to stats.bytes.toDouble(),
                )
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
                val staging = stagingDir(context)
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
                    val info = readBackupInfo(zipFile)
                    val meta = JSONObject().apply {
                        put("fileName", displayName(context, uri, "valenced-backup.zip"))
                        put("createdAt", info.optLong("createdAt", 0L))
                        put("packageName", info.optString("package", ""))
                        put("size", zipFile.length())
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
            val staging = stagingDir(context)
            File(staging, RESTORE_ZIP).delete()
            File(staging, RESTORE_META).delete()
            true
        }

        // Returns the staged restore and the result of the last restore.
        registerNativeAsyncMethod("fractal420.app-backup.getStatus") {
            val context = appContext.get() ?: error("App context is not ready yet")
            statusMap(context)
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

private fun stagingDir(context: Context): File =
    File(File(context.applicationInfo.dataDir), STAGING_DIR)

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
)

private fun statusMap(context: Context): Map<String, Any?> {
    val staging = stagingDir(context)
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

    ZipOutputStream(BufferedOutputStream(output)).use { zip ->
        val info = JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("package", context.packageName)
            put("createdAt", System.currentTimeMillis())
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

private fun applyPendingRestore(context: Context, log: Logger) {
    val staging = stagingDir(context)
    val zipFile = File(staging, RESTORE_ZIP)
    if (!zipFile.isFile) return

    val metaFile = File(staging, RESTORE_META)
    val meta = readJson(metaFile)
    val result = runCatching { restoreFromZip(context, zipFile) }
    val stats = result.getOrNull()

    val resultJson = JSONObject().apply {
        put("ok", result.isSuccess)
        put("at", System.currentTimeMillis())
        put(
            "fileName",
            meta?.optString("fileName", "")?.takeIf { it.isNotEmpty() } ?: zipFile.name,
        )
        if (stats != null) {
            put("files", stats.files)
            put("bytes", stats.bytes.toDouble())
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

    if (stats != null) {
        log.i("Restore applied: ${stats.files} files, ${stats.bytes} bytes")
    } else {
        log.e("Restore failed", result.exceptionOrNull())
    }
}

private fun restoreFromZip(context: Context, zipFile: File): BackupStats {
    val dataDir = File(context.applicationInfo.dataDir)
    val staging = stagingDir(context)
    val extractDir = File(staging, EXTRACT_DIR)
    extractDir.deleteRecursively()
    if (!extractDir.mkdirs() && !extractDir.isDirectory) {
        error("Could not prepare the restore")
    }

    val buffer = ByteArray(BUFFER_SIZE)
    val extractRoot = extractDir.canonicalPath
    var infoFound = false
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
        swapRestoredData(dataDir, extractDir)
        extractDir.deleteRecursively()
        return BackupStats(files, bytes)
    } catch (e: Throwable) {
        extractDir.deleteRecursively()
        throw e
    }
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
