/*
 * 功能目录的**展示组件**（1.12.0 从 ui/FeatureCatalog.kt 拆出）。
 *
 * 与 FeatureCatalog.kt 同一包（`com.hupan.hookbrowser.ui`）—— 拆文件不拆包，
 * 所有调用点的 import 保持不变。
 *
 * 2.7.2 起全面改用 miuix 原生展示件：
 *   - 卡片 = `Card`（squircle 圆角 + 原生按压反馈），不再手写 `Box + RoundedCornerShape`
 *   - 行 = `BasicComponent`（标题 / 摘要 / 尾部动作的原生排版与 56dp 最小行高）
 *   - 分区标题 = `SmallTitle`，分割线 = `HorizontalDivider`
 * 这样圆角、字阶、按压反馈与系统设置页一致，不再有「手搓感」。
 *
 * 内容：ContentCard / EntryGroup / ToggleCard / OptionRow / 分区标题 / 入口行 /
 * 关于页 hero / 项目信息 / 更新日志卡 / 详情四段 / 目标版本状态卡 / 状态胶囊。
 *
 * ⚠ **进程边界**：同 FeatureCatalog.kt，hook 侧禁止引用本文件。
 */

package com.hupan.hookbrowser.ui

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hupan.hookbrowser.ui.theme.accentSoft
import com.hupan.hookbrowser.ui.theme.onAccent
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/** 胶囊形状一律 stadium（圆角 = 高度一半），高度取 [DsCapsule] */
internal val CAPSULE_TAG_SHAPE = RoundedCornerShape(percent = 50)

/** 行内标准内边距：卡片内容与原生列表行共用，保证文字左边缘对齐 */
private val RowInsideMargin = PaddingValues(
    horizontal = DsSpace.cardPadH,
    vertical = DsSpace.cardPadV,
)

// ---------------------------------------------------------------------------
// 卡片与目录行
// ---------------------------------------------------------------------------

/**
 * 内容卡：一块 miuix `Card`（squircle 圆角 + `surfaceContainer` 底色）。
 *
 * <p>用于说明、状态、信息表这类「整块内容」，内部不再各自画圆角背景。
 */
@Composable
internal fun ContentCard(
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.surfaceContainer,
    contentPadding: PaddingValues = RowInsideMargin,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = DsRadius.card,
        insideMargin = contentPadding,
        colors = CardDefaults.defaultColors(color = color),
        content = content,
    )
}

/**
 * 列表组卡：一张卡片装若干行，行与行之间用 [EntryDivider]。
 *
 * <p>`insideMargin = 0`，内边距交给每一行自己（[BasicComponent] 的 `insideMargin`），
 * 这样分割线可以按原生列表方式从文字左边缘起画。
 */
@Composable
internal fun EntryGroup(
    color: Color = MiuixTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = DsRadius.card,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = color),
        content = content,
    )
}

/** 行与行之间的细分割线：从文字起始处（卡片内边距）开始，不贯穿整行。 */
@Composable
internal fun EntryDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = DsSpace.cardPadH),
        color = MiuixTheme.colorScheme.dividerLine,
    )
}

/**
 * 开关行卡：**点卡片其它地方 = 看详情**，**点右侧开关 = 切换**。
 *
 * <p>用 miuix `BasicComponent` 承载行内容：标题 17sp Medium、摘要 14sp、最小行高 56dp，
 * 与系统设置页一致；`Switch` 位于尾部动作区，点击事件由它自己消费，不会冒泡到行详情。
 *
 * <p>[emphasized] 用于总开关：主色 12% 底，与普通功能卡拉开层级。
 * <p>[flat] 用于「卡片组」：本行不自己画背景，由外层 [EntryGroup] 统一画。
 */
@Composable
internal fun ToggleCard(
    title: String,
    summary: String?,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onShowDetail: () -> Unit,
    emphasized: Boolean = false,
    flat: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    val row: @Composable () -> Unit = {
        BasicComponent(
            title = title,
            titleColor = BasicComponentDefaults.titleColor(
                color = if (enabled) scheme.onSurface else scheme.onBackgroundVariant,
                disabledColor = scheme.onBackgroundVariant,
            ),
            summary = summary,
            summaryColor = BasicComponentDefaults.summaryColor(
                color = scheme.onBackgroundVariant,
                disabledColor = scheme.onBackgroundVariant.copy(alpha = 0.6f),
            ),
            endActions = {
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled,
                )
            },
            insideMargin = RowInsideMargin,
            onClick = onShowDetail,
            enabled = enabled,
        )
    }

    if (flat) {
        row()
    } else {
        EntryGroup(color = if (emphasized) accentSoft() else scheme.surfaceContainer) { row() }
    }
}

