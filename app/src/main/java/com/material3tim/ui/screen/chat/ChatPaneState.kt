package com.material3tim.ui.screen.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import com.material3tim.ui.navigation3.Navigator
import com.material3tim.ui.navigation3.Route

/** 双栏选中会话（jump 参数用于聊天内/全局搜索跳转到历史消息）。 */
data class ChatPaneSelection(
    val chatId: String,
    val jumpToSeq: Long = 0L,
    val jumpToMsgId: Long = 0L,
)

/**
 * 窗口尺寸快照：由 MainScreen 根布局 onGloballyPositioned 写入（每次布局后都是实测值；
 * LocalWindowInfo.containerSize 在宿主里不随折叠/展开可靠更新，曾导致双栏判定滞后一步）。
 */
object AppWindowMetrics {
    var widthPx by mutableIntStateOf(0)
    var heightPx by mutableIntStateOf(0)
    var density by mutableFloatStateOf(1f)

    val widthDp: Float get() = widthPx / density
    val heightDp: Float get() = heightPx / density

    fun update(widthPx: Int, heightPx: Int, density: Float) {
        this.widthPx = widthPx
        this.heightPx = heightPx
        this.density = density
    }
}

/** 宽屏（双栏/rail）阈值：>=840dp，或 >=600dp 的横屏比例。 */
internal fun isSplitPaneWidth(widthDp: Float, heightDp: Float): Boolean =
    widthDp >= 840f || (widthDp >= 600f && heightDp / widthDp < 1.2f)

/** 当前窗口是否处于宽屏双栏形态（非组合上下文可调，如点击回调/通知深链）。 */
fun isSplitPaneActive(): Boolean =
    isSplitPaneWidth(AppWindowMetrics.widthDp, AppWindowMetrics.heightDp)

/**
 * 宽屏双栏共享状态：详情栏渲染在消息页（Route.Main）内部，而列表/全局搜索/资料页/
 * 群助手等入口分布在 NavDisplay 的兄弟页面上，CompositionLocal 无法跨树传递，走全局状态。
 */
object ChatPaneState {
    var selection by mutableStateOf<ChatPaneSelection?>(null)
        private set

    /** 双栏激活时由 ChatPager 发布的列表栏宽度；悬浮底栏据此固定在列表栏内。 */
    var listPaneWidth by mutableStateOf<Dp?>(null)
        private set

    /** 用户拖动把手设置的列表栏宽度（null = 默认 34%/480dp 上限）。 */
    var listWidthOverride by mutableStateOf<Dp?>(null)

    fun open(chatId: String, jumpToSeq: Long = 0L, jumpToMsgId: Long = 0L) {
        selection = ChatPaneSelection(chatId, jumpToSeq, jumpToMsgId)
    }

    fun clear() {
        selection = null
    }

    fun updateListPaneWidth(width: Dp?) {
        listPaneWidth = width
    }
}

/**
 * 打开会话的统一入口：宽屏双栏 → 回到消息页并写入右侧详情栏；
 * 窄屏 → 压栈整页聊天（原行为）。
 */
fun openChatDetail(
    navigator: Navigator,
    chatId: String,
    jumpToSeq: Long = 0L,
    jumpToMsgId: Long = 0L,
    /** 窄屏压栈时替换栈顶（创建群聊成功后「创建页 → 聊天页」，返回直接回列表）。 */
    replace: Boolean = false,
) {
    if (isSplitPaneActive()) {
        navigator.popUntil { it is Route.Main }
        ChatPaneState.open(chatId, jumpToSeq, jumpToMsgId)
    } else if (replace) {
        navigator.replace(Route.ChatDetail(chatId))
    } else {
        navigator.push(Route.ChatDetail(chatId, jumpToSeq, jumpToMsgId))
    }
}
