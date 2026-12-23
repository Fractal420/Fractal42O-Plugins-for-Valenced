@file:JvmName("ChatBubbles")

package fractal420.valenced.chatbubbles

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.ClickableSpan
import android.text.style.LeadingMarginSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import app.valenced.plugins.PluginScope
import app.valenced.plugins.plugin
import app.valenced.xposed.api.registerNativeMethod
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.Date
import java.util.WeakHashMap
import kotlin.math.abs

/** Native half of Chat Bubbles for Discord 358.15 and later. */
@Suppress("UNUSED")
val chatBubbles = plugin {
    var hooks: ChatBubbleHooks? = null
    var installError: String? = null

    start {
        val scope: PluginScope = this
        fun ensureHooks(): Boolean {
            hooks?.let { return true }
            return try {
                hooks = ChatBubbleHooks(scope)
                installError = null
                true
            } catch (e: Throwable) {
                installError = e.message ?: e.javaClass.simpleName
                scope.log.w("Chat Bubbles: hook install failed: $installError")
                false
            }
        }

        registerNativeMethod("fractal420.chat-bubbles.hook") {
            ensureHooks().also { if (it) hooks?.setEnabled(true) }
        }

        registerNativeMethod("fractal420.chat-bubbles.unhook") {
            hooks?.setEnabled(false)
            true
        }

        registerNativeMethod("fractal420.chat-bubbles.configure") { args ->
            val map = args.firstOrNull() as? Map<*, *> ?: return@registerNativeMethod false
            val config = BubbleConfig.fromMap(map)
            if (hooks == null) ensureHooks()
            hooks?.updateConfig(config)
            true
        }

        registerNativeMethod("fractal420.chat-bubbles.status") {
            if (hooks == null) ensureHooks()
            hooks?.status() ?: mapOf(
                "hooked" to false,
                "styled" to 0,
                "error" to (installError ?: "Not installed"),
            )
        }

        ensureHooks()
    }

    stop {
        hooks?.dispose()
        hooks = null
    }
}

private const val MESSAGE_VIEW = "com.discord.chat.presentation.message.MessageView"
private const val MESSAGE = "com.discord.chat.bridge.Message"
private const val ACCESSORIES_VIEW = "com.discord.chat.presentation.message.MessageAccessoriesView"
private const val CONTENT_VIEW = "com.discord.chat.presentation.message.view.MessageContentView"

private const val DISCORD_EPOCH = 1420070400000L
private const val PAD_H_DP = 12f
private const val PAD_V_DP = 8f
private const val RIGHT_GAP_DP = 8f
private const val BUBBLE_AVATAR_GAP_DP = 8f
private const val AVATAR_FALLBACK_DP = 40f
private const val AVATAR_MARGIN_FALLBACK_DP = 12f
private const val HEADER_MARGIN_FALLBACK_DP = 64f
private const val BUBBLE_LEFT_MIN_DP = 8f
private const val TAIL_W_DP = 5f
private const val TAIL_H_DP = 13f
private const val JOINED_DP = 7f

private val BUBBLE_TYPES = setOf(
    "DEFAULT",
    "REPLY",
    "CHAT_INPUT_COMMAND",
    "CONTEXT_MENU_COMMAND",
)
private val TIME_IN_TEXT = Regex("""\d{1,2}[:.]\d{2}(?:\s?[AaPp]\.?[Mm]\.?)?""")

private enum class Mode { NONE, OWN, OTHER }
private enum class BubbleStyle { AURORA, GLASS, NEON }
private enum class GroupPosition { ONLY, START, MIDDLE, END }

private class BubbleConfig(
    val style: BubbleStyle = BubbleStyle.AURORA,
    val ownTop: Int = 0xFF5865F2.toInt(),
    val ownBottom: Int = 0xFF7460F4.toInt(),
    val ownBorder: Int = 0x40FFFFFF,
    val ownText: Int = 0xFFFFFFFF.toInt(),
    val otherBg: Int = 0xFF242637.toInt(),
    val otherBorder: Int = 0x605865F2,
    val otherText: Int = 0xFFF2F3F5.toInt(),
    val palette: List<Int> = emptyList(),
    val bubbleRadiusDp: Float = 18f,
    val avatarRadiusDp: Float = 12f,
    val maxWidthPercent: Int = 78,
    val opacityPercent: Int = 100,
    val borderWidthDp: Float = 1f,
    val tails: Boolean = true,
    val tapForTime: Boolean = true,
    val colorByPerson: Boolean = true,
    val showInServers: Boolean = true,
) {
    fun otherColor(authorId: String?): Int {
        if (!colorByPerson || palette.isEmpty()) return otherBg
        val hash = authorId?.hashCode()?.let { if (it == Int.MIN_VALUE) 0 else abs(it) } ?: 0
        return palette[hash % palette.size]
    }

    companion object {
        fun fromMap(map: Map<*, *>): BubbleConfig {
            fun bool(key: String, fallback: Boolean) = map[key] as? Boolean ?: fallback
            fun number(key: String, fallback: Number) = (map[key] as? Number)?.toFloat() ?: fallback.toFloat()
            fun color(key: String, fallback: Int) = parseColor(map[key]) ?: fallback
            val styleName = map["style"] as? String
            val style = BubbleStyle.entries.firstOrNull {
                it.name.equals(styleName, ignoreCase = true)
            } ?: BubbleStyle.AURORA
            val palette = (map["palette"] as? List<*>)?.mapNotNull(::parseColor) ?: emptyList()
            return BubbleConfig(
                style = style,
                ownTop = color("ownTop", 0xFF5865F2.toInt()),
                ownBottom = color("ownBottom", 0xFF7460F4.toInt()),
                ownBorder = color("ownBorder", 0x40FFFFFF),
                ownText = color("ownText", 0xFFFFFFFF.toInt()),
                otherBg = color("otherBg", 0xFF242637.toInt()),
                otherBorder = color("otherBorder", 0x605865F2),
                otherText = color("otherText", 0xFFF2F3F5.toInt()),
                palette = palette,
                bubbleRadiusDp = number("bubbleRadius", 18f).coerceIn(4f, 32f),
                avatarRadiusDp = number("avatarRadius", 12f).coerceIn(0f, 32f),
                maxWidthPercent = number("maxWidth", 78).toInt().coerceIn(45, 95),
                opacityPercent = number("bubbleOpacity", 100).toInt().coerceIn(5, 100),
                borderWidthDp = number("borderWidth", 1f).coerceIn(0f, 4f),
                tails = bool("tails", true),
                tapForTime = bool("tapForTime", true),
                colorByPerson = bool("colorByPerson", true),
                showInServers = bool("showInServers", true),
            )
        }
    }
}

