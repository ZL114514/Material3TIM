package com.material3tim.xposed

import android.app.Application
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log

/**
 * MessagingStyle 通知的快捷回复。
 *
 * 通知里的 RemoteInput 通过 PendingIntent 发一条包内广播（sender 是 TIM UID），
 * 这里在 TIM 主进程动态注册 receiver 接收，然后走 [TimBridge.sendTextMessage] 发送。
 * 注册放在 `Application.onCreate` 之后，保证进程被通知点击/回复拉起时也能收到广播。
 */
internal object ReplyReceiver {

    internal const val ACTION_REPLY = "com.material3tim.action.REPLY"
    internal const val INPUT_KEY = "m3tim_reply_input"
    internal const val EXTRA_CHAT_ID = "m3tim_reply_chat_id"

    // 模块 BubbleActivity → TIM 的发送通道（跨 UID，需要导出 + token 校验）
    internal const val ACTION_BUBBLE_SEND = "com.material3tim.action.BUBBLE_SEND"
    internal const val ACTION_BUBBLE_QUERY = "com.material3tim.action.BUBBLE_QUERY"
    internal const val ACTION_BUBBLE_DATA = "com.material3tim.action.BUBBLE_DATA"
    internal const val EXTRA_BUBBLE_TOKEN = "m3tim_bubble_token"
    internal const val EXTRA_BUBBLE_CHAT_ID = "m3tim_bubble_chat_id"
    internal const val EXTRA_BUBBLE_TEXT = "m3tim_bubble_text"
    internal const val EXTRA_BUBBLE_DATA = "m3tim_bubble_data"

    private const val TAG = "Material3Tim"

    @Volatile
    private var registered = false

    @Volatile
    private var bubbleRegistered = false

    fun install(module: MainModule, classLoader: ClassLoader) {
        val method = runCatching {
            Class.forName("android.app.Application", false, classLoader)
                .getDeclaredMethod("onCreate")
        }.getOrNull() ?: return
        runCatching {
            module.hook(method).intercept { chain ->
                val result = chain.proceed()
                val app = chain.thisObject as? Application
                if (app != null) register(app)
                result
            }
        }.onFailure { Log.w(TAG, "reply: hook Application.onCreate failed: ${it.message}") }
    }

