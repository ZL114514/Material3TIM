package com.material3tim.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.material3tim.R
import com.material3tim.data.model.ChatMessage
import com.material3tim.data.model.ChatMessageType
import com.material3tim.ui.screen.chat.ChatMessageItemMaterial
import com.material3tim.ui.screen.chat.groupChatMessages
import com.material3tim.ui.theme.M3TimTheme
import org.json.JSONArray
import org.json.JSONObject

/**
 * 通知气泡：独立于 TIM 的模块 App Activity。
 *
 * 由 TIM 侧 `BubbleMetadata` 的 PendingIntent 拉起，带 chatId/token/最近消息；
 * 发送广播回 TIM（BubbleBridge 校验 token）完成真实发送。
 */
class BubbleActivity : ComponentActivity() {

    private var bubbleDataReceiver: BroadcastReceiver? = null

    override fun onDestroy() {
        runCatching { bubbleDataReceiver?.let { unregisterReceiver(it) } }
        bubbleDataReceiver = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val chatId = intent.getStringExtra(EXTRA_CHAT_ID).orEmpty()
        val token = intent.getStringExtra(EXTRA_TOKEN).orEmpty()
        val chatName = intent.getStringExtra(EXTRA_CHAT_NAME).orEmpty()
        val isGroup = intent.getBooleanExtra(EXTRA_IS_GROUP, false)
        if (chatId.isBlank() || token.isBlank()) {
            finish()
            return
        }
        val messages = parseMessages(intent.getStringExtra(EXTRA_MESSAGES))
        val quickTexts = parseArray(intent.getStringExtra(EXTRA_QUICK_TEXTS))
        val quickTextLabels = parseArray(intent.getStringExtra(EXTRA_QUICK_TEXT_LABELS))
        val quickFaces = parseArray(intent.getStringExtra(EXTRA_QUICK_FACES)).map { "[$it]" }
        val quickFaceLabels = parseArray(intent.getStringExtra(EXTRA_QUICK_FACE_LABELS))
        val quickFaceImages = parseFaceImages(intent.getStringExtra(EXTRA_QUICK_FACE_IMAGES))
        android.util.Log.i(
            "Material3Tim",
            "bubble: intent texts=${quickTexts.size} faces=${quickFaces.size} " +
                "labels=${quickFaceLabels.size} images=${quickFaceImages.count { it != null }}",
        )

        val bridged = androidx.compose.runtime.mutableStateListOf<ChatMessage>()
        var bridgedName by androidx.compose.runtime.mutableStateOf(chatName)
        var bridgedIsGroup by androidx.compose.runtime.mutableStateOf(isGroup)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, data: Intent) {
                if (data.getStringExtra(EXTRA_TOKEN) != token) return
                val json = data.getStringExtra(EXTRA_BUBBLE_DATA) ?: return
                val parsed = runCatching { JSONObject(json) }.getOrNull() ?: return
                val name = parsed.optString("name")
                if (name.isNotBlank()) bridgedName = name
                bridgedIsGroup = parsed.optBoolean("isGroup", isGroup)
                val list = parseBridgedMessages(parsed.optJSONArray("messages"), chatId)
                bridged.clear()
                bridged.addAll(list)
            }
        }
        bubbleDataReceiver = receiver
        val filter = IntentFilter(ACTION_BUBBLE_DATA)
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(receiver, filter)
            }
        }
        sendBroadcast(
            Intent(ACTION_BUBBLE_QUERY).apply {
                setPackage(TIM_PACKAGE)
                putExtra(EXTRA_TOKEN, token)
                putExtra(EXTRA_CHAT_ID, chatId)
            },
        )

        setContent {
            M3TimTheme(uiMode = UiMode.Material) {
                BubbleScreen(
                    chatId = chatId,
                    token = token,
                    chatName = bridgedName.ifBlank { if (isGroup) "群聊" else "聊天" },
                    isGroup = bridgedIsGroup,
                    initialMessages = messages,
                    bridgedMessages = bridged,
                    quickTexts = quickTexts,
                    quickTextLabels = quickTextLabels,
                    quickFaces = quickFaces,
                    quickFaceLabels = quickFaceLabels,
                    quickFaceImages = quickFaceImages,
                    onOpenTim = { openTim(chatId) },
                )
            }
        }
    }

    private fun openTim(chatId: String) {
        runCatching {
            startActivity(
                Intent().apply {
                    setClassName(TIM_PACKAGE, TIM_SPLASH)
                    putExtra("m3tim_chat_id", chatId)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
            )
        }
        finish()
    }

    private fun parseMessages(raw: String?): List<BubbleMessage> = runCatching {
        val arr = JSONArray(raw ?: "[]")
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    BubbleMessage(
                        sender = obj.optString("sender"),
                        text = obj.optString("text"),
                        me = obj.optBoolean("me", false),
                        at = obj.optLong("at", 0L),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun parseArray(raw: String?): List<String> = runCatching {
        val arr = JSONArray(raw ?: "[]")
        buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }.getOrDefault(emptyList())

    private fun parseBridgedMessages(raw: JSONArray?, chatId: String): List<ChatMessage> {
        raw ?: return emptyList()
        return buildList {
            for (i in 0 until raw.length()) {
                val obj = raw.optJSONObject(i) ?: continue
                val originalType = runCatching {
                    ChatMessageType.valueOf(obj.optString("type"))
                }.getOrDefault(ChatMessageType.TEXT)
                // 气泡里暂时只复用文本/系统气泡；图片/语音等没有 media path，降级成文本占位。
                val type = if (
                    originalType == ChatMessageType.TEXT ||
                    originalType == ChatMessageType.SYSTEM
                ) {
                    originalType
                } else {
                    ChatMessageType.TEXT
                }
                val content = obj.optString("content").ifBlank {
                    "[${originalType.name.lowercase()}]"
                }
                add(
                    ChatMessage(
                        id = obj.optString("id").ifBlank { "bubble_$i" },
                        chatId = chatId,
                        senderName = obj.optString("sender").ifBlank { "对方" },
                        senderSeed = obj.optInt("seed"),
                        isMe = obj.optBoolean("me", false),
                        type = type,
                        content = content,
                        timeLabel = obj.optString("time"),
                        timestampMs = obj.optLong("ts"),
                    ),
                )
            }
        }
    }

    private fun parseFaceImages(raw: String?): List<android.graphics.Bitmap?> = runCatching {
        val arr = JSONArray(raw ?: "[]")
        buildList {
            for (i in 0 until arr.length()) {
                val data = arr.optString(i)
                add(
                    if (data.isBlank()) {
                        null
                    } else {
                        runCatching {
                            val bytes = android.util.Base64.decode(data, android.util.Base64.NO_WRAP)
                            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                    },
                )
            }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val TIM_PACKAGE = "com.tencent.tim"
        const val TIM_SPLASH = "com.tencent.mobileqq.activity.SplashActivity"
        const val EXTRA_CHAT_ID = "m3tim_bubble_chat_id"
        const val EXTRA_CHAT_NAME = "m3tim_bubble_chat_name"
        const val EXTRA_IS_GROUP = "m3tim_bubble_is_group"
        const val EXTRA_TOKEN = "m3tim_bubble_token"
        const val EXTRA_MESSAGES = "m3tim_bubble_messages"
        const val EXTRA_QUICK_TEXTS = "m3tim_bubble_quick_texts"
        const val EXTRA_QUICK_TEXT_LABELS = "m3tim_bubble_quick_text_labels"
        const val EXTRA_QUICK_FACES = "m3tim_bubble_quick_faces"
        const val EXTRA_QUICK_FACE_IMAGES = "m3tim_bubble_quick_face_images"
        const val EXTRA_QUICK_FACE_LABELS = "m3tim_bubble_quick_face_labels"
        const val ACTION_BUBBLE_QUERY = "com.material3tim.action.BUBBLE_QUERY"
        const val ACTION_BUBBLE_DATA = "com.material3tim.action.BUBBLE_DATA"
        const val EXTRA_BUBBLE_DATA = "m3tim_bubble_data"
    }
}

private data class QuickChip(
    val text: String,
    val label: String,
    val image: android.graphics.Bitmap?,
)

private data class BubbleMessage(
    val sender: String,
    val text: String,
    val me: Boolean,
    val at: Long,
)

@Composable
private fun BubbleScreen(
    chatId: String,
    token: String,
    chatName: String,
    isGroup: Boolean,
    initialMessages: List<BubbleMessage>,
    bridgedMessages: List<ChatMessage>,
    quickTexts: List<String>,
    quickTextLabels: List<String>,
    quickFaces: List<String>,
    quickFaceLabels: List<String>,
    quickFaceImages: List<android.graphics.Bitmap?>,
    onOpenTim: () -> Unit,
) {
    val fallbackMessages = remember {
        mutableStateListOf<BubbleMessage>().apply { addAll(initialMessages) }
    }
    var input by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current

    fun send(text: String) {
        val body = text.trim()
        if (body.isEmpty()) return
        runCatching {
            context.sendBroadcast(
                Intent("com.material3tim.action.BUBBLE_SEND").apply {
                    setPackage("com.tencent.tim")
                    putExtra("m3tim_bubble_token", token)
                    putExtra("m3tim_bubble_chat_id", chatId)
                    putExtra("m3tim_bubble_text", body)
                },
            )
        }
        fallbackMessages.add(
            BubbleMessage(sender = "我", text = body, me = true, at = System.currentTimeMillis()),
        )
        if (bridgedMessages.isNotEmpty()) {
            (bridgedMessages as? androidx.compose.runtime.snapshots.SnapshotStateList)?.add(
                ChatMessage(
                    id = "local_${System.currentTimeMillis()}",
                    chatId = chatId,
                    senderName = "我",
                    senderSeed = 0,
                    isMe = true,
                    type = ChatMessageType.TEXT,
                    content = body,
                    timestampMs = System.currentTimeMillis(),
                ),
            )
        }
        input = ""
    }

    Surface(
        modifier = Modifier.fillMaxSize().padding(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(26.dp),
        tonalElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chatName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenTim) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(androidx.compose.ui.res.stringResource(R.string.bubble_open_tim))
                }
            }
            Spacer(Modifier.height(4.dp))
            if (bridgedMessages.isNotEmpty()) {
                val grouped = groupChatMessages(bridgedMessages)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(grouped) { item ->
                        ChatMessageItemMaterial(item = item, isGroupChat = isGroup)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(fallbackMessages) { message ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (message.me) {
                                Arrangement.End
                            } else {
                                Arrangement.Start
                            },
                        ) {
                            Surface(
                                color = if (message.me) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (message.me) 16.dp else 4.dp,
                                    bottomEnd = if (message.me) 4.dp else 16.dp,
                                ),
                                modifier = Modifier.widthIn(max = 280.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = 10.dp,
                                        vertical = 6.dp,
                                    ),
                                ) {
                                    if (!message.me) {
                                        Text(
                                            text = message.sender.ifBlank { "对方" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Text(
                                        text = message.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val quick = buildList {
                quickTexts.filter { it.isNotBlank() }.forEachIndexed { index, text ->
                    add(QuickChip(text, quickTextLabels.getOrNull(index) ?: text, null))
                }
                quickFaces.forEachIndexed { index, face ->
                    add(
                        QuickChip(
                            text = face,
                            label = quickFaceLabels.getOrNull(index) ?: face,
                            image = quickFaceImages.getOrNull(index),
                        ),
                    )
                }
            }.filter { it.text.isNotBlank() }.take(4)
            if (quick.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quick) { item ->
                        if (item.image != null) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable { send(item.text) },
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = item.image.asImageBitmap(),
                                    contentDescription = item.label,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        } else {
                            AssistChip(onClick = { send(item.text) }, label = { Text(item.label) })
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(androidx.compose.ui.res.stringResource(R.string.bubble_reply_hint))
                    },
                    maxLines = 4,
                )
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = { send(input) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = androidx.compose.ui.res.stringResource(R.string.bubble_send),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
