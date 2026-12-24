/*
 * 「书签与密码同步」二级页（2.7.0 增加 Chrome 来源）。
 *
 * 入口：
 *   1. 小米浏览器设置 → 通用 → 「Edge / Chrome 书签与密码同步」（SyncEntry 注入，ACTION_OPEN_SYNC）；
 *   2. 模块「关于」页 → 书签与密码同步。
 *
 * 页面结构：顶部同步状态卡（Edge / Chrome 各自的 书签 / 密码 快照数量与时间，2 秒自动刷新）→
 * 四个来源开关 → 四个快捷操作（打开 Edge / 打开 Chrome / 立即同步 / 打开密码 App）→ 使用说明。
 */
package com.hupan.hookbrowser.ui.page

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hupan.hookbrowser.Config
import com.hupan.hookbrowser.sync.BookmarkJson
import com.hupan.hookbrowser.sync.BookmarkNode
import com.hupan.hookbrowser.sync.SyncContract
import com.hupan.hookbrowser.ui.Detail
import com.hupan.hookbrowser.ui.ContentCard
import com.hupan.hookbrowser.ui.DsSpace
import com.hupan.hookbrowser.ui.EntryDivider
import com.hupan.hookbrowser.ui.EntryGroup
import com.hupan.hookbrowser.ui.FUNCTION_TOGGLES
import com.hupan.hookbrowser.ui.NavEntryRow
import com.hupan.hookbrowser.ui.OptionItem
import com.hupan.hookbrowser.ui.OptionRow
import com.hupan.hookbrowser.ui.RISKY_CONFIRMS
import com.hupan.hookbrowser.ui.SYNC_BOOKMARK_BAR_OPTIONS
import com.hupan.hookbrowser.ui.SYNC_BOOKMARK_MODE_OPTIONS
import com.hupan.hookbrowser.ui.SectionHeader
import com.hupan.hookbrowser.ui.ShownDetail
import com.hupan.hookbrowser.ui.StatusPill
import com.hupan.hookbrowser.ui.ToggleCard
import com.hupan.hookbrowser.ui.component.ConfirmDialog
import com.hupan.hookbrowser.ui.component.DetailDialog
import com.hupan.hookbrowser.ui.component.OptionDialog
import com.hupan.hookbrowser.ui.navigation.LocalNavigator
import com.hupan.hookbrowser.ui.utils.pageContentPadding
import com.hupan.hookbrowser.ui.utils.pageScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SyncRowPadding = PaddingValues(
    horizontal = DsSpace.cardPadH,
    vertical = DsSpace.cardPadV,
)

private data class FileStatus(
    val ready: Boolean,
    val count: Int,
    val total: Int,
    val time: Long,
)

private data class Snapshot(
    val edgeBookmarks: FileStatus,
    val edgePasswords: FileStatus,
    val chromeBookmarks: FileStatus,
    val chromePasswords: FileStatus,
)

/** 单选浮层当前要展示的那一组（书签栏位置 / 导入方式共用一份状态） */
private class SyncOptionTarget(
    val title: String,
    val options: List<OptionItem>,
    val selected: String,
    val onPick: (String) -> Unit,
)