    private fun register(app: Application) {
        if (registered) return
        if (processName(app) != MainModule.TARGET_PACKAGE) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                handle(context, intent)
            }
        }
        val filter = IntentFilter(ACTION_REPLY)
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(receiver, filter)
            }
            registered = true
            Log.i(TAG, "reply: receiver registered")
        }.onFailure { Log.w(TAG, "reply: register failed: ${it.message}") }
        registerBubble(app)
    }

    /** 模块 App 的气泡回复广播（跨 UID，必须 exported；token 在 TIM 侧校验）。 */
    private fun registerBubble(app: Application) {
        if (bubbleRegistered) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!TimBridge.validateBubbleToken(intent.getStringExtra(EXTRA_BUBBLE_TOKEN))) {
                    Log.w(TAG, "bubble: invalid token")
                    return
                }
                if (intent.action == ACTION_BUBBLE_QUERY) {
                    val queryChatId = intent.getStringExtra(EXTRA_BUBBLE_CHAT_ID).orEmpty()
                    if (queryChatId.isNotBlank()) {
                        Log.i(TAG, "bubble: query chat=$queryChatId")
                        Thread({
                            TimBridge.install()
                            val json = TimBridge.buildBubbleChatJson(queryChatId).orEmpty()
                            val modulePackage = MainModule.instance
                                ?.moduleApplicationInfo?.packageName ?: return@Thread
                            context.sendBroadcast(
                                Intent(ACTION_BUBBLE_DATA).apply {
                                    setPackage(modulePackage)
                                    putExtra(
                                        EXTRA_BUBBLE_TOKEN,
                                        intent.getStringExtra(EXTRA_BUBBLE_TOKEN),
                                    )
                                    putExtra(EXTRA_BUBBLE_CHAT_ID, queryChatId)
                                    putExtra(EXTRA_BUBBLE_DATA, json)
                                },
                            )
                        }, "m3tim-bubble-query").apply { isDaemon = true }.start()
                    }
                    return
                }
                val chatId = intent.getStringExtra(EXTRA_BUBBLE_CHAT_ID).orEmpty()
                val text = intent.getStringExtra(EXTRA_BUBBLE_TEXT).orEmpty()
                if (chatId.isBlank() || text.isBlank()) return
                Log.i(TAG, "bubble: send chat=$chatId len=${text.length}")
                Thread({
                    TimBridge.install()
                    val ready = TimBridge.prepareReplyChat(chatId)
                    val trimmed = text.trim()
                    val decoded = TimBridge.decodeQuickChoice(trimmed)
                    val clean = decoded?.first
                        ?: com.material3tim.data.model.QqFaceEmoji.stripChoiceMarks(trimmed)
                    // 只有「编码标记残留但解不开」时才按 Unicode 反查表情；
                    // 用户自己写的纯 emoji 快捷回复必须原样发文本，不能被猜成 QQ 表情。
                    val brokenMark = decoded == null && clean != trimmed
                    val singleFace = clean.length > 2 &&
                        clean.startsWith("[") &&
                        clean.endsWith("]") &&
                        !clean.substring(1, clean.length - 1).contains('[')
                    val uniqueFace = if (brokenMark) {
                        TimBridge.uniqueFaceNameForUnicode(clean)
                    } else {
                        null
                    }
                    val ok = ready && when {
                        decoded != null -> TimBridge.sendQuickFaceByServerId(chatId, decoded.second)
                        uniqueFace != null -> TimBridge.sendQuickFace(chatId, uniqueFace)
                        singleFace -> TimBridge.sendQuickFace(chatId, clean) ||
                            TimBridge.sendTextMessage(
                                chatId,
                                TimBridge.quickFaceFallbackText(clean),
                            )
                        else -> TimBridge.sendTextMessage(chatId, clean)
                    }
                    Log.i(TAG, "bubble: send result chat=$chatId ok=$ok")
                    if (ok) {
                        runCatching { TimBridge.onQuickReplySent(chatId, text) }
                    }
                }, "m3tim-bubble-reply").apply { isDaemon = true }.start()
            }
        }
        val filter = IntentFilter(ACTION_BUBBLE_SEND).apply { addAction(ACTION_BUBBLE_QUERY) }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(receiver, filter)
            }
            bubbleRegistered = true
            Log.i(TAG, "bubble: receiver registered")
        }.onFailure { Log.w(TAG, "bubble: register failed: ${it.message}") }
    }

    private fun processName(app: Application): String? = runCatching {
        // Application.getProcessName() 的 Kotlin 解析在不同 SDK 下不一致，统一走反射。
        Class.forName("android.app.ActivityThread")
            .getMethod("currentProcessName")
            .invoke(null) as? String
    }.getOrNull()

    private fun handle(context: Context, intent: Intent) {
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val text = results.getCharSequence(INPUT_KEY)?.toString()?.trim().orEmpty()
        val chatId = intent.getStringExtra(EXTRA_CHAT_ID).orEmpty()
        if (text.isBlank() || chatId.isBlank()) {
            Log.w(TAG, "reply: empty text/chatId")
            return
        }
        Log.i(TAG, "reply: received chat=$chatId len=${text.length}")
        Thread({
            // 后台进程可能没有 UI 初始化过，先补 install + 会话 Contact。
            TimBridge.install()
            val ready = TimBridge.prepareReplyChat(chatId)
            val trimmed = text.trim()
            val decoded = TimBridge.decodeQuickChoice(trimmed)
            val clean = decoded?.first
                ?: com.material3tim.data.model.QqFaceEmoji.stripChoiceMarks(trimmed)
            // 只有「编码标记残留但解不开」时才按 Unicode 反查表情；
            // 用户自己写的纯 emoji 快捷回复必须原样发文本，不能被猜成 QQ 表情。
            val brokenMark = decoded == null && clean != trimmed
            Log.i(
                TAG,
                "reply: choice id=${decoded?.second ?: 0} brokenMark=$brokenMark " +
                    "clean=${clean.take(20)}",
            )
            // 单个 [表情] 选择项：直接发 FaceElement，不要当普通文本发出去。
            val singleFace = clean.length > 2 &&
                clean.startsWith("[") &&
                clean.endsWith("]") &&
                !clean.substring(1, clean.length - 1).contains('[')
            val uniqueFace = if (brokenMark) {
                TimBridge.uniqueFaceNameForUnicode(clean)
            } else {
                null
            }
            val ok = ready && when {
                decoded != null -> TimBridge.sendQuickFaceByServerId(chatId, decoded.second)
                uniqueFace != null -> TimBridge.sendQuickFace(chatId, uniqueFace)
                singleFace -> TimBridge.sendQuickFace(chatId, clean) ||
                    TimBridge.sendTextMessage(
                        chatId,
                        TimBridge.quickFaceFallbackText(clean),
                    )
                else -> TimBridge.sendTextMessage(chatId, clean)
            }
            Log.i(TAG, "reply: send chat=$chatId ok=$ok")
            if (ok) {
                runCatching { TimBridge.onQuickReplySent(chatId, text) }
            }
        }, "m3tim-reply").apply { isDaemon = true }.start()
    }
}
