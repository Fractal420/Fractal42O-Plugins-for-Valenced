@file:JvmName("FreeAppIcons")

package fractal420.valenced.freeappicons

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.os.Build
import app.valenced.plugins.plugin
import app.valenced.xposed.api.registerNativeAsyncMethod
import java.io.File

private const val ICON_FILE = "custom-icon.png"
private const val SHORTCUT_ID = "fractal420-custom-icon"
private const val ICON_SIZE = 432

/** Native half of Free App Icons: saves a picked image and pins a home screen shortcut with it. */
@Suppress("UNUSED")
val freeAppIcons = plugin {
    var appContext: Context? = null

    start {
        withAppContext { context ->
            appContext = context.applicationContext ?: context
        }

        // Copies the picked image into plugin storage as a square PNG. Returns its absolute path.
        registerNativeAsyncMethod("fractal420.free-app-icons.saveIcon") { args ->
            val path = args.firstOrNull() as? String ?: error("Missing image path")
            val source = File(path.removePrefix("file://"))
            check(source.isFile) { "Image file not found: $path" }

            val bitmap = BitmapFactory.decodeFile(source.absolutePath)
                ?: error("Could not read the image")
            val square = cropSquare(bitmap)
            val target = File(storageDir, ICON_FILE)

            try {
                target.outputStream().use { out ->
                    check(square.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        "Could not save the image"
                    }
                }
            } finally {
                if (square !== bitmap) square.recycle()
                bitmap.recycle()
            }

            target.absolutePath
        }

        // Pins a home screen shortcut with the saved image that opens Discord.
        registerNativeAsyncMethod("fractal420.free-app-icons.pinShortcut") { args ->
            val label = (args.firstOrNull() as? String)
                ?.trim()
                ?.take(25)
                ?.takeIf { it.isNotEmpty() }
                ?: "Discord"
            val context = appContext ?: error("App context is not ready yet")

            check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                "Custom shortcut icons need Android 8.0 or newer"
            }

            val iconFile = File(storageDir, ICON_FILE)
            check(iconFile.isFile) { "Choose an image first" }

            val bitmap = BitmapFactory.decodeFile(iconFile.absolutePath)
                ?: error("Could not read the saved image")

            try {
                val manager = context.getSystemService(ShortcutManager::class.java)
                    ?: error("Shortcuts are not available")
                check(manager.isRequestPinShortcutSupported) {
                    "Your launcher does not support pinned shortcuts"
                }

                val launchIntent = context.packageManager
                    .getLaunchIntentForPackage(context.packageName)
                    ?: error("Could not find the Discord launch activity")
                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
                )

                val shortcut = ShortcutInfo.Builder(context, SHORTCUT_ID)
                    .setShortLabel(label)
                    .setLongLabel(label)
                    .setIcon(Icon.createWithBitmap(bitmap))
                    .setIntent(launchIntent)
                    .build()

                // requestPinShortcut does not change the label or icon of a shortcut
                // that is already on the home screen. Update it instead.
                val alreadyPinned = manager.pinnedShortcuts.any { it.id == SHORTCUT_ID }
                if (alreadyPinned) {
                    if (!manager.updateShortcuts(listOf(shortcut))) {
                        manager.requestPinShortcut(shortcut, null)
                    }
                } else {
                    manager.requestPinShortcut(shortcut, null)
                }
            } finally {
                bitmap.recycle()
            }
        }
    }
}

/** Center-crops [source] to a square and scales it to [ICON_SIZE]. */
private fun cropSquare(source: Bitmap): Bitmap {
    val size = minOf(source.width, source.height)
    val x = (source.width - size) / 2
    val y = (source.height - size) / 2
    val cropped = if (source.width == size && source.height == size) {
        source
    } else {
        Bitmap.createBitmap(source, x, y, size, size)
    }

    if (cropped.width == ICON_SIZE && cropped.height == ICON_SIZE) return cropped

    val scaled = Bitmap.createScaledBitmap(cropped, ICON_SIZE, ICON_SIZE, true)
    if (scaled !== cropped && cropped !== source) cropped.recycle()
    return scaled
}
