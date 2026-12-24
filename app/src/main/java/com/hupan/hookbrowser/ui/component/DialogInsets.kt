/*
 * 贴底浮层（详情 / 单选 / 确认）要避开的底部高度。
 *
 * 为什么需要它：三个浮层都是「自绘 Box 叠层」，铺在主界面 Scaffold 的**内容区**里。
 * Scaffold 的内容区是整个屏幕（底栏是后来画上去的），所以浮层底部会被底部导航栏压住 ——
 * 表现为「卡片太靠下、正文看不全、按钮点不到」。原先只加了 `navigationBarsPadding()`
 * （只避开系统导航条），没算上底栏这一层。
 *
 * 这里取「宿主底栏高度」与「系统导航条」的**较大者**而不是相加：
 * miuix 的 NavigationBar 自身就带了导航条内边距，两者相加会多留一层空白。
 * 取大者则两边都安全 —— 不叠加，也不会被压住。
 */
package com.hupan.hookbrowser.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hupan.hookbrowser.ui.DsColor
import com.hupan.hookbrowser.ui.DsSpace
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 贴底浮层的底部让位（含一层页面边距，卡片不贴着底栏）。
 *
 * @param hostBottom 宿主容器给浮层留的底部高度（主界面 = Scaffold 的 `innerPadding.calculateBottomPadding()`，
 *                   即底部导航栏高度）；二级页没有底栏，用默认的 0
 */
// 刻意不加 @ReadOnlyComposable：WindowInsets.navigationBars 这个扩展属性只有
// `@Composable get`（foundation-layout 1.11.2 的声明就没有 ReadOnly），
// 标了会直接编译不过 ——「Composables marked with @ReadOnlyComposable can only call
// other @ReadOnlyComposable composables」。
@Composable
internal fun rememberDialogBottomReserve(hostBottom: Dp = 0.dp): Dp =
    maxOf(hostBottom, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()) +
        DsSpace.pagePadH

/**
 * 卡片能占的最大高度 = 屏幕高 - 底部让位 - 顶部留白。
 *
 * <p>窗口被压得很矮时（分屏、横屏小窗）结果可能是负数，`heightIn` 不接受负值，这里兜底为 0。
 *
 * @param screenHeight `BoxWithConstraints` 的 `maxHeight`
 * @param bottomReserve [rememberDialogBottomReserve] 的返回值
 */
internal fun dialogCardMaxHeight(screenHeight: Dp, bottomReserve: Dp): Dp =
    (screenHeight - bottomReserve - DsSpace.pagePadH).coerceAtLeast(0.dp)

/** 浮层卡片圆角：与 HyperOS 底部弹层的 32dp 一致（squircle 由 miuix Card 绘制）。 */
private val DialogCornerRadius = 32.dp

/** 浮层内容最大宽度：平板 / 折叠屏上不把一屏拉成整条，与原生 DialogDefaults.MaxWidth 对齐。 */
private val DialogMaxWidth = 420.dp

/**
 * 浮层统一外壳（自绘 Box 叠层，不新建窗口、不碰 navigationevent，见各浮层顶注）。
 *
 * <p>把「遮罩点击关闭 / 返回键 / 底栏让位 / 限高 / 卡片圆角与内边距 / 平板居中」
 * 收在这一处：各浮层只写自己的标题、正文与按钮，不再各自拼一套边距。
 * 卡片用 miuix `Card`（squircle 圆角 + `surfaceContainer` 底色），与页面卡片同一质感。
 */
@Composable
internal fun DialogShell(
    shown: Boolean,
    onDismiss: () -> Unit,
    bottomInset: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!shown) return
    BackHandler(enabled = true) { onDismiss() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DsColor.scrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        // 宽屏（≥840dp 且高度够）改为居中卡片；手机仍贴底并避开底栏
        val largeScreen = maxWidth >= 840.dp && maxHeight >= 480.dp
        val reserve = if (largeScreen) DsSpace.pagePadH else rememberDialogBottomReserve(bottomInset)
        val cardMaxHeight = dialogCardMaxHeight(maxHeight, reserve)

        Card(
            modifier = Modifier
                .align(if (largeScreen) Alignment.Center else Alignment.BottomCenter)
                .widthIn(max = DialogMaxWidth)
                .fillMaxWidth()
                .padding(
                    start = DsSpace.pagePadH,
                    end = DsSpace.pagePadH,
                    top = DsSpace.pagePadH,
                    bottom = reserve,
                )
                .heightIn(max = cardMaxHeight)
                // 吃掉卡片区域内的触摸，避免点到正文空白处被背后的遮罩当成「点外部关闭」
                .pointerInput(Unit) { detectTapGestures { } },
            cornerRadius = DialogCornerRadius,
            insideMargin = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
            content = content,
        )
    }
}

/** 浮层标题：居中 18sp Medium（HyperOS 弹层标题样式）。 */
@Composable
internal fun DialogHeader(title: String) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        fontSize = MiuixTheme.textStyles.title4.fontSize,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        color = MiuixTheme.colorScheme.onSurface,
    )
}

/** 浮层底部按钮行：右对齐、间距 8dp。 */
@Composable
internal fun DialogButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = DsSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(DsSpace.sm, Alignment.End),
        content = content,
    )
}
