/*
 * 文本输入浮层（2.3.1：自定义 UA 用）。
 *
 * 与 [OptionDialog] / [ConfirmDialog] 同一套做法：**自绘 Box 叠层**，不用 miuix 的 WindowDialog /
 * SuperDialog —— 它们的内容区走 navigationevent 的预测性返回，要求宿主提供
 * NavigationEventDispatcherOwner，模块自己的 Activity 没有（一点就崩）。
 *
 * 输入框用 foundation 的 `BasicTextField` 而不是 miuix 的 TextField：本工程只需要一个多行文本框，
 * 自己按 DesignTokens 上色可以完全对齐现有卡片（圆角、字号、占位色都取同一份令牌）。
 */
package com.hupan.hookbrowser.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hupan.hookbrowser.ui.DsColor
import com.hupan.hookbrowser.ui.DsElevation
import com.hupan.hookbrowser.ui.DsRadius
import com.hupan.hookbrowser.ui.DsSpace
import com.hupan.hookbrowser.ui.DsType
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    if (!shown) return

    BackHandler(enabled = true) { onDismiss() }

    val scheme = MiuixTheme.colorScheme
    // key 里带 initial：换了一项要编辑的内容时重新取初值
    var text by remember(shown, initial) { mutableStateOf(initial) }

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

        val reserve = rememberDialogBottomReserve(bottomInset)
        val cardMaxHeight = dialogCardMaxHeight(maxHeight, reserve)

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = DsSpace.contentMaxWidth)
                .fillMaxWidth()
                .padding(
                    start = DsSpace.pagePadH,
                    end = DsSpace.pagePadH,
                    top = DsSpace.pagePadH,
                    bottom = reserve,
                )
                .heightIn(max = cardMaxHeight)
                .shadow(DsElevation.dialog, RoundedCornerShape(DsRadius.card))
                .background(scheme.surfaceContainer, RoundedCornerShape(DsRadius.card))
                .padding(vertical = DsSpace.md),
        ) {
            Text(
                text = title,
                fontSize = DsType.dialogTitle,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(
                    horizontal = DsSpace.dialogPadH,
                    vertical = DsSpace.sm,
                ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DsSpace.dialogPadH)
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .background(
                            scheme.onSurface.copy(alpha = 0.05f),
                            RoundedCornerShape(DsRadius.card),
                        )
                        .padding(DsSpace.md),
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = hint,
                            fontSize = DsType.body,
                            color = scheme.onBackgroundVariant,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = TextStyle(fontSize = DsType.body, color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DsSpace.dialogPadH, vertical = DsSpace.sm),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = onDismiss)
                TextButton(text = confirmText, onClick = { onConfirm(text.trim()) })
            }
        }
    }
}