/**
 * 单选行：标题 + 右侧当前值 + 箭头，整行点击弹单选浮层。
 *
 * <p>值放在右侧而不是标题下方，与 HyperOS 设置项一致；长值（自定义 UA）单行截断，
 * 完整内容在编辑浮层里看。
 *
 * <p>[enabled] 为假时整行置灰且不可点 —— 母开关关着时改它没有意义。
 * <p>[flat] 同 [ToggleCard]：作为卡片组的行时不自己画背景。
 */
@Composable
internal fun OptionRow(
    title: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    flat: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    val row: @Composable () -> Unit = {
        BasicComponent(
            title = title,
            titleColor = BasicComponentDefaults.titleColor(
                color = if (enabled) scheme.onSurface else scheme.onBackgroundVariant,
                disabledColor = scheme.onBackgroundVariant.copy(alpha = 0.6f),
            ),
            endActions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = value,
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = scheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = null,
                        tint = if (enabled) scheme.onBackgroundVariant else scheme.outline,
                        modifier = Modifier.padding(start = DsSpace.xs).size(16.dp),
                    )
                }
            },
            insideMargin = RowInsideMargin,
            onClick = onClick,
            enabled = enabled,
        )
    }

    if (flat) {
        row()
    } else {
        EntryGroup { row() }
    }
}

/**
 * 分区标题：走 miuix `SmallTitle`（14sp Bold、`onBackgroundVariant`）。
 *
 * <p>左缩进 12dp（叠加页面 16dp = 28dp 绝对位置），与原生分组标题对齐。
 */
@Composable
internal fun SectionHeader(title: String) {
    SmallTitle(
        text = title,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 10.dp,
            bottom = 2.dp,
        ),
    )
}

/**
 * 二级页入口行：标题（+ 可选说明）+ 右侧箭头，整行可点。
 *
 * <p>不再手绘 Row：交给 `BasicComponent` 统一行高、字阶与点击反馈。
 */
@Composable
internal fun NavEntryRow(title: String, summary: String?, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    BasicComponent(
        title = title,
        titleColor = BasicComponentDefaults.titleColor(color = scheme.onSurface),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onBackgroundVariant),
        endActions = {
            Icon(
                imageVector = MiuixIcons.ChevronForward,
                contentDescription = null,
                tint = scheme.onBackgroundVariant,
                modifier = Modifier.size(16.dp),
            )
        },
        insideMargin = RowInsideMargin,
        onClick = onClick,
    )
}

// ---------------------------------------------------------------------------
// 关于页 / 信息卡
// ---------------------------------------------------------------------------

/**
 * 关于页主卡：主色 12% 底 + 模块标记 + 名称 + 实心版本胶囊 + 定位语 + 特性标签。
 *
 * <p>2.7.2：改用 squircle `Card`，标记块也换成主色小卡，与功能页总闸卡同一套视觉语言。
 */
@Composable
internal fun AboutHero(version: String) {
    val scheme = MiuixTheme.colorScheme
    val titleSize = MiuixTheme.textStyles.title2.fontSize
    ContentCard(
        color = accentSoft(),
        contentPadding = PaddingValues(
            horizontal = DsSpace.heroPadH,
            vertical = DsSpace.heroPadV,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Card(
                modifier = Modifier.size(DsSpace.heroIconSize),
                cornerRadius = DsRadius.block,
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(color = scheme.primary),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        imageVector = MiuixIcons.Tune,
                        // 装饰性：旁边的模块名已经表达了同样的信息
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(onAccent()),
                        modifier = Modifier.size(DsSpace.heroIconSize / 2),
                    )
                }
            }
            Column(modifier = Modifier.padding(start = DsSpace.md)) {
                Text(
                    text = "小米浏览器净化",
                    fontSize = titleSize,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = DsSpace.sm),
                ) {
                    // 实心胶囊：hero 底本身就是 primary 12%，再用同色淡底就看不见了
                    Box(
                        modifier = Modifier
                            .height(DsCapsule.tagHeight)
                            .background(color = scheme.primary, shape = CAPSULE_TAG_SHAPE)
                            .padding(horizontal = DsCapsule.tagPadH),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "v" + version,
                            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = onAccent(),
                        )
                    }
                    Text(
                        text = "适配小米浏览器 $HOST_VERSION_RANGE",
                        fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                        color = scheme.onBackgroundVariant,
                        modifier = Modifier.padding(start = DsSpace.sm),
                    )
                }
            }
        }
        Text(
            text = "只做浏览体验的 Xposed 模块 —— 去广告、界面精简；不联网、不申请权限，" +
                "全部逻辑在本地完成。",
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            lineHeight = 20.sp,
            color = scheme.onBackgroundVariant,
            modifier = Modifier.padding(top = DsSpace.md),
        )
        Row(
            modifier = Modifier.padding(top = DsSpace.md),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            HeroChip("一个功能一个开关")
            HeroChip("改完即时生效")
            HeroChip("纯本地")
        }
    }
}

