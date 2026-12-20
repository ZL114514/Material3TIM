package com.material3tim.ui.screen.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.material3tim.R
import com.material3tim.data.repository.SettingsRepositoryImpl
import com.material3tim.ui.LocalUiMode
import com.material3tim.ui.UiMode
import com.material3tim.ui.component.SearchStatus
import com.material3tim.ui.navigation3.Navigator
import com.material3tim.ui.navigation3.Route
import com.material3tim.ui.util.shouldShowSplitPane
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 消息页入口：持有 [ChatViewModel]，按 [LocalUiMode] 分发到 Material / Miuix 两套列表形式。
 * 列表视觉参考 KernelSU Manager 的超级用户列表。
 *
 * 宽屏（[shouldShowSplitPane]）：列表-详情双栏，点会话不再压栈，直接渲染到右侧详情栏；
 * 窄屏保持原来的整页 [Route.ChatDetail] 压栈导航。
 */
@Composable
fun ChatPager(
    navigator: Navigator,
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean = true,
) {
    val viewModel = viewModel<ChatViewModel>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestUiState by rememberUpdatedState(uiState)
    val context = LocalContext.current
    // 会话卡片菜单动作失败（置顶/标未读/删除）统一 Toast 提示。
    val onChatActionFailure: () -> Unit = {
        Toast.makeText(context, R.string.chat_card_action_failed, Toast.LENGTH_SHORT).show()
    }

    // 切换到其他页时收起 Miuix 搜索浮层，避免滑回来还是展开状态。
    LaunchedEffect(isCurrentPage) {
        val status = latestUiState.searchStatus
        if (!isCurrentPage && !status.isCollapsed()) {
            viewModel.updateSearchStatus(
                status.copy(searchText = "", current = SearchStatus.Status.COLLAPSED)
            )
        }
    }

    // 双栏选中会话走全局 ChatPaneState（全局搜索/资料页/群助手等兄弟页面也能写入右侧栏）。
    val splitPane = shouldShowSplitPane()
    val paneSelection = ChatPaneState.selection
    val actions = ChatActions(
        onRefresh = viewModel::onRefresh,
        onSearchTextChange = viewModel::updateSearchText,
        onSearchStatusChange = viewModel::updateSearchStatus,
        onClearSearch = viewModel::clearSearch,
        onOpenChat = { chatId ->
            if (splitPane) ChatPaneState.open(chatId) else navigator.push(Route.ChatDetail(chatId))
        },
        onCreateGroup = { navigator.push(Route.CreateGroup) },
        onAddFriend = { navigator.push(Route.AddFriend) },
        onScan = { navigator.push(Route.ScanQr) },
        onSetPinned = { chat, pinned -> viewModel.setPinned(chat, pinned, onChatActionFailure) },
        onSetUnread = { chat, unread -> viewModel.setUnread(chat, unread, onChatActionFailure) },
        onDeleteChat = { chat -> viewModel.deleteChat(chat, onChatActionFailure) },
        // 列表滑动状态：滑动中暂停应用 LiveChats 推送，停止后一次性补刷（不冻结动图/图片加载）。
        onListScrollStateChange = viewModel::setListScrollInProgress,
    )

    val paneSelectedChatId = if (splitPane) paneSelection?.chatId else null
    val listContent: @Composable () -> Unit = {
        when (LocalUiMode.current) {
            UiMode.Miuix -> ChatPagerMiuix(
                uiState = uiState,
                actions = actions,
                bottomInnerPadding = bottomInnerPadding,
                paneSelectedChatId = paneSelectedChatId,
            )

            UiMode.Material -> ChatPagerMaterial(
                uiState = uiState,
                actions = actions,
                bottomInnerPadding = bottomInnerPadding,
                paneSelectedChatId = paneSelectedChatId,
            )
        }
    }

    if (!splitPane) {
        SideEffect { ChatPaneState.updateListPaneWidth(null) }
        listContent()
        return
    }

    // 恢复用户上次拖动的列表栏宽度（仅恢复一次；后续以把手拖动为准）。
    val settingsRepo = remember { SettingsRepositoryImpl() }
    LaunchedEffect(Unit) {
        val saved = settingsRepo.splitPaneListWidthDp
        if (saved > 0f && ChatPaneState.listWidthOverride == null) {
            ChatPaneState.listWidthOverride = saved.dp
        }
    }

    CompositionLocalProvider(
        // 双栏详情的返回 = 清空选中；ChatDetailScreen 内部据此跳过 pop 返回栈。
        LocalChatDetailPaneOnBack provides { ChatPaneState.clear() },
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // 列表栏宽度：默认约 1/3（上限 480dp），用户拖动把手后以拖动值优先；
            // 上限取 60% 宽，避免详情栏被挤没。先取值再进 Row 作用域，避免隐式接收者歧义。
            val paneMaxWidth = maxWidth
            val listWidth = ChatPaneState.listWidthOverride
                ?.coerceIn(280.dp, paneMaxWidth * 0.6f)
                ?: (paneMaxWidth * 0.34f).coerceIn(280.dp, 480.dp)
            // 发布列表栏宽度：悬浮底栏在双栏时固定到列表栏内（组合后写入，避免组合期状态写）。
            SideEffect { ChatPaneState.updateListPaneWidth(listWidth) }
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.width(listWidth).fillMaxHeight()) {
                    listContent()
                }
                ChatPaneDragDivider(
                    maxWidth = paneMaxWidth,
                    onDragFinished = { width ->
                        // 拖动结束才落盘，避免逐帧写 SharedPreferences。
                        settingsRepo.splitPaneListWidthDp = width.value
                    },
                )
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val selected = paneSelection
                    // 只在消息页可见时渲染详情：切到联系人/我的时销毁 pane（清 currentChatId/停语音），
                    // 通知抑制语义与整页聊天一致。
                    if (selected != null && isCurrentPage) {
                        key(selected) {
                            ChatDetailScreen(
                                chatId = selected.chatId,
                                jumpToSeq = selected.jumpToSeq,
                                jumpToMsgId = selected.jumpToMsgId,
                            )
                        }
                    } else {
                        ChatPaneEmptyState()
                    }
                }
            }
        }
    }
}