private class RowState(val accessories: ViewGroup?) {
    var mode = Mode.NONE
    var own = false
    var inGuild = false
    var bubbleType = false
    var messageId: String? = null
    var authorId: String? = null
    var timestamp: String? = null
    var position = GroupPosition.ONLY
    var supplier: Any? = null
    var listener: View.OnLayoutChangeListener? = null
}

private class SavedHeaderLayout(
    val marginStart: Int,
    val marginEnd: Int,
    val leftMargin: Int,
    val rightMargin: Int,
    val scales: List<Pair<View, Float>>,
)

private class SavedMarginSpan(
    val span: LeadingMarginSpan,
    val start: Int,
    val end: Int,
    val flags: Int,
)

private class SavedChild(
    val view: View,
    val translation: Float,
    val scale: Float,
)

private class SavedReplyLayout(
    val leading: View?,
    val order: List<View>,
    val previewChildren: List<SavedChild>,
    val leadingChildren: List<SavedChild>,
    val textPadding: IntArray?,
    val textDirection: Int?,
    val textGravity: Int?,
    val textAlignment: Int?,
) {
    var reversed = false
    var removedFrom: Spannable? = null
    var spans: List<SavedMarginSpan> = emptyList()
    var mirrorSpan: LeadingMarginSpan? = null
    var mirrorMargin: Int = -1
}

private class SavedAvatarLayout(
    val parentStart: Boolean,
    val parentLeft: Boolean,
    val parentEnd: Boolean,
    val parentRight: Boolean,
    val marginStart: Int,
    val marginEnd: Int,
    val leftMargin: Int,
    val rightMargin: Int,
)

private class SavedText(
    val background: Drawable?,
    val padding: IntArray,
    val colors: ColorStateList?,
    val maxWidth: Int,
    val translationX: Float,
    val bubble: BubbleDrawable,
)

private class ChatBubbleHooks(private val scope: PluginScope) {
    private val main = Handler(Looper.getMainLooper())
    private val messageViewClass = load(MESSAGE_VIEW)
    private val messageClass = load(MESSAGE)
    private val accessoriesClass = load(ACCESSORIES_VIEW)
    private val contentClass = load(CONTENT_VIEW)

    private val bind: Method = findBind()
    private val supplierIndex: Int = bind.parameterTypes.indexOfFirst {
        it.name == "kotlin.jvm.functions.Function0"
    }
    @Volatile
    private var invokeMethod: Method? = null