/** hero 卡里的特性标签：卡片底色胶囊，压在 accentSoft 底上刚好分层。 */
@Composable
internal fun HeroChip(text: String) {
    val scheme = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .height(DsCapsule.tagHeight)
            .background(scheme.surfaceContainer, CAPSULE_TAG_SHAPE)
            .padding(horizontal = DsCapsule.tagPadH),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
            fontWeight = FontWeight.Medium,
            color = scheme.primary,
        )
    }
}

/** 项目信息：一张卡装下全部条目，行与行之间用原生细分割线。 */
@Composable
internal fun ProjectInfoCard(version: String) {
    val scheme = MiuixTheme.colorScheme
    ContentCard {
        PROJECT_INFO.forEachIndexed { index, item ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = DsSpace.md),
                    color = scheme.dividerLine,
                )
            }
            InfoRow(item, version)
        }
    }
}

/** 项目信息的一行：小标签 + 值（+ 可选说明）。 */
@Composable
internal fun InfoRow(item: InfoItem, version: String) {
    val scheme = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = item.label,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            color = scheme.onBackgroundVariant,
        )
        Text(
            text = item.value.replace("{moduleVersion}", version),
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            modifier = Modifier.padding(top = DsSpace.xs),
        )
        item.detail?.let {
            Text(
                text = it,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                lineHeight = 18.sp,
                color = scheme.onBackgroundVariant,
                modifier = Modifier.padding(top = DsSpace.xs),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 更新日志
// ---------------------------------------------------------------------------

/**
 * 更新日志的一条。
 *
 * <p>[current] 为真时（列表第一条 = 当前安装的版本）用主色淡底 + 实心主色胶囊，
 * 与历史条目拉开层级；标题行用 miuix `Card` 的 Sink 按压反馈（仅可折叠的历史条目）。
 *
 * <p>[collapsible] 为真时是「历史版本」：默认只显示版本号、状态胶囊与条目数，
 * 点标题行才展开正文；当前版本恒定展开且不可折叠。
 */
@Composable
internal fun ChangelogCard(
    entry: Changelog,
    current: Boolean,
    collapsible: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    val foldable = collapsible && !current
    var expanded by remember(entry, foldable) { mutableStateOf(!foldable) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = DsRadius.card,
        insideMargin = RowInsideMargin,
        colors = CardDefaults.defaultColors(
            color = if (current) accentSoft() else scheme.surfaceContainer,
        ),
        pressFeedbackType = if (foldable) PressFeedbackType.Sink else PressFeedbackType.None,
        onClick = if (foldable) {
            { expanded = !expanded }
        } else {
            null
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(DsSpace.sm)
                    .background(
                        color = if (current) scheme.primary else scheme.outline,
                        shape = CAPSULE_TAG_SHAPE,
                    ),
            )
            Text(
                text = entry.version,
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f).padding(start = DsSpace.sm),
            )
            // 收起状态下用条目数补上「里面有多少内容」的信息，避免看起来像空卡片
            if (foldable && !expanded) {
                Text(
                    text = "${entry.items.size} 项",
                    fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                    color = scheme.onBackgroundVariant,
                    modifier = Modifier.padding(end = DsSpace.sm),
                )
            }
            VersionTag(entry.tag, current)
            if (foldable) {
                Icon(
                    imageVector = if (expanded) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = scheme.onBackgroundVariant,
                    modifier = Modifier.padding(start = DsSpace.xs).size(16.dp),
                )
            }
        }
        if (expanded) {
            entry.items.forEach { line ->
                Row(modifier = Modifier.padding(top = DsSpace.sm)) {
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
    }
}

/**
 * 更新日志条目的状态胶囊。
 *
 * <p>[current] 为真时用实心主色 + 白字（与 hero 卡的版本胶囊同款），其余用主色淡底 + 主色字。
 */
@Composable
internal fun VersionTag(tag: String, current: Boolean) {
    val scheme = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .height(DsCapsule.tagHeight)
            .background(
                color = if (current) scheme.primary else accentSoft(),
                shape = CAPSULE_TAG_SHAPE,
            )
            .padding(horizontal = DsCapsule.tagPadH),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tag,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
            color = if (current) onAccent() else scheme.primary,
        )
    }
}

// ---------------------------------------------------------------------------
// 详情正文
// ---------------------------------------------------------------------------

/**
 * 详情四段。内容偏长，这里自己限高并允许纵向滚动。
 *
 * @param modifier 由浮层传入（通常是 `Modifier.weight(1f, fill = false)`）：
 *        让本段的限高跟着卡片剩余空间走，而不是固定 320dp。
 */
@Composable
internal fun DetailBody(detail: Detail, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 详情正文最高 320dp（约一屏），超出内部滚动；这不是间距令牌，是内容约束。
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        DetailSection("作用", detail.purpose)
        DetailSection("Hook 目标", detail.target, mono = true)
        DetailSection("生效方式", detail.effect)
        if (detail.caveat.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = DsSpace.lg)
                    // 块状内容用固定圆角（12dp），不是胶囊：块高由文字撑开，套 stadium 会变形
                    .background(scheme.surfaceContainerHigh, RoundedCornerShape(DsRadius.block))
                    .padding(DsSpace.md),
            ) {
                Text(
                    text = "注意事项",
                    fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = scheme.primary,
                )
                Text(
                    text = detail.caveat,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    lineHeight = 19.sp,
                    color = scheme.onSurfaceSecondary,
                    modifier = Modifier.padding(top = DsSpace.xs),
                )
            }
        }
    }
}

