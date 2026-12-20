package com.material3tim.ui.screen.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.material3tim.R
import com.material3tim.data.repository.SettingsRepositoryImpl
import com.material3tim.ui.LocalUiMode
import com.material3tim.ui.UiMode
import com.material3tim.ui.screen.contacts.ContactDetailScreen
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 宽屏双栏容器：左 = 主页面（消息/联系人/我的三个 pager 页），
 * 右 = 资料栏（聊天/用户资料/群聊信息，pane 内小返回栈），中间为可拖拽把手。
 *
 * 宽度在 layout 阶段读取状态：拖动逐帧只触发重布局，不重组左侧页面（曾导致拖动卡顿）。
 */
@Composable
fun SplitChatPaneContainer(
    left: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val settingsRepo = remember { SettingsRepositoryImpl() }
    // 恢复用户上次拖动的列表栏宽度（仅恢复一次；后续以把手拖动为准）。
    LaunchedEffect(Unit) {
        val saved = settingsRepo.splitPaneListWidthDp
        if (saved > 0f && ChatPaneState.listWidthOverride == null) {
            ChatPaneState.listWidthOverride = saved.dp
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val paneMaxWidth = maxWidth
        // 列表栏宽度：默认约 1/3（上限 480dp），拖动值优先；上限 60%，避免详情栏被挤没。
        val defaultWidth = (paneMaxWidth * 0.34f).coerceIn(280.dp, 480.dp)
        val maxWidthDp = paneMaxWidth * 0.6f

        CompositionLocalProvider(
            // pane 内返回 = 弹出小返回栈；ChatDetail/ContactDetail/ChatInfo 据此跳过 pop 返回栈。
            LocalDetailPaneOnBack provides { ChatPaneState.back() },
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        // 宽度只在 layout 阶段读状态：拖动时不触发左侧页面重组。
                        .layout { measurable, constraints ->
                            val wDp = ChatPaneState.listWidthOverride
                                ?.coerceIn(280.dp, maxWidthDp)
                                ?: defaultWidth
                            val w = wDp.roundToPx()
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = w, maxWidth = w),
                            )
                            layout(w, placeable.height) { placeable.place(0, 0) }
                        }
                        // 发布实测宽度：悬浮底栏据此固定在列表栏内（布局回调，不重组）。
                        .onGloballyPositioned { coordinates ->
                            ChatPaneState.updateListPaneWidth(
                                with(density) { coordinates.size.width.toDp() },
                            )
                        },
                ) {
                    left()
                }
                PaneDividerHandle(
                    // 吸附位：首（最窄 280dp）/ 一半 / 尾（最宽 60%）。
                    snapPoints = listOf(280.dp, paneMaxWidth / 2, maxWidthDp),
                    onPersist = { width -> settingsRepo.splitPaneListWidthDp = width.value },
                )
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    DetailPaneContent()
                }
            }
        }
    }
}

/** pane 内容：按小返回栈顶分发（聊天/用户资料/群聊信息），空栈显示空态。 */
@Composable
private fun DetailPaneContent() {
    val top = ChatPaneState.backStack.lastOrNull()
    Box(modifier = Modifier.fillMaxSize()) {
        key(top) {
            when (top) {
                null -> ChatPaneEmptyState()
                is PaneEntry.Chat -> ChatDetailScreen(
                    chatId = top.chatId,
                    jumpToSeq = top.jumpToSeq,
                    jumpToMsgId = top.jumpToMsgId,
                )
                is PaneEntry.Contact -> ContactDetailScreen(
                    contactId = top.contactId,
                    chatId = top.chatId,
                    uid = top.uid,
                    uin = top.uin,
                )
                is PaneEntry.GroupInfo -> ChatInfoScreen(top.chatId)
            }
        }
    }
}

/**
 * 双栏把手：平时只显示中央小胶囊（全高分割线隐藏），按住拖动时才显示主题色高亮长线；
 * 松手时对三个吸附位（最窄 280dp / 屏宽一半 / 最宽 60%）做磁吸，并弹性动画到位。
 */
@Composable
private fun PaneDividerHandle(
    snapPoints: List<Dp>,
    onPersist: (Dp) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    val minPx = with(density) { 280.dp.toPx() }
    val maxPx = with(density) { snapPoints.last().toPx() }
    val snapRadiusPx = with(density) { 36.dp.toPx() }

    val dragState = rememberDraggableState { delta ->
        val newPx = (with(density) { currentHandleWidth().toPx() } + delta)
            .coerceIn(minPx, maxPx)
        ChatPaneState.listWidthOverride = with(density) { newPx.toDp() }
    }

    Box(
        modifier = Modifier
            .width(16.dp)
            .fillMaxHeight()
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                startDragImmediately = false,
                onDragStarted = {
                    dragging = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                },
                onDragStopped = {
                    dragging = false
                    val width = currentHandleWidth()
                    // 磁吸：距吸附位（首/一半/尾）36dp 内自动贴靠，弹性动画。
                    val widthPx = with(density) { width.toPx() }
                    val snap = snapPoints.minByOrNull { kotlin.math.abs(it.value - width.value) }
                    val snapPx = snap?.let { with(density) { it.toPx() } } ?: 0f
                    if (snap != null && kotlin.math.abs(snapPx - widthPx) < snapRadiusPx) {
                        val animatable = Animatable(widthPx)
                        scope.launch {
                            animatable.animateTo(
                                snapPx,
                                spring(dampingRatio = Spring.DampingRatioLowBouncy, visibilityThreshold = 1f),
                            ) {
                                ChatPaneState.listWidthOverride =
                                    with(density) { animatable.value.toDp() }
                            }
                        }
                        onPersist(snap)
                    } else {
                        onPersist(width)
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 按住/拖动时才显示的全高分割线（主题色高亮）。
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(handleHighlightColor(dragging)),
        )
        // 中央把手胶囊：唯一常驻可见元素。
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(handleIdleColor()),
        )
    }
}

/** 把手当前宽度：拖动值优先，否则取已发布的列表栏宽度。 */
private fun currentHandleWidth(): Dp =
    ChatPaneState.listWidthOverride ?: ChatPaneState.listPaneWidth ?: 340.dp

@Composable
private fun handleIdleColor() = when (LocalUiMode.current) {
    UiMode.Material -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    UiMode.Miuix -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f)
}

@Composable
private fun handleHighlightColor(dragging: Boolean) = when (LocalUiMode.current) {
    UiMode.Material ->
        if (dragging) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant
    UiMode.Miuix ->
        if (dragging) MiuixTheme.colorScheme.primary
        else MiuixTheme.colorScheme.dividerLine
}

/** 双栏未选中会话时的右侧空态。 */
@Composable
fun ChatPaneEmptyState() {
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

/** 双栏 pane 内页面的返回回调：由 [SplitChatPaneContainer] 提供，null = 整页（压栈）模式。 */
val LocalDetailPaneOnBack = androidx.compose.runtime.compositionLocalOf<(() -> Unit)?> { null }
