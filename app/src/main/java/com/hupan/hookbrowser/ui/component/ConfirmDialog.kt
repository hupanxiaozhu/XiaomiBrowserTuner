/*
 * 风险开关的确认浮层（安全检测 / 解锁隐藏项这类「不接受一键打开」的开关）。
 *
 * 与 [DetailDialog] 同一套做法：自绘 Box 叠层（[DialogShell]），不用系统 Dialog，
 * 也不碰 navigationevent。语义是「用户明确知道自己要什么」，一次误触不该直接改写宿主行为。
 */
package com.hupan.hookbrowser.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * @param shown 是否显示
 * @param title 确认标题
 * @param message 正文（说明风险是什么）
 * @param onConfirm 用户点头
 * @param onDismiss 取消 / 点遮罩 / 返回键
 * @param bottomInset 宿主底栏占的高度（详见 [rememberDialogBottomReserve]）
 */
@Composable
internal fun ConfirmDialog(
    shown: Boolean,
    title: String,
    message: String,
    confirmText: String = "确认",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    DialogShell(
        shown = shown,
        onDismiss = onDismiss,
        bottomInset = bottomInset,
    ) {
        DialogHeader(title)
        Text(
            text = message,
            modifier = Modifier.fillMaxWidth(),
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        DialogButtonRow {
            TextButton(text = "取消", onClick = onDismiss)
            TextButton(text = confirmText, onClick = onConfirm)
        }
    }
}
