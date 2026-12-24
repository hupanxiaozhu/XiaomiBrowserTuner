/*
 * 首次打开提示（2.0.0）—— 一次性说明「这个版本删掉了什么」。
 *
 * 为什么需要它：2.0.0 把模块自带的拦截规则引擎与用户脚本整块撤掉了。用户升级后会发现
 * 「规则」Tab 消失、以前导入的规则与脚本不再生效，而界面上没有任何解释 —— 那看起来
 * 就像功能坏了。这条提示只在首次打开该版本时出现一次，之后不再打扰。
 *
 * 为什么不用系统 Dialog：见 AGENTS 的 UI 铁律 —— miuix 的 WindowDialog 缺
 * NavigationEventDispatcherOwner 会崩，浮层一律自绘 Box 叠层（[DialogShell]）。
 */
package com.hupan.hookbrowser.ui.component

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hupan.hookbrowser.ui.DsSpace
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「首次打开」标记的读写（纯模块侧，不进 Config —— 它不需要跨进程给宿主读）。
 *
 * <p>单独一个 SP 组、单独一个 key：模块升级到这里只弹一次，之后再打开本应用不再出现。
 */
internal object FirstRunNotice {

    private const val PREFS = "notice"
    private const val KEY_SEEN_200 = "seen_200"

    /** 是否还没看过 2.0.0 的说明 */
    fun shouldShow(context: Context): Boolean = runCatching {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        !sp.getBoolean(KEY_SEEN_200, false)
    }.getOrDefault(false)

    fun markSeen(context: Context) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_SEEN_200, true).apply()
        }
    }
}

/** 一条小标题 + 正文（本浮层内部用，与详情页那套 DetailSection 分开） */
@Composable
private fun NoticeSection(title: String, body: String, mono: Boolean = false) {
    val scheme = MiuixTheme.colorScheme
    Text(
        text = title,
        modifier = Modifier.padding(top = DsSpace.lg),
        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
        fontWeight = FontWeight.Medium,
        color = scheme.primary,
    )
    Text(
        text = body,
        modifier = Modifier.padding(top = DsSpace.xs),
        fontSize = MiuixTheme.textStyles.body2.fontSize,
        lineHeight = 20.sp,
        fontFamily = if (mono) FontFamily.Monospace else null,
        color = scheme.onBackgroundVariant,
    )
}

/**
 * 2.0.0 的改动说明浮层。
 *
 * @param bottomInset 底栏高度（详见 [rememberDialogBottomReserve]）
 * @param onDismiss 用户点「知道了」/ 遮罩 / 返回键
 */
@Composable
internal fun FirstRunNoticeDialog(
    onDismiss: () -> Unit,
    bottomInset: Dp = 0.dp,
) {
    val scheme = MiuixTheme.colorScheme
    DialogShell(
        shown = true,
        onDismiss = onDismiss,
        bottomInset = bottomInset,
    ) {
        DialogHeader("2.0.0：拦截规则与用户脚本已撤掉")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "小米浏览器 20.32 起支持安装扩展，去广告和加功能交给扩展做更合适 —— " +
                    "模块里那套规则引擎与脚本通道因此整块删除：安装包小约 0.5 MB，" +
                    "浏览器进程里也不再常驻十几 MB 的规则索引。",
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                lineHeight = 20.sp,
                color = scheme.onBackgroundVariant,
            )
            NoticeSection(
                title = "你现在需要知道的",
                body = "以前导入的规则集与用户脚本不再生效，也不占空间了；" +
                    "要它们请到浏览器里装扩展（uBlock Origin 这类）。",
            )
            NoticeSection(
                title = "没变的部分",
                body = "开屏广告、首页推广位、搜索推荐广告、错误页热搜、下载推广、UA、搜索引擎、" +
                    "快捷方式数这些仍然照旧，开关一个没少。",
            )
            NoticeSection(
                title = "为什么这样更稳",
                body = "规则引擎要同时管解析、分片、跨进程镜像与内存占用，是最容易出问题的一块；" +
                    "删掉之后模块只剩「改宿主判定值」这类轻量 hook，行为更可预期。",
            )
        }
        DialogButtonRow {
            TextButton(text = "知道了", onClick = onDismiss)
        }
    }
}