    private val isOwn: Method = messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.name == "isCurrentUserMessageAuthor"
    } ?: messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.name == "getIsCurrentUserMessageAuthor"
    } ?: error("Message.isCurrentUserMessageAuthor not found")

    private val guildId: Method? = messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.name.startsWith("getGuildId")
    }
    private val type: Method = messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.name == "getType"
    } ?: error("Message.getType not found")
    private val authorId: Method? = messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.name.startsWith("getAuthorId")
    }
    private val messageId: Method? = messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.returnType == String::class.java &&
            (it.name == "getId" || it.name.startsWith("getId-"))
    }
    private val timestamp: Method? = messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.returnType == String::class.java && it.name == "getTimestamp"
    }
    private val tooltip: Method? = messageClass.methods.firstOrNull {
        it.parameterTypes.isEmpty() && it.returnType == String::class.java && it.name == "getTimestampTooltip"
    }

    private val onMeasure: Method = TextView::class.java
        .getDeclaredMethod("onMeasure", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        .apply { isAccessible = true }
    private var remeasuring = false

    @Volatile
    private var enabled = true
    @Volatile
    private var config = BubbleConfig()
    @Volatile
    private var lastError: String? = null
    @Volatile
    private var styledCount = 0
    @Volatile
    private var appContext: Context? = null

    // Main thread only.
    private val rows = WeakHashMap<ViewGroup, RowState>()
    private val texts = WeakHashMap<TextView, SavedText>()
    private val movedAccessories = WeakHashMap<View, Float>()
    private val avatarSaved = WeakHashMap<View, Pair<ViewOutlineProvider?, Boolean>>()
    private val avatarLayouts = WeakHashMap<View, SavedAvatarLayout>()
    private val headerLayouts = WeakHashMap<View, SavedHeaderLayout>()
    private val replyLayouts = WeakHashMap<View, SavedReplyLayout>()
    private val replyWatchers = WeakHashMap<View, View.OnLayoutChangeListener>()
    private var staleScheduled = false
    private var tapRow: WeakReference<ViewGroup>? = null
    private var tapDownTime = 0L
    private var tapDownX = 0f
    private var tapDownY = 0f

    private val unhooks: List<XC_MethodHook.Unhook>

    init {
        val list = ArrayList<XC_MethodHook.Unhook>(3)
        list += XposedBridge.hookMethod(bind, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (!enabled) return
                try {
                    afterBind(param)
                } catch (e: Throwable) {
                    fail("bind", e)
                }
            }
        })
        list += XposedBridge.hookMethod(onMeasure, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                beforeMeasure(param)
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                afterMeasure(param)
            }
        })
        val dispatch = ViewGroup::class.java.getDeclaredMethod(
            "dispatchTouchEvent",
            MotionEvent::class.java,
        ).apply { isAccessible = true }
        list += XposedBridge.hookMethod(dispatch, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                beforeDispatch(param)
            }
        })
        unhooks = list
    }

    val signature: String = bind.toGenericString()

    private fun load(name: String): Class<*> = runCatching {
        scope.classLoader.loadClass(name)
    }.getOrElse { error("$name not found on this Discord version") }

    private fun findBind(): Method {
        val matches = messageViewClass.declaredMethods.filter { m ->
            val p = m.parameterTypes
            p.size > 6 && p[0].name == messageClass.name &&
                p.any { it.name == "kotlin.jvm.functions.Function0" }
        }.ifEmpty {
            messageViewClass.declaredMethods.filter { m ->
                val p = m.parameterTypes
                p.size > 6 && p[0].name == messageClass.name
            }
        }
        if (matches.isEmpty()) {
            error("MessageView bind method not found on this Discord version")
        }
        return matches.first().apply { isAccessible = true }
    }

    fun updateConfig(next: BubbleConfig) {
        config = next
        runOnMain { applyConfig() }
    }

    fun setEnabled(value: Boolean) {
        enabled = value
        runOnMain {
            if (value) applyConfig() else restoreAll()
        }
    }

    fun status(): Map<String, Any?> = mapOf(
        "hooked" to true,
        "styled" to styledCount,
        "method" to bind.name,
        "error" to lastError,
    )

    fun dispose() {
        enabled = false
        for (u in unhooks) runCatching { u.unhook() }
        runOnMain {
            restoreAll(detach = true)
            rows.clear()
            texts.clear()
        }
    }

    private fun fail(where: String, e: Throwable) {
        val message = "$where: ${e.javaClass.simpleName}"
        if (lastError != message) scope.log.w("Chat Bubbles: $message")
        lastError = message
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun afterBind(param: XC_MethodHook.MethodHookParam) {
        val row = param.thisObject as? ViewGroup ?: return
        if (appContext == null) appContext = row.context.applicationContext
        val state = rows.getOrPut(row) { newRow(row) }
        val message = param.args.getOrNull(0)
        if (message != null) readMessage(message, state) else state.bubbleType = false
        state.supplier = if (supplierIndex >= 0) param.args.getOrNull(supplierIndex) else null
        state.position = readPosition(state.supplier)

        state.mode = modeFor(state)
        styledCount = rows.values.count { it.mode != Mode.NONE }
        applyRowChrome(row, state)
        applyAvatar(row)
        val accessories = state.accessories
        if (accessories != null) {
            for (i in 0 until accessories.childCount) {
                val child = accessories.getChildAt(i) as? TextView ?: continue
                if (!contentClass.isInstance(child)) continue
                if (state.mode != Mode.NONE) {
                    styleText(child, state)
                    child.requestLayout()
                } else {
                    restoreText(child)
                    child.requestLayout()
                }
            }
            applyLayout(row, accessories, state)
        }
        state.accessories?.let { reshapeTexts(it, state) }
        scheduleStalePass(row)
    }

    private fun newRow(row: ViewGroup): RowState {
        val accessories = (0 until row.childCount)
            .map(row::getChildAt)
            .firstOrNull { accessoriesClass.isInstance(it) } as? ViewGroup
        val listener = accessories?.let { acc ->
            View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                try {
                    val state = rows[row] ?: return@OnLayoutChangeListener
                    applyLayout(row, v as ViewGroup, state)
                } catch (e: Throwable) {
                    fail("layout", e)
                }
            }.also(acc::addOnLayoutChangeListener)
        }
        return RowState(accessories).also { it.listener = listener }
    }

    private fun id(view: View, name: String): Int {
        val res = view.resources
        val own = res.getIdentifier(name, "id", view.context.packageName)
        return if (own != 0) own else res.getIdentifier(name, "id", "com.discord")
    }

    private fun readMessage(message: Any, state: RowState) {
        state.messageId = runCatching { messageId?.invoke(message) as? String }.getOrNull()
        state.authorId = runCatching { authorId?.invoke(message)?.toString() }.getOrNull()
        state.timestamp = readTime(message, state.messageId)
        state.own = runCatching { isOwn.invoke(message) == true }.getOrDefault(false)
        state.inGuild = runCatching { guildId?.invoke(message) != null }.getOrDefault(false)
        val typeName = runCatching { (type.invoke(message) as? Enum<*>)?.name }.getOrNull()
        state.bubbleType = typeName in BUBBLE_TYPES
    }

    private fun readTime(message: Any, id: String?): String? {
        val short = runCatching { timestamp?.invoke(message) as? String }.getOrNull()
        if (!short.isNullOrBlank()) return short
        val full = runCatching { tooltip?.invoke(message) as? String }.getOrNull()
        if (full != null && full.isNotBlank()) {
            return TIME_IN_TEXT.findAll(full).lastOrNull()?.value ?: full
        }
        return timeFromSnowflake(id)
    }

    private fun timeFromSnowflake(id: String?): String? {
        val snowflake = id?.toLongOrNull() ?: return null
        val context = appContext ?: return null
        val date = Date((snowflake ushr 22) + DISCORD_EPOCH)
        return runCatching { DateFormat.getTimeFormat(context).format(date) }.getOrNull()
    }

    private fun modeFor(state: RowState): Mode = when {
        !state.bubbleType -> Mode.NONE
        state.inGuild && !config.showInServers -> Mode.NONE
        state.own -> Mode.OWN
        else -> Mode.OTHER
    }

    private fun readPosition(supplier: Any?): GroupPosition {
        if (supplier == null) return GroupPosition.ONLY
        return try {
            val invoke = invokeMethod ?: findInvoke(supplier.javaClass).also { invokeMethod = it }
            val name = (invoke.invoke(supplier) as? Enum<*>)?.name
            GroupPosition.entries.firstOrNull { it.name == name } ?: GroupPosition.ONLY
        } catch (e: Throwable) {
            fail("position", e)
            GroupPosition.ONLY
        }
    }

    private fun findInvoke(cls: Class<*>): Method {
        var current: Class<*>? = cls
        while (current != null) {
            current.interfaces.firstOrNull {
                it.name == "kotlin.jvm.functions.Function0"
            }?.let { return it.getMethod("invoke") }
            current = current.superclass
        }
        error("Function0.invoke not found")
    }

    private fun applyRowChrome(row: ViewGroup, state: RowState, stopping: Boolean = false) {
        val header = row.findViewById<View>(id(row, "header"))
        val avatar = row.findViewById<View>(id(row, "author_avatar"))
        if (state.mode == Mode.OWN && !stopping) {
            val density = row.resources.displayMetrics.density
            if (header != null) placeOwnHeader(header, density)
            if (avatar != null) placeOwnAvatar(avatar, density)
            applyReplyMirror(row, mirrored = true)
        } else {
            if (header != null) restoreHeaderLayout(header)
            if (avatar != null) restoreAvatarLayout(avatar)
            applyReplyMirror(row, mirrored = false)
        }
    }

    private fun collectHeaderLeaves(view: View, out: MutableList<Pair<View, Float>>) {
        if (view is ViewGroup && view.childCount > 0) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i) ?: continue
                collectHeaderLeaves(child, out)
            }
        } else {
            out += view to view.scaleX
        }
    }

    private fun collectHeaderScales(header: View, out: MutableList<Pair<View, Float>>) {
        out += header to header.scaleX
        if (header is ViewGroup) {
            for (i in 0 until header.childCount) {
                val child = header.getChildAt(i) ?: continue
                collectHeaderLeaves(child, out)
            }
        }
    }

    private fun placeOwnHeader(header: View, density: Float) {
        val lp = header.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val saved = headerLayouts.getOrPut(header) {
            val scales = ArrayList<Pair<View, Float>>()
            collectHeaderScales(header, scales)
            SavedHeaderLayout(
                marginStart = lp.marginStart,
                marginEnd = lp.marginEnd,
                leftMargin = lp.leftMargin,
                rightMargin = lp.rightMargin,
                scales = scales,
            )
        }
        val start = saved.marginStart.takeIf { it > 0 }
            ?: saved.leftMargin.takeIf { it > 0 }
            ?: (HEADER_MARGIN_FALLBACK_DP * density + 0.5f).toInt()
        val end = saved.marginEnd.takeIf { it > 0 }
            ?: saved.rightMargin.takeIf { it > 0 }
            ?: 0
        lp.marginStart = end
        lp.leftMargin = end
        lp.marginEnd = start
        lp.rightMargin = start
        header.layoutParams = lp
        for ((view, _) in saved.scales) {
            if (view.scaleX != -1f) view.scaleX = -1f
        }
        header.requestLayout()
    }

    private fun restoreHeaderLayout(header: View) {
        val saved = headerLayouts.remove(header) ?: return
        val lp = header.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        lp.marginStart = saved.marginStart
        lp.marginEnd = saved.marginEnd
        lp.leftMargin = saved.leftMargin
        lp.rightMargin = saved.rightMargin
        header.layoutParams = lp
        for ((view, scale) in saved.scales) {
            if (view.scaleX != scale) view.scaleX = scale
        }
        header.requestLayout()
    }

    private fun placeOwnAvatar(avatar: View, density: Float) {
        val lp = avatar.layoutParams as? RelativeLayout.LayoutParams ?: return
        val saved = avatarLayouts.getOrPut(avatar) {
            SavedAvatarLayout(
                parentStart = lp.getRule(RelativeLayout.ALIGN_PARENT_START) != 0,
                parentLeft = lp.getRule(RelativeLayout.ALIGN_PARENT_LEFT) != 0,
                parentEnd = lp.getRule(RelativeLayout.ALIGN_PARENT_END) != 0,
                parentRight = lp.getRule(RelativeLayout.ALIGN_PARENT_RIGHT) != 0,
                marginStart = lp.marginStart,
                marginEnd = lp.marginEnd,
                leftMargin = lp.leftMargin,
                rightMargin = lp.rightMargin,
            )
        }
        val margin = saved.marginStart.takeIf { it > 0 }
            ?: saved.leftMargin.takeIf { it > 0 }
            ?: (AVATAR_MARGIN_FALLBACK_DP * density + 0.5f).toInt()
        lp.removeRule(RelativeLayout.ALIGN_PARENT_START)
        lp.removeRule(RelativeLayout.ALIGN_PARENT_LEFT)
        lp.removeRule(RelativeLayout.ALIGN_PARENT_END)
        lp.removeRule(RelativeLayout.ALIGN_PARENT_RIGHT)
        lp.addRule(RelativeLayout.ALIGN_PARENT_END, RelativeLayout.TRUE)
        lp.marginStart = 0
        lp.leftMargin = 0
        lp.marginEnd = margin
        lp.rightMargin = margin
        avatar.layoutParams = lp
    }

    private fun restoreAvatarLayout(avatar: View) {
        val saved = avatarLayouts.remove(avatar) ?: return
        val lp = avatar.layoutParams as? RelativeLayout.LayoutParams ?: return
        lp.removeRule(RelativeLayout.ALIGN_PARENT_START)
        lp.removeRule(RelativeLayout.ALIGN_PARENT_LEFT)
        lp.removeRule(RelativeLayout.ALIGN_PARENT_END)
        lp.removeRule(RelativeLayout.ALIGN_PARENT_RIGHT)
        if (saved.parentStart) lp.addRule(RelativeLayout.ALIGN_PARENT_START, RelativeLayout.TRUE)
        if (saved.parentLeft) lp.addRule(RelativeLayout.ALIGN_PARENT_LEFT, RelativeLayout.TRUE)
        if (saved.parentEnd) lp.addRule(RelativeLayout.ALIGN_PARENT_END, RelativeLayout.TRUE)
        if (saved.parentRight) lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT, RelativeLayout.TRUE)
        lp.marginStart = saved.marginStart
        lp.marginEnd = saved.marginEnd
        lp.leftMargin = saved.leftMargin
        lp.rightMargin = saved.rightMargin
        avatar.layoutParams = lp
    }

    private fun replyTextView(row: ViewGroup, preview: View): TextView? =
        preview.findViewById<TextView>(id(row, "reply_text"))

    private fun replyLeadingView(row: ViewGroup, preview: View): View? =
        preview.findViewById<View>(id(row, "reply_leading_views"))

    private fun watchReply(row: ViewGroup, preview: View) {
        if (replyWatchers.containsKey(preview)) return
        val ref = WeakReference(row)
        val watcher = View.OnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            try {
                val parent = ref.get() ?: return@OnLayoutChangeListener
                updateOwnReply(parent, view)
            } catch (e: Throwable) {
                fail("reply", e)
            }
        }
        replyWatchers[preview] = watcher
        preview.addOnLayoutChangeListener(watcher)
    }

    private fun updateOwnReply(row: ViewGroup, preview: View) {
        val saved = replyLayouts[preview] ?: return
        if (preview.width <= 0) return
        val group = preview as? ViewGroup ?: return
        val leadingId = id(row, "reply_leading_views")
        val textId = id(row, "reply_text")
        for (child in saved.previewChildren) {
            val view = child.view
            if (view.parent !== group || view.visibility != View.VISIBLE) continue
            val tx = (preview.width - view.left - view.right).toFloat()
            if (view.translationX != tx) view.translationX = tx
            val scale = if (view.id == leadingId || view.id == textId) 1f else -1f
            if (view.scaleX != scale) view.scaleX = scale
        }
        for (child in saved.leadingChildren) {
            if (child.view.scaleX != 1f) child.view.scaleX = 1f
        }
        val text = replyTextView(row, preview) ?: return
        if (text.scaleX != 1f) text.scaleX = 1f
        var relayout = false
        if (text.textDirection != View.TEXT_DIRECTION_RTL) {
            text.textDirection = View.TEXT_DIRECTION_RTL
            relayout = true
        }
        val padding = saved.textPadding
        if (padding != null) {
            val left = padding[2]
            val top = padding[1]
            val right = padding[0]
            val bottom = padding[3]
            if (text.paddingLeft != left || text.paddingTop != top ||
                text.paddingRight != right || text.paddingBottom != bottom
            ) {
                text.setPadding(left, top, right, bottom)
                relayout = true
            }
        }
        val gravity = saved.textGravity
        if (gravity != null) {
            val horizontal = Gravity.getAbsoluteGravity(gravity, View.LAYOUT_DIRECTION_LTR) and
                Gravity.HORIZONTAL_GRAVITY_MASK
            val wantHorizontal = when (horizontal) {
                Gravity.LEFT -> Gravity.END
                Gravity.RIGHT -> Gravity.START
                else -> gravity and Gravity.HORIZONTAL_GRAVITY_MASK
            }
            val want = (gravity and Gravity.HORIZONTAL_GRAVITY_MASK.inv()) or wantHorizontal
            if (text.gravity != want) {
                text.gravity = want
                relayout = true
            }
        }
        val alignment = saved.textAlignment
        val wantAlignment = when (alignment) {
            View.TEXT_ALIGNMENT_VIEW_START -> View.TEXT_ALIGNMENT_VIEW_END
            View.TEXT_ALIGNMENT_VIEW_END -> View.TEXT_ALIGNMENT_VIEW_START
            else -> alignment
        }
        if (wantAlignment != null && text.textAlignment != wantAlignment) {
            text.textAlignment = wantAlignment
            relayout = true
        }
        val builder = text.text as? Spannable
        if (builder != null && builder.length > 0) {
            val originalMargin = saved.spans.sumOf { item ->
                runCatching { item.span.getLeadingMargin(true) }.getOrDefault(0)
            }.coerceAtLeast(0)
            val leading = saved.leading
            val geometryMargin = if (leading != null) {
                (leading.right - text.left).coerceAtLeast(0)
            } else {
                0
            }
            val margin = if (originalMargin > 0) originalMargin else geometryMargin
            val existing = saved.mirrorSpan
            val existingStart = existing?.let { builder.getSpanStart(it) } ?: -1
            if (margin > 0 && (existing == null || existingStart < 0 || saved.mirrorMargin != margin)) {
                if (existing != null && existingStart >= 0) {
                    runCatching { builder.removeSpan(existing) }
                }
                val span = LeadingMarginSpan.Standard(margin, 0)
                val flags = saved.spans.firstOrNull()?.flags ?: Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                runCatching { builder.setSpan(span, 0, builder.length, flags) }
                saved.mirrorSpan = span
                saved.mirrorMargin = margin
                relayout = true
            }
        }
        if (relayout) text.requestLayout()
    }

    private fun restoreReplyMirror(row: ViewGroup, preview: View) {
        replyWatchers.remove(preview)?.let(preview::removeOnLayoutChangeListener)
        val saved = replyLayouts.remove(preview) ?: return
        for (child in saved.previewChildren) {
            val view = child.view
            if (view.translationX != child.translation) view.translationX = child.translation
            if (view.scaleX != child.scale) view.scaleX = child.scale
        }
        for (child in saved.leadingChildren) {
            if (child.view.scaleX != child.scale) child.view.scaleX = child.scale
        }
        val leading = saved.leading
        if (leading is ViewGroup && saved.reversed) {
            val params = saved.order.map { it.layoutParams }
            leading.removeAllViews()
            for (i in saved.order.indices) leading.addView(saved.order[i], params[i])
            saved.reversed = false
        }
        val text = replyTextView(row, preview) ?: return
        val padding = saved.textPadding
        if (padding != null && (text.paddingLeft != padding[0] || text.paddingTop != padding[1] ||
                text.paddingRight != padding[2] || text.paddingBottom != padding[3])
        ) {
            text.setPadding(padding[0], padding[1], padding[2], padding[3])
        }
        val direction = saved.textDirection
        if (direction != null && text.textDirection != direction) text.textDirection = direction
        val gravity = saved.textGravity
        if (gravity != null && text.gravity != gravity) text.gravity = gravity
        val alignment = saved.textAlignment
        if (alignment != null && text.textAlignment != alignment) text.textAlignment = alignment
        val builder = text.text as? Spannable
        if (builder != null) {
            val mirror = saved.mirrorSpan
            if (mirror != null && builder.getSpanStart(mirror) >= 0) {
                runCatching { builder.removeSpan(mirror) }
            }
            saved.mirrorSpan = null
            saved.mirrorMargin = -1
            if (saved.removedFrom === builder) {
                for (item in saved.spans) {
                    if (builder.getSpanStart(item.span) < 0) {
                        runCatching { builder.setSpan(item.span, item.start, item.end, item.flags) }
                    }
                }
            }
        }
        text.requestLayout()
    }

    private fun applyReplyMirror(row: ViewGroup, mirrored: Boolean) {
        val preview = row.findViewById<View>(id(row, "reply_preview_view")) ?: return
        if (!mirrored) {
            restoreReplyMirror(row, preview)
            return
        }
        val group = preview as? ViewGroup ?: return
        val leading = replyLeadingView(row, preview)
        val text = replyTextView(row, preview)
        val saved = replyLayouts.getOrPut(preview) {
            val previewChildren = ArrayList<SavedChild>()
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i) ?: continue
                previewChildren += SavedChild(child, child.translationX, child.scaleX)
            }
            val order = ArrayList<View>()
            val leadingChildren = ArrayList<SavedChild>()
            if (leading is ViewGroup) {
                for (i in 0 until leading.childCount) {
                    val item = leading.getChildAt(i) ?: continue
                    order += item
                    leadingChildren += SavedChild(item, item.translationX, item.scaleX)
                }
            }
            SavedReplyLayout(
                leading = leading,
                order = order,
                previewChildren = previewChildren,
                leadingChildren = leadingChildren,
                textPadding = text?.let {
                    intArrayOf(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom)
                },
                textDirection = text?.textDirection,
                textGravity = text?.gravity,
                textAlignment = text?.textAlignment,
            )
        }
        val head = saved.leading
        if (head is ViewGroup && !saved.reversed && saved.order.size > 1) {
            val params = saved.order.map { it.layoutParams }
            head.removeAllViews()
            for (i in saved.order.indices.reversed()) head.addView(saved.order[i], params[i])
            saved.reversed = true
        }
        if (text != null) {
            val builder = text.text as? Spannable
            if (builder != null && saved.removedFrom !== builder) {
                val spans = ArrayList<SavedMarginSpan>()
                for (span in builder.getSpans(0, builder.length, LeadingMarginSpan::class.java)) {
                    spans += SavedMarginSpan(
                        span = span,
                        start = builder.getSpanStart(span),
                        end = builder.getSpanEnd(span),
                        flags = builder.getSpanFlags(span),
                    )
                }
                saved.spans = spans
                saved.removedFrom = builder
                saved.mirrorSpan = null
                saved.mirrorMargin = -1
                for (item in spans) runCatching { builder.removeSpan(item.span) }
                text.requestLayout()
            }
        }
        watchReply(row, preview)
        updateOwnReply(row, preview)
    }

    private fun ownBubbleInset(row: View, density: Float): Int {
        val avatar = row.findViewById<View>(id(row, "author_avatar"))
        val lp = avatar?.layoutParams
        val width = avatar?.width?.takeIf { it > 0 }
            ?: lp?.width?.takeIf { it > 0 }
            ?: (AVATAR_FALLBACK_DP * density + 0.5f).toInt()
        val margin = when {
            lp is RelativeLayout.LayoutParams && lp.marginEnd > 0 -> lp.marginEnd
            lp is RelativeLayout.LayoutParams && lp.rightMargin > 0 -> lp.rightMargin
            else -> (AVATAR_MARGIN_FALLBACK_DP * density + 0.5f).toInt()
        }
        val gap = (BUBBLE_AVATAR_GAP_DP * density + 0.5f).toInt()
        return width + margin + gap
    }

    private fun applyAvatar(row: ViewGroup) {
        val avatar = row.findViewById<View>(id(row, "author_avatar")) ?: return
        val radius = config.avatarRadiusDp * avatar.resources.displayMetrics.density
        if (radius <= 0f) {
            restoreAvatar(avatar)
            return
        }
        if (!avatarSaved.containsKey(avatar)) {
            avatarSaved[avatar] = avatar.outlineProvider to avatar.clipToOutline
        }
        avatar.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                if (view.width > 0 && view.height > 0) {
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
        }
        avatar.clipToOutline = true
        avatar.invalidateOutline()
    }

    private fun restoreAvatar(avatar: View) {
        val saved = avatarSaved.remove(avatar) ?: return
        avatar.outlineProvider = saved.first
        avatar.clipToOutline = saved.second
        avatar.invalidateOutline()
    }

    private fun shapeBubble(bubble: BubbleDrawable, state: RowState) {
        val joinTop = state.position == GroupPosition.MIDDLE || state.position == GroupPosition.END
        val joinBottom = state.position == GroupPosition.START || state.position == GroupPosition.MIDDLE
        bubble.setShape(
            tailRight = state.mode == Mode.OWN,
            joinTop = joinTop,
            joinBottom = joinBottom,
            tails = config.tails,
        )
    }

    private fun styleText(text: TextView, state: RowState) {
        val mode = state.mode
        if (mode == Mode.NONE) {
            restoreText(text)
            return
        }
        val saved = texts.getOrPut(text) {
            SavedText(
                background = text.background,
                padding = intArrayOf(
                    text.paddingLeft,
                    text.paddingTop,
                    text.paddingRight,
                    text.paddingBottom,
                ),
                colors = text.textColors,
                maxWidth = text.maxWidth,
                translationX = text.translationX,
                bubble = BubbleDrawable(),
            )
        }
        val density = text.resources.displayMetrics.density
        val bubble = saved.bubble
        val radius = config.bubbleRadiusDp * density
        val tailWidth = TAIL_W_DP * density
        val strokeWidth = config.borderWidthDp * density
        bubble.configure(
            radiusPx = radius,
            smallRadiusPx = JOINED_DP * density,
            tailWidthPx = tailWidth,
            tailHeightPx = TAIL_H_DP * density,
            strokeWidthPx = strokeWidth,
        )
        val own = mode == Mode.OWN
        val baseTop = if (own) config.ownTop else config.otherColor(state.authorId)
        val baseBottom = if (own) config.ownBottom else config.otherColor(state.authorId)
        val baseStroke = if (own) config.ownBorder else config.otherBorder
        bubble.setColors(
            top = applyOpacity(baseTop, config.opacityPercent),
            bottom = applyOpacity(baseBottom, config.opacityPercent),
            stroke = applyOpacity(baseStroke, config.opacityPercent),
        )
        shapeBubble(bubble, state)

        val padH = (PAD_H_DP * density + 0.5f).toInt()
        val padV = (PAD_V_DP * density + 0.5f).toInt()
        val tailReserve = if (config.tails) (tailWidth + 0.5f).toInt() else 0
        val left = padH + if (!own && config.tails) tailReserve else 0
        val right = padH + if (own && config.tails) tailReserve else 0
        if (text.paddingLeft != left || text.paddingTop != padV ||
            text.paddingRight != right || text.paddingBottom != padV
        ) {
            text.setPadding(left, padV, right, padV)
        }
        if (text.background !== bubble) text.background = bubble
        val textColor = if (own) config.ownText else config.otherText
        if (text.currentTextColor != textColor) text.setTextColor(textColor)
    }

    private fun restoreText(text: TextView) {
        val saved = texts[text] ?: return
        if (text.background !== saved.background) text.background = saved.background
        if (text.paddingLeft != saved.padding[0] || text.paddingTop != saved.padding[1] ||
            text.paddingRight != saved.padding[2] || text.paddingBottom != saved.padding[3]
        ) {
            text.setPadding(saved.padding[0], saved.padding[1], saved.padding[2], saved.padding[3])
        }
        if (saved.colors != null && text.textColors != saved.colors) text.setTextColor(saved.colors)
        if (text.maxWidth != saved.maxWidth) text.maxWidth = saved.maxWidth
        if (text.translationX != saved.translationX) text.translationX = saved.translationX
    }

    private fun beforeMeasure(param: XC_MethodHook.MethodHookParam) {
        if (remeasuring) return
        val text = param.thisObject as? TextView ?: return
        if (!contentClass.isInstance(text)) return
        try {
            val state = rowOf(text)
            if (enabled && state != null && state.mode != Mode.NONE) styleText(text, state)
            else restoreText(text)
        } catch (e: Throwable) {
            fail("measure", e)
        }
    }

    private fun afterMeasure(param: XC_MethodHook.MethodHookParam) {
        if (remeasuring) return
        val text = param.thisObject as? TextView ?: return
        if (!contentClass.isInstance(text)) return
        if (!enabled) return
        val state = rowOf(text) ?: return
        if (state.mode == Mode.NONE || !texts.containsKey(text)) return
        try {
            val args = param.args
            val widthSpec = args[0] as Int
            val heightSpec = args[1] as Int
            val available = View.MeasureSpec.getSize(widthSpec)
            val row = text.parent?.parent as? View
            val rowWidth = row?.width?.takeIf { it > 0 }
                ?: text.resources.displayMetrics.widthPixels
            var max = (rowWidth * (config.maxWidthPercent / 100f)).toInt().coerceAtLeast(1)
            if (state.mode == Mode.OWN && row != null) {
                val density = text.resources.displayMetrics.density
                val minLeft = (BUBBLE_LEFT_MIN_DP * density + 0.5f).toInt()
                val fit = rowWidth - ownBubbleInset(row, density) - minLeft
                if (fit > 0) max = minOf(max, fit)
            }
            val limit = if (available > 0) minOf(available, max) else max
            remeasuring = true
            try {
                onMeasure.invoke(
                    text,
                    View.MeasureSpec.makeMeasureSpec(limit, View.MeasureSpec.AT_MOST),
                    heightSpec,
                )
            } finally {
                remeasuring = false
            }
        } catch (e: Throwable) {
            remeasuring = false
            fail("remeasure", e)
        }
    }

    private fun rowOf(text: TextView): RowState? {
        val accessories = text.parent as? ViewGroup ?: return null
        if (!accessoriesClass.isInstance(accessories)) return null
        val row = accessories.parent as? ViewGroup ?: return null
        return rows[row]
    }

    private fun applyLayout(row: ViewGroup, accessories: ViewGroup, state: RowState) {
        if (!enabled) return
        val density = row.resources.displayMetrics.density
        val gap = if (state.mode == Mode.OWN) {
            ownBubbleInset(row, density)
        } else {
            (RIGHT_GAP_DP * density + 0.5f).toInt()
        }
        val target = accessories.width - accessories.paddingRight - gap
        for (i in 0 until accessories.childCount) {
            val child = accessories.getChildAt(i) ?: continue
            if (child is TextView && contentClass.isInstance(child)) {
                val saved = texts[child] ?: continue
                val translation = if (state.mode == Mode.OWN && child.width > 0 && accessories.width > 0) {
                    (target - child.right).coerceAtLeast(0).toFloat()
                } else {
                    saved.translationX
                }
                if (child.translationX != translation) child.translationX = translation
                continue
            }
            if (state.mode == Mode.OWN && child.width > 0) {
                val original = movedAccessories.getOrPut(child) { child.translationX }
                val span = (child as? ViewGroup)?.let { contentSpan(it, 0, 0) }
                    ?: (0 to child.width)
                val translation = original + (target - (child.left + span.second)).coerceAtLeast(0).toFloat()
                if (child.translationX != translation) child.translationX = translation
            } else {
                movedAccessories.remove(child)?.let {
                    if (child.translationX != it) child.translationX = it
                }
            }
        }
        if (state.mode == Mode.OWN) reshapeTexts(accessories, state)
    }

    private fun contentSpan(group: ViewGroup, x: Int, depth: Int): Pair<Int, Int>? {
        var left = Int.MAX_VALUE
        var right = Int.MIN_VALUE
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i) ?: continue
            if (child.visibility != View.VISIBLE || child.width <= 0 || child.height <= 0) continue
            val childX = x + child.left
            val inner = if (child is ViewGroup && child.background == null && depth < 5) {
                contentSpan(child, childX, depth + 1)
            } else {
                null
            }
            val (a, b) = inner ?: (childX to childX + child.width)
            left = minOf(left, a)
            right = maxOf(right, b)
        }
        return if (left <= right) left to right else null
    }

    private fun reshapeTexts(accessories: ViewGroup, state: RowState) {
        for (i in 0 until accessories.childCount) {
            val child = accessories.getChildAt(i) as? TextView ?: continue
            if (!contentClass.isInstance(child)) continue
            val saved = texts[child] ?: continue
            shapeBubble(saved.bubble, state)
        }
    }

    private fun scheduleStalePass(row: ViewGroup) {
        if (staleScheduled) return
        staleScheduled = true
        val list = row.parent
        main.post {
            staleScheduled = false
            try {
                val changed = ArrayList<Pair<ViewGroup, RowState>>()
                for ((other, state) in rows.entries.toList()) {
                    if (state.mode == Mode.NONE || other.parent !== list || !other.isAttachedToWindow) continue
                    val next = readPosition(state.supplier)
                    if (next != state.position) {
                        state.position = next
                        changed += other to state
                    }
                }
                for ((other, state) in changed) {
                    state.accessories?.let { reshapeTexts(it, state) }
                    other.invalidate()
                }
            } catch (e: Throwable) {
                fail("group", e)
            }
        }
    }

    private fun applyConfig() {
        if (!enabled) return
        for ((row, state) in rows.entries.toList()) {
            val next = modeFor(state)
            val changed = next != state.mode
            state.mode = next
            applyRowChrome(row, state)
            applyAvatar(row)
            val accessories = state.accessories ?: continue
            for (i in 0 until accessories.childCount) {
                val child = accessories.getChildAt(i) as? TextView ?: continue
                if (!contentClass.isInstance(child)) continue
                if (next != Mode.NONE) styleText(child, state) else restoreText(child)
                if (changed) child.requestLayout()
            }
            applyLayout(row, accessories, state)
        }
        styledCount = rows.values.count { it.mode != Mode.NONE }
    }

    private fun restoreAll(detach: Boolean = false) {
        for ((row, state) in rows.entries.toList()) {
            state.mode = Mode.NONE
            applyRowChrome(row, state, stopping = true)
            state.accessories?.let { accessories ->
                for (i in 0 until accessories.childCount) {
                    val child = accessories.getChildAt(i) ?: continue
                    if (child is TextView && contentClass.isInstance(child)) {
                        restoreText(child)
                        child.requestLayout()
                    } else {
                        movedAccessories.remove(child)?.let {
                            if (child.translationX != it) child.translationX = it
                        }
                    }
                }
            }
            if (detach) {
                state.listener?.let { state.accessories?.removeOnLayoutChangeListener(it) }
                state.listener = null
            }
        }
        for (text in texts.keys.toList()) {
            restoreText(text)
        }
        for (avatar in avatarSaved.keys.toList()) restoreAvatar(avatar)
        for (avatar in avatarLayouts.keys.toList()) restoreAvatarLayout(avatar)
        avatarLayouts.clear()
        for (header in headerLayouts.keys.toList()) restoreHeaderLayout(header)
        headerLayouts.clear()
        for ((view, tx) in movedAccessories.entries.toList()) {
            if (view.translationX != tx) view.translationX = tx
        }
        movedAccessories.clear()
        styledCount = 0
        rows.clear()
        texts.clear()
    }

    private fun bubbleTextAt(state: RowState, rawX: Float, rawY: Float): TextView? {
        val accessories = state.accessories ?: return null
        val loc = IntArray(2)
        for (i in 0 until accessories.childCount) {
            val child = accessories.getChildAt(i) as? TextView ?: continue
            if (!contentClass.isInstance(child) || texts[child] == null || child.visibility != View.VISIBLE) continue
            child.getLocationOnScreen(loc)
            if (rawX >= loc[0] && rawX < loc[0] + child.width &&
                rawY >= loc[1] && rawY < loc[1] + child.height
            ) {
                return child
            }
        }
        return null
    }

    private fun onClickableSpan(text: TextView, rawX: Float, rawY: Float): Boolean {
        val layout = text.layout ?: return true
        val spanned = text.text as? Spanned ?: return false
        val loc = IntArray(2)
        text.getLocationOnScreen(loc)
        val x = text.scrollX + (rawX - loc[0]) - text.totalPaddingLeft
        val y = text.scrollY + (rawY - loc[1]) - text.totalPaddingTop
        val line = layout.getLineForVertical(y.toInt())
        val left = layout.getLineLeft(line)
        val right = layout.getLineRight(line)
        val offset = layout.getOffsetForHorizontal(line, x.coerceIn(left, right))
        if (spanned.getSpans(offset, offset, ClickableSpan::class.java).isNotEmpty()) return true
        if (x > right || x < left) {
            val start = layout.getLineStart(line)
            val end = layout.getLineEnd(line)
            if (spanned.getSpans(start, end, ClickableSpan::class.java).isNotEmpty()) return true
        }
        return false
    }

    private fun beforeDispatch(param: XC_MethodHook.MethodHookParam) {
        if (!enabled || !config.tapForTime) return
        val row = param.thisObject as? ViewGroup ?: return
        val state = rows[row] ?: return
        val event = param.args.getOrNull(0) as? MotionEvent ?: return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (state.mode == Mode.NONE) return
                val text = bubbleTextAt(state, event.rawX, event.rawY) ?: return
                if (onClickableSpan(text, event.rawX, event.rawY)) return
                tapRow = WeakReference(row)
                tapDownTime = event.eventTime
                tapDownX = event.rawX
                tapDownY = event.rawY
            }
            MotionEvent.ACTION_MOVE -> {
                if (tapRow?.get() !== row) return
                val slop = ViewConfiguration.get(row.context).scaledTouchSlop
                if (abs(event.rawX - tapDownX) > slop || abs(event.rawY - tapDownY) > slop) {
                    tapRow = null
                }
            }
            MotionEvent.ACTION_UP -> {
                if (tapRow?.get() !== row) return
                tapRow = null
                if (state.mode == Mode.NONE) return
                val slop = ViewConfiguration.get(row.context).scaledTouchSlop
                if (abs(event.rawX - tapDownX) > slop || abs(event.rawY - tapDownY) > slop) return
                if (event.eventTime - tapDownTime > ViewConfiguration.getLongPressTimeout()) return
                val label = state.timestamp ?: timeFromSnowflake(state.messageId)
                if (!label.isNullOrBlank()) {
                    Toast.makeText(row.context, label, Toast.LENGTH_SHORT).show()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (tapRow?.get() === row) tapRow = null
            }
        }
    }
}

