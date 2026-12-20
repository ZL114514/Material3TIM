package com.material3tim.ui.screen.chat

import androidx.compose.foundation.background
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.material3tim.R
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

    CompositionLocalProvider(
        // 双栏详情的返回 = 清空选中；ChatDetailScreen 内部据此跳过 pop 返回栈。
        LocalChatDetailPaneOnBack provides { ChatPaneState.clear() },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxHeight()) {
                // 列表栏宽度：约 1/3，上限 480dp（超宽屏不为列表浪费空间）。
                val listWidth = (maxWidth * 0.34f).coerceIn(280.dp, 480.dp)
                // 发布列表栏宽度：悬浮底栏在双栏时固定到列表栏内（组合后写入，避免组合期状态写）。
                SideEffect { ChatPaneState.updateListPaneWidth(listWidth) }
                Box(modifier = Modifier.width(listWidth)) {
                    listContent()
                }
            }
            ChatPaneDivider()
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

/** 双栏之间的 1dp 竖分隔线（颜色随 UI 模式取主题分隔色）。 */
@Composable
private fun ChatPaneDivider() {
    val color = when (LocalUiMode.current) {
        UiMode.Material -> MaterialTheme.colorScheme.outlineVariant
        UiMode.Miuix -> MiuixTheme.colorScheme.dividerLine
    }
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(color),
    )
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
