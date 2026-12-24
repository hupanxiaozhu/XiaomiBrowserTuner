/*
 * 文本输入浮层（2.3.1：自定义 UA 用）。
 *
 * 与 [OptionDialog] / [ConfirmDialog] 同一套做法：自绘 Box 叠层（[DialogShell]），
 * 不用 miuix 的 WindowDialog / OverlayDialog —— 它们走 navigationevent 的预测性返回，
 * 要求宿主提供 NavigationEventDispatcherOwner，模块自己的 Activity 没有（一点就崩）。
 *
 * 输入框用 foundation 的 `BasicTextField` 套在 miuix `Card` 里：圆角、底色、内边距
 * 与页面卡片同一套，不再是手写灰色矩形。
 */
package com.hupan.hookbrowser.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.hupan.hookbrowser.ui.DsRadius

/**
 * @param shown 是否显示
 * @param title 浮层标题
 * @param initial 打开时的初始文本（关掉再开不会留上次编辑到一半的内容）
 * @param hint 空文本时的占位提示
 * @param onConfirm 用户点保存 / 确定，回调里拿到的是已 trim 的文本
 * @param onDismiss 取消 / 点遮罩 / 返回键
 * @param bottomInset 宿主底栏占的高度（详见 [rememberDialogBottomReserve]）
 */
@Composable
internal fun TextInputDialog(
    shown: Boolean,
    title: String,
    initial: String,
    hint: String,
    confirmText: String = "保存",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    val scheme = MiuixTheme.colorScheme
    // key 里带 initial：换了一项要编辑的内容时重新取初值
    var text by remember(shown, initial) { mutableStateOf(initial) }

    DialogShell(
        shown = shown,
        onDismiss = onDismiss,
        bottomInset = bottomInset,
    ) {
        DialogHeader(title)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 300.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                cornerRadius = DsRadius.block,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHigh),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (text.isEmpty()) {
                        Text(
                            text = hint,
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            lineHeight = 19.sp,
                            color = scheme.onBackgroundVariant,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = TextStyle(
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            lineHeight = 20.sp,
                            color = scheme.onSurface,
                        ),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        DialogButtonRow {
            TextButton(text = "取消", onClick = onDismiss)
            TextButton(text = confirmText, onClick = { onConfirm(text.trim()) })
        }
    }
}
