/*
 * 「检查更新」浮层：发现新版本时弹更新日志 + 下载入口；手动检查的
 * 「已是最新 / 检查失败」结果也用同一张卡片说明。
 *
 * 与详情 / 单选 / 确认浮层同一套自绘 Box 叠层（[DialogShell]，不用 miuix 窗口弹窗，
 * 原因见 DetailDialog 顶注）。
 *
 * 下载不做应用内下载：按钮只负责跳浏览器（APK 直链优先，退回 Releases 页），
 * 下载、校验、安装全交给系统，省掉存储权限与安装会话一整条链路。
 */
package com.hupan.hookbrowser.ui.component

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hupan.hookbrowser.XLog
import com.hupan.hookbrowser.ui.DsSpace
import com.hupan.hookbrowser.ui.UpdateDialogData
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun UpdateDialog(
    data: UpdateDialogData?,
    onDismiss: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    val d = data ?: return
    val context = LocalContext.current
    val scheme = MiuixTheme.colorScheme

    DialogShell(
        shown = true,
        onDismiss = onDismiss,
        bottomInset = bottomInset,
    ) {
        DialogHeader(d.title)

        if (d.release != null) {
            Text(
                text = "当前 v${d.currentVersion} → 新版本 v${d.release.version}",
                modifier = Modifier.fillMaxWidth().padding(bottom = DsSpace.md),
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                textAlign = TextAlign.Center,
                color = scheme.onBackgroundVariant,
            )
            // 更新日志：跟随卡片剩余空间压缩并内部滚动（fill = false 的老规矩）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                d.release.notes.forEach { line ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = DsSpace.xs),
                    ) {
                        Text(
                            text = "·",
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                            modifier = Modifier.padding(end = DsSpace.sm),
                        )
                        Text(
                            text = line,
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            lineHeight = 20.sp,
                            color = scheme.onBackgroundVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Text(
                text = "下载与历史版本见 GitHub Releases（github.com，国内网络可能较慢）。",
                modifier = Modifier.fillMaxWidth().padding(top = DsSpace.md),
                fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                color = scheme.onBackgroundVariant,
            )
        } else {
            Text(
                text = d.message.orEmpty(),
                modifier = Modifier.fillMaxWidth(),
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                color = scheme.onBackgroundVariant,
            )
        }

        DialogButtonRow {
            TextButton(text = "关闭", onClick = onDismiss)
            if (d.release != null) {
                TextButton(text = "前往下载", onClick = {
                    val url = d.release.apkUrl ?: d.release.releaseUrl
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        XLog.e("打开下载链接失败：$url", it)
                    }
                })
            }
        }
    }
}