@Composable
internal fun SyncPage() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()

    val values = ToggleState.values
    val strings = ToggleState.strings
    val masterOn = values[Config.MASTER] ?: Config.defaultOf(Config.MASTER)

    var confirmKey by remember { mutableStateOf<String?>(null) }
    var detailShown by remember { mutableStateOf(false) }
    var detailTarget by remember { mutableStateOf<ShownDetail?>(null) }
    var optionTarget by remember { mutableStateOf<SyncOptionTarget?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    var snapshot by remember { mutableStateOf(loadSnapshot(context)) }

    // 页面可见时每 2 秒刷新一次快照信息（后台线程读文件，避免主线程卡顿）
    LaunchedEffect(refreshTick) {
        while (isActive) {
            snapshot = withContext(Dispatchers.IO) { loadSnapshot(context) }
            delay(2_000L)
        }
    }

    val update: (String, Boolean) -> Unit = remember(context) {
        { key, value ->
            if (value && RISKY_CONFIRMS.containsKey(key)) {
                confirmKey = key
            } else {
                ToggleState.set(context, key, value)
            }
        }
    }
    val showDetail: (String, String, Detail) -> Unit = remember {
        { key, title, detail ->
            detailTarget = ShownDetail(key, title, detail)
            detailShown = true
        }
    }

    fun labelOf(options: List<OptionItem>, key: String): String =
        options.firstOrNull { it.key == key }?.label ?: key

    val syncToggles = remember {
        listOf(
            Config.SYNC_EDGE_BOOKMARKS,
            Config.SYNC_EDGE_PASSWORDS,
            Config.SYNC_CHROME_BOOKMARKS,
            Config.SYNC_CHROME_PASSWORDS,
        ).mapNotNull { key -> FUNCTION_TOGGLES.firstOrNull { it.key == key } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "书签与密码同步",
                subtitle = "Edge / Chrome → 小米浏览器 / 密码 App",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = { navigator.pop() }) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "返回",
                            modifier = Modifier.size(26.dp),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .pageScroll(scrollBehavior),
            contentPadding = pageContentPadding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(DsSpace.cardGap),
        ) {
            item { SectionHeader("同步状态") }
            item {
                EntryGroup {
                    if (!masterOn) {
                        BasicComponent(
                            title = "总闸未开启",
                            titleColor = BasicComponentDefaults.titleColor(
                                color = MiuixTheme.colorScheme.primary,
                            ),
                            summary = "请先到「功能」页打开「启用模块」",
                            summaryColor = BasicComponentDefaults.summaryColor(
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            ),
                            insideMargin = SyncRowPadding,
                        )
                        EntryDivider()
                    }
                    BookmarkRow("Edge 书签", snapshot.edgeBookmarks, "打开一次 Edge")
                    EntryDivider()
                    PasswordRow("Edge 密码", snapshot.edgePasswords, "打开一次 Edge")
                    EntryDivider()
                    BookmarkRow("Chrome 书签", snapshot.chromeBookmarks, "打开一次 Chrome")
                    EntryDivider()
                    PasswordRow("Chrome 密码", snapshot.chromePasswords, "打开一次 Chrome")
                }
            }

            item { SectionHeader("同步开关") }
            item {
                EntryGroup {
                    syncToggles.forEachIndexed { index, toggle ->
                        if (index > 0) EntryDivider()
                        ToggleCard(
                            title = toggle.title,
                            summary = toggle.summary,
                            checked = values[toggle.key] ?: toggle.default,
                            enabled = masterOn,
                            onCheckedChange = { update(toggle.key, it) },
                            onShowDetail = {
                                showDetail(toggle.key, toggle.title, toggle.detail)
                            },
                            flat = true,
                        )
                    }
                }
            }

            item { SectionHeader("书签选项") }
            item {
                val barMode = strings[Config.SYNC_BOOKMARK_BAR_MODE]
                    ?: SyncContract.BOOKMARK_BAR_SUB
                val importMode = strings[Config.SYNC_BOOKMARK_MODE]
                    ?: SyncContract.BOOKMARK_MODE_OVERWRITE
                EntryGroup {
                    OptionRow(
                        title = "书签栏位置",
                        value = labelOf(SYNC_BOOKMARK_BAR_OPTIONS, barMode),
                        enabled = masterOn,
                        flat = true,
                        onClick = {
                            optionTarget = SyncOptionTarget(
                                "书签栏位置",
                                SYNC_BOOKMARK_BAR_OPTIONS,
                                barMode,
                            ) { key ->
                                ToggleState.setString(context, Config.SYNC_BOOKMARK_BAR_MODE, key)
                            }
                        },
                    )
                    EntryDivider()
                    OptionRow(
                        title = "导入方式",
                        value = labelOf(SYNC_BOOKMARK_MODE_OPTIONS, importMode),
                        enabled = masterOn,
                        flat = true,
                        onClick = {
                            optionTarget = SyncOptionTarget(
                                "导入方式",
                                SYNC_BOOKMARK_MODE_OPTIONS,
                                importMode,
                            ) { key ->
                                ToggleState.setString(context, Config.SYNC_BOOKMARK_MODE, key)
                            }
                        },
                    )
                }
            }

            item { SectionHeader("快捷操作") }
            item {
                EntryGroup {
                    NavEntryRow(
                        title = "打开 Edge 导出",
                        summary = "打开 Edge 停 2–3 秒会自动导出，再返回即可自动导入",
                        onClick = {
                            hint = if (launchApp(context, SyncContract.PKG_EDGE)) {
                                "已打开 Edge：停留 2–3 秒后返回，小米浏览器会自动导入"
                            } else {
                                "未找到 Edge（${SyncContract.PKG_EDGE}）"
                            }
                        },
                    )
                    EntryDivider()
                    NavEntryRow(
                        title = "打开 Chrome 导出",
                        summary = "打开 Chrome 停 2–3 秒会自动导出，再返回即可自动导入",
                        onClick = {
                            hint = if (launchApp(context, SyncContract.PKG_CHROME)) {
                                "已打开 Chrome：停留 2–3 秒后返回，小米浏览器会自动导入"
                            } else {
                                "未找到 Chrome（${SyncContract.PKG_CHROME}）"
                            }
                        },
                    )
                    EntryDivider()
                    NavEntryRow(
                        title = "立即同步",
                        summary = "通知 Edge / Chrome 重新导出，并让小米浏览器立即检查；密码迁移失败时也点这里重试",
                        onClick = {
                            for (pkg in listOf(SyncContract.PKG_EDGE, SyncContract.PKG_CHROME)) {
                                runCatching {
                                    context.sendBroadcast(
                                        Intent(SyncContract.ACTION_REQUEST_EXPORT).setPackage(pkg)
                                    )
                                }
                            }
                            runCatching {
                                context.sendBroadcast(
                                    Intent(SyncContract.ACTION_FORCE_SYNC)
                                        .setPackage(SyncContract.PKG_BROWSER)
                                )
                            }
                            hint = "已发送同步请求；对应浏览器没在运行的话，请先点上面的「打开…导出」"
                            Handler(Looper.getMainLooper()).postDelayed({ refreshTick++ }, 1_500L)
                        },
                    )
                    EntryDivider()
                    NavEntryRow(
                        title = "打开「密码」App 查看",
                        summary = "查看从 Edge / Chrome 迁移进来的密码",
                        onClick = {
                            hint = if (launchApp(context, SyncContract.PKG_PASSWORDS)) {
                                "已打开「密码」App"
                            } else {
                                "未找到「密码」App（${SyncContract.PKG_PASSWORDS}）"
                            }
                        },
                    )
                }
            }
            hint?.let { text ->
                item {
                    Text(
                        text = text,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        lineHeight = 19.sp,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }

            item { SectionHeader("怎么用") }
            item {
                InfoCard(title = "三步完成") {
                    Text(
                        text = "① 打开 Edge 或 Chrome 正常使用，模块会自动导出书签和已保存密码；\n" +
                            "② 切回/打开小米浏览器，约 1–2 秒后自动导入书签；\n" +
                            "③ 密码会经浏览器原生迁移通道写入「密码」App，条目多时首次可能需等待几十秒。\n\n" +
                            "提示：四个开关都要在总闸打开时才生效；两个密码开关默认关闭，开启前有风险确认。\n" +
                            "Chrome 密码来自 GMS「Google 密码管理」，需 Chrome 已登录 Google 账号并同步密码。\n" +
                            "若密码没进「密码」App：确认 LSPosed 作用域里勾了对应浏览器（Edge / Chrome）、" +
                            "小米浏览器与「密码」App，再点一次「立即同步」。",
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        lineHeight = 19.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }
        }

        val confirm = confirmKey?.let { RISKY_CONFIRMS[it] }
        ConfirmDialog(
            shown = confirm != null,
            title = confirm?.first.orEmpty(),
            message = confirm?.second.orEmpty(),
            onConfirm = {
                confirmKey?.let { key -> ToggleState.set(context, key, true) }
                confirmKey = null
            },
            onDismiss = { confirmKey = null },
        )

        DetailDialog(
            shown = detailShown,
            target = detailTarget,
            isOn = { key -> values[key] ?: false },
            onDismiss = { detailShown = false },
            onToggle = { key, value ->
                if (value && RISKY_CONFIRMS.containsKey(key)) detailShown = false
                update(key, value)
            },
        )

        val option = optionTarget
        OptionDialog(
            shown = option != null,
            title = option?.title.orEmpty(),
            options = option?.options.orEmpty(),
            selected = option?.selected.orEmpty(),
            onPick = { key ->
                option?.onPick?.invoke(key)
                optionTarget = null
            },
            onDismiss = { optionTarget = null },
        )
    }
}

@Composable
private fun BookmarkRow(title: String, status: FileStatus, hint: String) {
    SnapshotRow(
        title = title,
        detail = if (status.ready) {
            "${status.count} 个书签 · ${formatTime(status.time)}"
        } else {
            "尚未导出，$hint 即可生成"
        },
        ready = status.ready,
    )
}

@Composable
private fun PasswordRow(title: String, status: FileStatus, hint: String) {
    SnapshotRow(
        title = title,
        detail = if (status.ready) {
            "去重后 ${status.count} 条（原始 ${status.total} 条）· ${formatTime(status.time)}"
        } else {
            "尚未导出，$hint 即可生成"
        },
        ready = status.ready,
    )
}

@Composable
private fun SnapshotRow(title: String, detail: String, ready: Boolean) {
    BasicComponent(
        title = title,
        titleColor = BasicComponentDefaults.titleColor(color = MiuixTheme.colorScheme.onSurface),
        summary = detail,
        summaryColor = BasicComponentDefaults.summaryColor(
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        ),
        endActions = {
            StatusPill(on = ready, onText = "已生成", offText = "未生成")
        },
        insideMargin = SyncRowPadding,
    )
}

private fun formatTime(time: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(time))

private fun loadSnapshot(context: Context): Snapshot =
    Snapshot(
        edgeBookmarks = loadBookmarks(context, SyncContract.FILE_BOOKMARKS),
        edgePasswords = loadPasswords(context, SyncContract.FILE_PASSWORDS),
        chromeBookmarks = loadBookmarks(context, SyncContract.FILE_CHROME_BOOKMARKS),
        chromePasswords = loadPasswords(context, SyncContract.FILE_CHROME_PASSWORDS),
    )

private fun loadBookmarks(context: Context, name: String): FileStatus {
    val file = SyncContract.fileFor(context, name)
    if (!file.isFile || file.length() <= 0) return FileStatus(false, 0, 0, 0L)
    var count = 0
    runCatching {
        val roots = BookmarkJson.parse(file.readText(Charsets.UTF_8))
        if (roots != null) {
            fun countNode(node: BookmarkNode): Int =
                if (node.url != null) 1 else node.children.sumOf { countNode(it) }
            count = roots.sumOf { countNode(it.second) }
        }
    }
    return FileStatus(true, count, count, file.lastModified())
}

private fun loadPasswords(context: Context, name: String): FileStatus {
    val file = SyncContract.fileFor(context, name)
    if (!file.isFile || file.length() <= 0) return FileStatus(false, 0, 0, 0L)
    var total = 0
    var unique = 0
    runCatching {
        val items = JSONObject(file.readText(Charsets.UTF_8)).optJSONArray("items")
        if (items != null) {
            total = items.length()
            val set = HashSet<String>()
            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                set.add(
                    SyncContract.sha256(
                        o.optString("url").trim() + "\u0000" +
                            o.optString("username") + "\u0000" +
                            o.optString("password")
                    )
                )
            }
            unique = set.size
        }
    }
    return FileStatus(true, unique, total, file.lastModified())
}

private fun launchApp(context: Context, pkg: String): Boolean {
    // 「密码」App 没有可用的桌面 LAUNCHER 入口（PasswordShellLauncherActivity 是 disabled），
    // 浏览器也是用 OPEN_PROXY_CHECK 打开 PasswordProxyActivity，这里保持同样方式。
    if (pkg == SyncContract.PKG_PASSWORDS) {
        val intent = Intent("com.miui.passwords.action.OPEN_PROXY_CHECK")
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return runCatching {
            context.startActivity(intent)
            true
        }.recoverCatching {
            context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
    val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching { context.startActivity(intent); true }.getOrDefault(false)
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
    ContentCard {
        Text(
            text = title,
            fontSize = MiuixTheme.textStyles.headline1.fontSize,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(DsSpace.sm))
        content()
    }
}