private class BubbleDrawable : Drawable() {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val body = Path()
    private val tail = Path()
    private val shape = Path()
    private val merged = Path()
    private val rect = RectF()
    private val radii = FloatArray(8)

    private var radiusPx = 0f
    private var smallRadiusPx = 0f
    private var tailWidthPx = 0f
    private var tailHeightPx = 0f
    private var strokeWidthPx = 0f
    private var topColor = Color.TRANSPARENT
    private var bottomColor = Color.TRANSPARENT
    private var strokeColor = Color.TRANSPARENT
    private var tailRight = true
    private var joinTop = false
    private var joinBottom = false
    private var tails = true

    fun configure(
        radiusPx: Float,
        smallRadiusPx: Float,
        tailWidthPx: Float,
        tailHeightPx: Float,
        strokeWidthPx: Float,
    ) {
        if (this.radiusPx == radiusPx && this.smallRadiusPx == smallRadiusPx &&
            this.tailWidthPx == tailWidthPx && this.tailHeightPx == tailHeightPx &&
            this.strokeWidthPx == strokeWidthPx
        ) return
        this.radiusPx = radiusPx
        this.smallRadiusPx = smallRadiusPx
        this.tailWidthPx = tailWidthPx
        this.tailHeightPx = tailHeightPx
        this.strokeWidthPx = strokeWidthPx
        rebuild()
        invalidateSelf()
    }

