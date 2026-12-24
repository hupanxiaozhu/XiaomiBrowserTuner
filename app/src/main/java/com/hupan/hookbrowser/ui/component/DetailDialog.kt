/*
 * 功能详情浮层（「点行进详情」的那一层）。
 *
 * 为什么不用 miuix 的 WindowDialog / OverlayDialog：它们的返回手势走 navigationevent，
 * 要求宿主提供 NavigationEventDispatcherOwner —— 模块自己的 Activity 没有，一点卡片即崩。
 * 这里仍是自绘 Box 叠层（不新建窗口、不碰 navigationevent），
 * 但卡片外壳统一走 [DialogShell]：squircle 圆角、居中标题、原生按钮排布。
 *
 * 弹窗状态由 MainPage 持有（不在各 Tab 页面内部），切 Tab、进二级页再回来时状态一致。
 */
package com.hupan.hookbrowser.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hupan.hookbrowser.ui.DetailBody
import com.hupan.hookbrowser.ui.ShownDetail
import com.hupan.hookbrowser.ui.StatusPill
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 详情浮层：底部大卡片 + 半透明遮罩。
 *
 * @param shown 是否显示
 * @param target 当前展示的那一条（存 key 是为了回读实时状态：开关可能在别处被改过）
 * @param isOn 读某开关键当前值
 * @param onDismiss 关闭
 * @param onToggle 在浮层里直接切换本项（**不关窗**，可连着点几下看效果）
 * @param bottomInset 宿主底栏占的高度（主界面传入；详见 [rememberDialogBottomReserve]）
 */
@Composable
internal fun DetailDialog(
    shown: Boolean,
    target: ShownDetail?,
    isOn: (String) -> Boolean,
    onDismiss: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    bottomInset: Dp = 0.dp,
) {
    if (!shown || target == null) return

    DialogShell(
        shown = shown,
        onDismiss = onDismiss,
        bottomInset = bottomInset,
    ) {
        val on = isOn(target.key)
        DialogHeader(target.title)
        Box(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            StatusPill(on)
        }
        // fill = false：屏幕够高时卡片收着长（不撑满），不够高时正文才被压到限高并滚动
        DetailBody(target.detail, Modifier.weight(1f, fill = false))
        DialogButtonRow {
            TextButton(text = "关闭", onClick = onDismiss)
            TextButton(
                text = if (on) "关闭本项" else "开启本项",
                onClick = { onToggle(target.key, !on) },
            )
        }
    }
}
