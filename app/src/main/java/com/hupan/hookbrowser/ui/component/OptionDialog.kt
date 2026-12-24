/*
 * 单选浮层（UA 伪装模式、默认搜索引擎这类「下拉项」用）。
 *
 * 与 [DetailDialog] 同一套做法：自绘 Box 叠层（[DialogShell]），不用 miuix 的
 * WindowDialog / OverlayDialog —— 它们走 navigationevent 的预测性返回，要求宿主提供
 * NavigationEventDispatcherOwner，模块自己的 Activity 没有（一点就崩）。
 *
 * 2.7.2 起选项行改用 miuix `BasicComponent` + `RadioButton`，与系统单选弹窗一致。
 */
package com.hupan.hookbrowser.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hupan.hookbrowser.ui.OptionItem
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.RadioButton
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * @param shown 是否显示
 * @param title 浮层标题
 * @param options 可选项（顺序 = 展示顺序）
 * @param selected 当前选中的 key
 * @param onPick 选中某项；实现方负责落盘
 * @param onDismiss 关闭
 * @param bottomInset 宿主底栏占的高度（详见 [rememberDialogBottomReserve]）
 */
@Composable
internal fun OptionDialog(
    shown: Boolean,
    title: String,
    options: List<OptionItem>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    val scheme = MiuixTheme.colorScheme
    DialogShell(
        shown = shown,
        onDismiss = onDismiss,
        bottomInset = bottomInset,
    ) {
        DialogHeader(title)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 选项多的时候内部滚动，最多半屏多一点；选项少时收着长
                .weight(1f, fill = false)
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            options.forEach { item ->
                val picked = item.key == selected
                BasicComponent(
                    title = item.label,
                    titleColor = BasicComponentDefaults.titleColor(
                        color = if (picked) scheme.primary else scheme.onSurface,
                    ),
                    endActions = {
                        RadioButton(selected = picked, onClick = null)
                    },
                    insideMargin = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    onClick = { onPick(item.key) },
                )
            }
        }
        DialogButtonRow {
            TextButton(text = "关闭", onClick = onDismiss)
        }
    }
}