/**
 * 双栏之间的可拖拽分隔线：中央竖把手 + 20dp 拖动热区，左右拖动调整列表栏宽度。
 * 拖动中分割线加粗为主题色，松手后宽度持久化。
 */
@Composable
private fun ChatPaneDragDivider(
    maxWidth: Dp,
    onDragFinished: (Dp) -> Unit,
) {
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    val dividerColor = when (LocalUiMode.current) {
        UiMode.Material ->
            if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        UiMode.Miuix ->
            if (dragging) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine
    }
    val handleColor = when (LocalUiMode.current) {
        UiMode.Material -> MaterialTheme.colorScheme.onSurfaceVariant
        UiMode.Miuix -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val minPx = with(density) { 280.dp.toPx() }
    val maxPx = with(density) { (maxWidth * 0.6f).toPx() }
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .width(20.dp)
            .fillMaxHeight()
            .pointerInput(maxWidth) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDragEnd = {
                        dragging = false
                        ChatPaneState.listWidthOverride?.let(onDragFinished)
                    },
                    onDragCancel = { dragging = false },
                ) { change, dragAmount ->
                    change.consume()
                    val current = ChatPaneState.listWidthOverride
                        ?: ChatPaneState.listPaneWidth
                        ?: 340.dp
                    val newPx = (with(density) { current.toPx() } + dragAmount)
                        .coerceIn(minPx, maxPx)
                    ChatPaneState.listWidthOverride = with(density) { newPx.toDp() }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 全高分隔线：拖动中加粗并高亮。
        Box(
            modifier = Modifier
                .width(if (dragging) 3.dp else 1.dp)
                .fillMaxHeight()
                .background(dividerColor),
        )
        // 中央把手胶囊。
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(handleColor),
        )
    }
}

/** 双栏未选中会话时的右侧空态。 */
@Composable
private fun ChatPaneEmptyState() {
    val container = when (LocalUiMode.current) {
        UiMode.Material -> MaterialTheme.colorScheme.surfaceContainer
        UiMode.Miuix -> MiuixTheme.colorScheme.background
    }
    val contentColor = when (LocalUiMode.current) {
        UiMode.Material -> MaterialTheme.colorScheme.onSurfaceVariant
        UiMode.Miuix -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Chat,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.chat_pane_empty),
                color = contentColor,
            )
        }
    }
}