/** 详情里的一段：小号标签 + 正文（[mono] 用于类名 / 方法名） */
@Composable
internal fun DetailSection(label: String, body: String, mono: Boolean = false) {
    val scheme = MiuixTheme.colorScheme
    Text(
        text = label,
        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
        fontWeight = FontWeight.Medium,
        color = scheme.onBackgroundVariant,
        modifier = Modifier.padding(top = DsSpace.lg),
    )
    Text(
        text = body,
        fontSize = if (mono) {
            MiuixTheme.textStyles.footnote1.fontSize
        } else {
            MiuixTheme.textStyles.body2.fontSize
        },
        lineHeight = if (mono) 19.sp else 20.sp,
        fontFamily = if (mono) FontFamily.Monospace else null,
        color = if (mono) scheme.onBackgroundVariant else scheme.onBackground,
        modifier = Modifier.padding(top = DsSpace.xs),
    )
}

// ---------------------------------------------------------------------------
// 状态卡 / 胶囊
// ---------------------------------------------------------------------------

/**
 * 目标应用状态 —— 功能页的第一屏信息（跑起来对不对，先看这张卡）。
 *
 * <p>宿主发版频繁，而所有目标都依赖 R8 混淆名，一旦版本对不上就会「静默失效」。
 * 把版本一致性直接摆在页面顶部，用户进「功能」页第一眼就能判断是不是版本原因。
 */
@Composable
internal fun TargetStatusCard() {
    val context = LocalContext.current
    // 读不到 ≠ 没装：Android 11+ 的包可见性（或隐藏列表类模块）都会让查询抛 NameNotFoundException，
    // 所以这里按「未检测到」呈现，见 readHostVersion 的说明。
    val targetVersion = remember(context) { readHostVersion(context) }
    val matched = hostVersionSupported(targetVersion)
    val unknown = targetVersion == null
    val scheme = MiuixTheme.colorScheme

    ContentCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "小米浏览器 ${targetVersion ?: "未检测到"}",
                    fontSize = MiuixTheme.textStyles.headline1.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                )
                Text(
                    text = when {
                        matched -> "与模块适配版本一致"
                        unknown -> "可能未安装，也可能是系统限制了模块查看其它应用（不影响功能生效）"
                        else -> "模块适配 $HOST_VERSION_RANGE，该版本下部分功能可能不生效"
                    },
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    lineHeight = 19.sp,
                    color = scheme.onBackgroundVariant,
                    modifier = Modifier.padding(top = DsSpace.xs),
                )
            }
            StatusPill(
                on = matched,
                onText = "版本匹配",
                offText = if (unknown) "未检测到" else "版本不符",
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 胶囊：状态标签
// ---------------------------------------------------------------------------

/**
 * 状态胶囊：开 = accent 的 12% 底 + accent 字，关 = 中性底 + 次要字。
 *
 * <p>底色与文字色在 220ms 内一起插值 —— 与番茄 `StatusPill`、多看 `Ui.setStatusPill`
 * 的 `ValueAnimator` + `ArgbEvaluator` 同一时长。
 *
 * <p>用 `animateFloatAsState` + `lerp` 而不是 `animateColorAsState`：后者要额外引
 * compose-animation 依赖，而这里只是两个颜色之间的线性插值，没必要。
 */
@Composable
internal fun StatusPill(on: Boolean, onText: String = "已开启", offText: String = "已关闭") {
    val scheme = MiuixTheme.colorScheme
    val t by animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = tween(DsMotion.state, easing = LinearOutSlowInEasing),
        label = "statusPill",
    )
    val accent = scheme.primary
    val bg = lerp(scheme.surfaceContainerHighest, accentSoft(), t)
    val fg = lerp(scheme.onBackgroundVariant, accent, t)

    Box(
        modifier = Modifier
            .height(DsCapsule.tagHeight)
            .background(bg, CAPSULE_TAG_SHAPE)
            .padding(horizontal = DsCapsule.tagPadH),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (on) onText else offText,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
            color = fg,
        )
    }
}