    fun setColors(top: Int, bottom: Int, stroke: Int) {
        if (topColor == top && bottomColor == bottom && strokeColor == stroke) return
        topColor = top
        bottomColor = bottom
        strokeColor = stroke
        rebuild()
        invalidateSelf()
    }

    fun setShape(tailRight: Boolean, joinTop: Boolean, joinBottom: Boolean, tails: Boolean) {
        if (this.tailRight == tailRight && this.joinTop == joinTop &&
            this.joinBottom == joinBottom && this.tails == tails
        ) return
        this.tailRight = tailRight
        this.joinTop = joinTop
        this.joinBottom = joinBottom
        this.tails = tails
        rebuild()
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuild()
    }

    private fun rebuild() {
        body.reset()
        tail.reset()
        shape.reset()
        merged.reset()
        val b = bounds
        if (b.isEmpty) {
            fillPaint.shader = null
            return
        }
        val reserve = if (tails) tailWidthPx else 0f
        val inset = if (strokeWidthPx > 0f) strokeWidthPx / 2f else 0f
        val left = b.left.toFloat() + inset
        val top = b.top.toFloat() + inset
        val right = b.right.toFloat() - reserve - inset
        val bottom = b.bottom.toFloat() - inset
        if (right <= left || bottom <= top) {
            fillPaint.shader = null
            return
        }
        rect.set(left, top, right, bottom)
        val maxRadius = minOf(rect.width(), rect.height()) / 2f
        val farTop = minOf(radiusPx, maxRadius)
        val farBottom = minOf(radiusPx, maxRadius)
        val nearTop = minOf(if (joinTop) smallRadiusPx else radiusPx, maxRadius)
        val nearBottom = minOf(if (joinBottom) smallRadiusPx else radiusPx, maxRadius)
        radii[0] = farTop
        radii[1] = farTop
        radii[2] = nearTop
        radii[3] = nearTop
        radii[4] = nearBottom
        radii[5] = nearBottom
        radii[6] = farBottom
        radii[7] = farBottom
        body.addRoundRect(rect, radii, Path.Direction.CW)

        if (tails && !joinBottom) {
            val r = rect.right
            val bt = rect.bottom
            val h = minOf(tailHeightPx, rect.height() / 2f)
            val w = tailWidthPx
            val tipX = r + reserve
            tail.moveTo(r, bt - h)
            tail.cubicTo(r, bt - h * 0.35f, r + w * 0.45f, bt, tipX, bt)
            tail.quadTo(r - w * 0.5f, bt, r - w * 2f, bt - w * 0.8f)
            tail.lineTo(r - w * 2f, bt - h)
            tail.close()
        }

        shape.set(body)
        if (!tail.isEmpty) {
            if (merged.op(body, tail, Path.Op.UNION)) shape.set(merged) else shape.addPath(tail)
        }

        if (topColor == bottomColor) {
            fillPaint.shader = null
            fillPaint.color = topColor
        } else {
            fillPaint.color = Color.WHITE
            fillPaint.shader = LinearGradient(
                0f,
                rect.top,
                0f,
                rect.bottom,
                topColor,
                bottomColor,
                Shader.TileMode.CLAMP,
            )
        }
        strokePaint.color = strokeColor
        strokePaint.strokeWidth = strokeWidthPx
    }

    override fun draw(canvas: Canvas) {
        if (shape.isEmpty) return
        val save = canvas.save()
        if (!tailRight) canvas.scale(-1f, 1f, bounds.exactCenterX(), bounds.exactCenterY())
        canvas.drawPath(shape, fillPaint)
        if (strokeWidthPx > 0f && Color.alpha(strokeColor) > 0) {
            canvas.drawPath(shape, strokePaint)
        }
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

private fun parseColor(value: Any?): Int? {
    return when (value) {
        is Number -> value.toLong().toInt()
        is String -> {
            var text = value.trim()
            if (text.startsWith("#")) text = text.substring(1)
            if (text.length != 6 && text.length != 8) return null
            val parsed = text.toLongOrNull(16) ?: return null
            if (text.length == 6) (0xFF000000L or parsed).toInt() else parsed.toInt()
        }
        else -> null
    }
}

private fun applyOpacity(color: Int, percent: Int): Int {
    val alpha = (Color.alpha(color) * percent.coerceIn(0, 100) / 100f + 0.5f).toInt()
    return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
