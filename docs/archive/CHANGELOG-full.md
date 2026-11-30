> 本文件是 2.3.1 之前的 CHANGELOG 全文存档（逐版本、逐 hook 的技术细节都在这里）。
> 精简版见仓库根目录 CHANGELOG.md。

# Changelog

## 2.3.1 (versionCode 61) —— UA 伪装支持自定义，并修「只换了一半」

### 修复

- **UA 伪装没完全生效**。之前只挂了 `getDefaultUserAgent`，而 20.32 里真正给 WebView 用的出口是
  `getUserAgentString(Context, int)` —— 于是出现「有的请求换了、有的还是原样」。
  现在补挂 `getUserAgentString` 与 `getCustomUserAgent`（宿主设置里存的那份自定义 UA，
  不盖掉它，它在部分链路上会反过来盖住我们的）。

### 新增

- **自定义 UA**（UA 伪装模式里多了第 4 项「自定义（自己输入）」）：点开是一个输入浮层，
  粘贴或手打整串 UA 即可，保存后立刻写入模块配置。留空 = 自动退回 Chrome 移动版，
  不会把空 UA 递给站点。
- 改完 UA 要**重开页面**才彻底生效 —— WebView 在创建时取一次 UA，已经开着的页面不会自己变。

## 2.3.0 (versionCode 60) —— 外部下载器（测试版）

新增一个默认关闭的开关：下载弹窗里点「下载」时，把这条任务交给第三方下载管理器，
宿主自己不再下载。

### 新增

- **外部下载器**（默认关）。支持 ADM（四种签名都认）与 1DM，也可以选「每次让我选（系统选择器）」。
  - 挂点是 `DownloadHandler#requestDownloadNoStream` —— 普通文件下载的唯一入队出口，
    所以弹窗、文件信息、改名、选目录这些宿主 UI 全部照旧，只是最后不落进浏览器自己的下载。
  - 显式组件名 + 逐个试包名：没装、被系统拦、签名不对都返回 false，**自动回落到宿主下载**，不会把下载弄丢。
  - 不依赖包可见性声明（不用给模块加 `<queries>`）。

### 测试版的范围 / 已知限制

- 只接管**普通文件下载**。APK 走 `downloadCustomApk` 那条独立链路、m3u8 流媒体走宿主迅雷引擎，两者都不受影响。
- 需要登录态的直链（靠浏览器 Cookie 才有权限）会被第三方下载器拒绝 —— 它拿不到浏览器的登录态。
- 转交之后浏览器下载列表里没有这条记录，进度要去第三方 App 里看。
## 2.2.1 (versionCode 59) —— 支持平板，修掉搜索下拉广告

这次主要做两件事：**让模块在平板版小米浏览器上也能用**，以及**把搜索下拉的推广卡片彻底修干净**。

### 新增

- **平板支持**。小米浏览器平板版（20.6.x）的搜索下拉、首页推广、UA 伪装现在都生效。
  平板的搜索建议和手机不是同一套实现（手机走网页，平板还多一套原生列表），模块之前只认手机那套，
  所以在平板上一直拦不住。

### 修复

- **搜索下拉的推广卡片**（手机 + 平板）
  - 手机：卡片偶尔又冒出来。原因是过滤脚本注入得太早，页面还没准备好，几次都落空。
    现在每次搜索都完整重新注入，不再指望第一次成功。
  - 平板：那批卡片是**原生列表**渲染的、不在网页里，脚本一条都打不到。
    现在直接从数据出口把广告项摘掉。
- **首页推广引导条**（平板）：平板把这个判定改成了另一种写法，原来的两条拦截对不上号。
- **UA 伪装**（平板）：方法名只差一个大小写字母，之前挂空了。

### 改进

- **偶发失效**：读开关配置时偶尔会读到「空表」，表现为多行主页偶尔跳回两行、
  主页回弹偶尔不生效。已修。
- **改开关不再卡顿**：写入挪到后台线程，点击立即响应。
- **启动更快**：13 组功能分两批安装，不在首屏路径上的等浏览器起来之后再挂。
- **安装包 11.3 MB → 2.15 MB**。

### 兼容

| 端 | 支持版本 | 核对基线 |
|---|---|---|
| 手机 | 20.27 – 20.32 | 20.32.1011110 |
| 平板 | 20.6 | 20.6.1020915 |

其余版本没有逐个核对，不做保证。平板宿主本身没有「工具栏引擎切换」和「下载引导卡」这两个功能，
对应的开关在平板上不会生效，不影响其它功能。

## 2.0.0 (versionCode 54) —— 撤掉规则引擎与用户脚本

小米浏览器 20.32 起支持安装扩展，去广告与加功能交给扩展（uBlock Origin 这类）更合适，
模块里自己那套规则引擎与脚本通道因此整块删除。

- **删除**：`adblock/`（规则解析 / 引擎 / 跨组存储 / 镜像 / 宿主引擎接管）、`scripts/`（用户脚本）、
  `webpage/PageInjection`（元素隐藏 CSS 与脚本共用的注入通道）、`ui/page/rules/`（规则与脚本两个管理页）、
  `assets/builtin-rules.txt`（884 KB 内置规则）。对应 5 个开关与「规则」Tab 一并撤掉。
- **保留**：开屏广告、首页推广位、搜索推荐广告、错误页热搜、下载推广、宿主广告开关、UA 伪装、
  搜索引擎接管、快捷方式行数、主页回弹、解锁隐藏项、调试模式、安全检测 —— 13 个开关一个没少。
- **体积**：unsigned APK 11.64 MB → 11.19 MB（约 −450 KB）。更明显的收益在运行时：
  浏览器进程不再常驻规则索引（满容量时约 12 MB）与解析结果。
- **界面**：三 Tab → 两 Tab（功能 / 关于）；首次打开弹一次说明浮层（独立 SP 记标记，不进 Config）。
- **走向**：模块只剩「改宿主判定值 / 隐藏宿主控件」这类轻量 hook，不再有跨进程大对象镜像。

## 1.16.0 (versionCode 53) —— 适配小米浏览器 20.32.1011110

- **适配新宿主**：在 20.32.1011110（versionCode 203210100）上逐个复核 29 个 hook 目标类，
  全部仍在。下载弹窗的 `CommonDownloadDialogImpl#requestGameRecommend` 被宿主删了，
  缺失时静默跳过（挂载层本来就返回 0，不会崩）。
- **版本判断放宽到版本线**：原来拿完整 `versionName` 做等值比较，宿主播版一换构建号状态卡就
  报「版本不符」。现在只看次版本号，20.27 – 20.32 全算匹配；解析不出数字才判不匹配。
- **界面收敛**：更新日志只显示最近三个版本，条目压成一句话；关于页的适配版本改显示区间。

## 1.15.13 (versionCode 52) —— 优化广告拦截

- **新增「内置推荐规则」开关**（默认关）：把 EasyList China + ADgk 合并去重后的 2.8 万条
  规则内置进 APK —— 打开即用，不用自己去找规则文件、不需要联网，并随模块版本自动更新。
- **新增「规则自动更新」开关**（默认开）：对你自己用 URL 导入的规则集生效，打开应用时自动
  重新下载（24 小时至多一次，失败静默）；规则管理页也可随时手动更新。
- 顺带：单个规则集的下载上限 512 KB → 8 MB（旧的静默截断会让 anti-AD 丢掉 77% 的规则）；
  引擎补跨规则集去重，重复规则不再白占桶容量。

## 1.15.12 (versionCode 51) —— 规则容量再放宽：三项上限对齐到 140,000

1.15.11 把拦截能力打通之后，剩下的瓶颈只有「装不下」。这一版把三道容量闸一起放宽到
「整份社区规则集放得进去」为准。

### 三项上限

| 参数 | 1.15.11 | 1.15.12 |
|---|---|---|
| `AdRuleEngine.MAX_DOMAINS` | 40,000 | **120,000** |
| `AdRuleEngine.MAX_REGEXES` | 6,000 | **12,000** |
| `AdRuleParser.MAX_RULES` | 54,000 | **140,000** |

定值依据是实测：把 anti-AD 全量（100,846 条）和 chinablock（EasyList China + ADgk
合并去重，27,052 条）并起来、按引擎的分桶规则去重后，三个桶的真实需求是：

| 桶 | 实际需要 | 旧上限 | 新上限 |
|---|---|---|---|
| 域名 | 101,498 | 40,000 —— 丢六万条 | 120,000 ✅ |
| 子串 | 1,124 | 8,000 ✅ | 8,000（未动） |
| 正则 | 6,752 | 6,000 —— 丢 752 条 | 12,000 ✅ |

URL 规则一共 118,095 条，旧的解析层上限 54,000 会把**后导入的那一整份规则集**截掉。

正则桶必须一起涨的原因：`||域名^` 走域名桶，但 `||ads.com/ads.js`、`/banner/*`
这类带路径或通配的必须编正则，中文规则集里这类有 6,752 条 —— 症状是「导入了、
界面条数也对，但一部分规则像从不存在」。

### 顺带澄清一个误判

「舍弃小米自带规则能提升导入上限」—— **不成立**。规则拼接顺序是
`userRules + hostRules`（`CustomAdBlockFeature.reload()`），而 `AdRuleEngine.compile()`
按传入顺序填桶、桶满丢后面的。于是：

- 用户规则**永远优先**占配额，宿主规则排在后面；
- 桶满时先被牺牲的是宿主规则，它从来没挤占过用户规则的空间；
- 真机日志可证：`合计生效 URL 31693 条（超限丢弃 1）` —— 桶远没满。

宿主那 1,533 条 `##` 规则反而是净收益：native 引擎跑在网络层、碰不到 DOM，
这部分只有模块能兑现。所以这一版**不动**宿主规则的读取逻辑。

### 代价

域名集合约 12 MB、正则桶约 8 MB，只在浏览器进程存活期间常驻。匹配机制没变：
域名走 HashSet 逐级后缀查、正则走最长字面段预筛，都不随规则数线性变慢。

`AdRuleSet.MAX_JSON_CHARS`（4 MB 编码上限）暂未调整 —— 最坏的实测组合
（anti-AD 全量 + chinablock，127,052 条）是 3.18 MB，仍有富余。

## 1.15.11 (versionCode 50) —— 广告拦截能力：补内置规则 + 解除三道容量墙

这一版不是修 bug，是把「拦截能力」这件事从头到尾过了一遍。真机实测下来，
原来只发挥了约三成的潜力 —— 瓶颈全在**规则容量**和**规则构成**，不在匹配引擎。

### 新增：内置通用类名隐藏规则（`BuiltinElementRules`）

元素隐藏（`##`）这条通道原来只有两个来源：用户导入的规则集 + 小米宿主下发的规则库。
真机 dump 宿主那 1,533 条 `##` 的**全部内容**后发现，它们清一色是长尾站点专用：

```text
a[href*=".cvezsacxz.com/"] , .ggw , #bottomAD , .google-ad2_fixed , .vodads , .lyad …
```

覆盖的是博彩 / 悬浮 / 小说站，而 `.ad-container` / `.adsbygoogle` / `[id^="div-gpt-ad"]`
这类**标准广告类名一条都没有**。后果是「宿主自带广告拦得住、正规站与所有广告拦截测试页全漏」，
用户必须自己找规则导入才有效果 —— 这是产品缺陷，不是用法问题。

现在内置 33 条通用规则（通用广告容器 17 条、Google 广告 SDK 10 条、第三方广告网络 iframe 6 条），
**默认生效，不需要导入任何东西**。真机在广告拦截测试页实测：4 个广告位全部 `0×0 none`，
被隐藏的 14 个元素类名全含 ad，正常内容零误杀。

### 修复：限定元素规则有 55% 被静默丢弃（`MAX_DOMAINS` 2000 → 8000）

`AdElementCss.MAX_DOMAINS = 2000` 是 1.9.1 定的。实测 EasyList China + ADgk 合并包
（28,196 条有效规则）的限定元素规则覆盖 **4,396 个域名** —— 超出的**整条丢弃**，
用户看到的是「规则导入成功、编译日志也有数字，但那半数站点的隐藏规则一条都没生效」。
桶只是 HashMap 的 key，几千个域名占不了多少内存，没必要卡在这。

### 优化：每页注入体积降到 1/12（按 host 预筛）

旧实现把所有域名桶都编进 JS，靠页面里的 `location.hostname` 循环匹配 ——
一份中文规则集注入**每页约 385 KB**。而 `onPageFinished(view, url)` 的第二个参数
本来就带着页面 URL（原来被丢掉了），域名匹配完全可以在宿主侧的 Java 里做。

现在按 host 做**逐级后缀查**（`a.b.ads.com` → `a.b.ads.com` / `b.ads.com` / `ads.com` / `com`，
与 `AdRuleEngine` 语义一致），只拼命中的那些，实测降到 **~30 KB**。
拿不到 URL 时只注入全局桶（内置的通用类名就在里面），不会因为少个参数就整页漏掉。

### 优化：规则库跨组存储，容量与单组事务解耦（`AdRulePack.groupName`）

1.15.10 的 gzip 解决了「一份规则库」，但想让 anti-AD 全量 + 中文规则集共存（> 1 MB）
还是会撞同一堵墙 —— 一个组就是一次 `commit()`，上限 1 MB。

现在 blob 按 300,000 字符切段、**每段进一个独立的 remote preferences 组**
（`adrules` / `adrules2` / `adrules3` …），容量变成「组数 × 1 MB」。
组名派生（`AdRulePack.groupName`）读端写端共用同一份实现，不存在「两边拼得不一样」的可能；
本次组数变少时会清掉尾组（本地 + 远端都清）。旧格式（单组）读写端三态兼容，升级不丢规则。

### 优化：解析层上限与引擎对齐（`AdRuleParser.MAX_RULES` 30000 → 54000）

解析层原来比引擎**还窄**：引擎三桶合计能装 54,000 条（域名 40,000 + 子串 8,000 + 正则 6,000），
而解析层 30,000 就截断 —— 等于自己给自己设卡。anti-AD 是 100,846 条，截到 3 万后
「导入成功 N 条」的提示其实是在骗人。现在解析层不再先于引擎触顶。

### 附带

- 「自定义拦截规则」的详情补上内置规则与容量说明
- 规则加载日志新增内置条数（`另加内置通用隐藏 33 条`）
- 静态走查：分片 key 核对扩到 4 个，并新增「首组名三处一致」核对（`AdRulePack.GROUP_BASE`
  与两个 `PREFS` 常量）

## 1.15.10 (versionCode 49) —— 修「导入两万条以上规则，同步必定失败」

### 修复

- **规则库撞 Binder 事务上限，`commit()` 静默失败**。1.15.9 的分片只挡住了框架对
  **单个 value** 的 400,000 字符上限，漏了更硬的一堵：**remote preferences 的 `commit()`
  把整个组序列化过 Binder，上限 1 MB，字符串按 UTF-16 计费**。

  一份两万多条的规则集（anti-AD 实测 571,510 字符 = **1.14 MB**）无论切几片，
  只要还在同一个组里就必然失败 —— 而且 LSPosed 内部把 `TransactionTooLargeException`
  吞掉、只让 `commit()` 返回 `false`，模块侧只能看到一行
  `[E] 同步组 adrules 失败（3 个 key）`，看不出是体积问题。

  症状与 1.15.8 那次几乎一样：规则页显示导入成功、条目数正确、开关正常，
  宿主却读到空表 —— 实测宿主侧日志是 `用户 1 组（启用 1 组）：URL 0 + 隐藏 4 条`，
  导入的两万多条一条都没进去。

  修复：写出前先 **gzip + Base64**（`AdRulePack`）。域名规则是 `||xxx.com^` 这种高度重复的
  文本，实测压到 **31.6%**：

  | 场景 | JSON | gzip | Base64 后 | UTF-16 事务 |
  |---|---|---|---|---|
  | anti-AD 实测 23,590 条 | 571,510 字符 | 180,741 B | 240,988 字符 | **471 KB** ✅ |
  | 三万字（解析层上限） | 725,304 字符 | 231,038 B | 308,052 字符 | **602 KB** ✅ |
  | 全量 10 万条 | 2,433,850 字符 | 786,223 B | 1,048,300 字符 | 2047 KB ❌（本来就被 `MAX_RULES` 截断） |

  也就是说**只要规则能被解析层接受，压缩后就一定塞得进去**。压缩结果再走 1.15.9 的分片，
  大多数情况只有 1 片。读取端按 `sets.v` 标记三态兼容（压缩 / 明文分片 / 旧的单 value），
  升级后不重新导入也不会丢规则。

  另外模块启动时会**自动把旧格式规则库重打包**（`AdRuleStore.repack`，只在 `KEY_VER` 缺失时触发，
  跑在后台线程）：升级后只要打开一次设置界面，本地数据就自动转成压缩格式并重新同步，
  不必手动重导一遍规则。

- 新增 `MAX_PACKED_CHARS`（400,000）预警：打包后超过这条线时打 e 级日志说明
  「本地已保存，但同步到宿主会失败」，不再让用户面对一个静默的空规则库。
- 「接管宿主拦截引擎」的详情补上后果说明：这个开关是**替换**而不是叠加 ——
  开启后宿主自带的 10,844 条规则（其中 1,533 条是元素隐藏规则）全部失效，
  只有你自己的规则更强时才值得开。

### 说明

- 两条 Binder 通道上限速查（都按 UTF-16 计，1 字符 = 2 字节）：
  单个 value ≤ 400,000 字符（`ModuleService.MAX_VALUE_CHARS`）、
  一次 `commit()` 的总量 ≲ 480,000 字符（1 MB）。

## 1.15.9 (versionCode 48) —— 修「导入大规则库后一条规则都不生效」

### 修复

- **规则库超过框架单 value 上限被静默丢弃**。模块把整个规则库存成一个 JSON（`adrules` 组的
  `sets`），而框架镜像（`ModuleService.push`）对**单个 value** 有 400,000 字符的硬上限 ——
  超出就跳过，且只在**模块进程** logcat 留一行
  `同步组 adrules 完成，但 1 个超大 value 被跳过（>400000 字符）`。

  触发条件就是**导入两三个规则集**：一份 easylist 有两万多条 URL 规则，编码后 800+ KB。
  症状极具误导性：

  | 看到的 | 实际 |
  |---|---|
  | 规则页显示导入成功、条目数正确 | 本地 `adrules.xml` 确实写成功（800+ KB） |
  | 开关状态一切正常 | 镜像时先 `clear()`，远端组已被清空 |
  | 宿主日志 `【规则】用户 0 组（启用 0 组）` | 超限的 `sets` 没写进去 → 宿主读到**空表** |
  | 网页广告照旧 | 规则一条都没编译，元素隐藏 CSS 里没有对应选择器 |

  修复：`AdRuleStore` 把 JSON **切片**存储（每片 300,000 字符，离上限留 25% 余量），
  `AdRuleChannel` 按片数逐片取回再拼接 —— 切片对 `AdRuleCodec` 完全透明，它拿到的还是同一个字符串。
  写入前先 `clear()`，避免切片数变少时（删掉一个大规则集）残留旧尾片拼出畸形 JSON。
  旧的单 value key（`sets`）保留**只读兼容**，老用户升级后不重新导入也不会丢规则。

- 规则库诊断文案（`AdRuleChannel.describeOnce`）补上分片信息（`N 片拼接后 M 字符`），
  并对「未分片且超限」的旧值给出明确提示 —— 以后再遇到这类问题，一行日志就能定位。
- `tools/verify_static.py` 扩展：规则库的**组名 + 三个分片 key** 都做跨文件一致性核对
  （分片 key 写错不报错，只会让宿主拼出半截 JSON → 解码失败 → 规则库静默变空）。

### 说明

- 顺带回答一个常见疑惑：**百度搜索页的推广位只能靠 `##` 元素隐藏规则**（`.ec_ad_results` /
  `.ec_wise_ad` / `.ec-huanxin` 这类百度自有容器），宿主下发的 1500+ 条隐藏规则覆盖的是
  博彩域名与悬浮广告，不含这些。所以「小米自带广告没了、百度页还有一堆」不是功能坏了，
  而是两边走的是完全不同的通道。这份规则需要在「规则」页导入 —— 而 1.15.9 之前，
  导入大规则集正好会踩上面这个坑。

## 1.15.8 (versionCode 47) —— 修「已装宿主显示为未安装」

### 修复

- **功能页顶部把已安装的小米浏览器显示成「未安装」**。问题不在检测逻辑，而在 `AndroidManifest.xml`
  少了一条 **包可见性**声明：本模块 `targetSdk 34`，从 Android 11 起系统会按「包可见性」过滤
  `PackageManager#getPackageInfo` —— manifest 里没在 `<queries>` 声明过的包一律看不见，抛
  `NameNotFoundException`，而读取处用 `runCatching` 吞掉异常后回落到「未安装」。

  这也是为什么**功能本身一直是好的**：LSPosed 的 hook 与 DEX 加载都不走 `PackageManager`，
  只有模块进程里查别的应用会中招。

  - `AndroidManifest.xml` 补 `<queries><package android:name="com.android.browser" /></queries>`；
  - 文案不再直接断言「未安装」：查不到时显示「小米浏览器 未检测到」+
    「可能未安装，也可能是系统限制了模块查看其它应用（不影响功能生效）」；
  - 诊断页的「已装宿主」同样按「未检测到（可能未安装或读取被限制）」输出；
  - 两处重复的宿主版本读取抽成 `readHostVersion()`，状态卡原来的 `remember {}` 改为按 `context` 记账。

### 说明

- 隐藏应用列表（HMA）这类模块会在**应用侧**再过滤一层 `PackageManager`，那种情况下声明
  `<queries>` 也挡不住 —— 所以文案不把话说死，遇到仍报「未检测到」的用户，先确认他是否装了
  这类模块并把本模块从它的作用域里移除。

### 致谢

- 问题由 **QQ 用户 ai** 与 **酷安用户 @XiaoluZhou** 反馈。

## 1.15.7 (versionCode 46) —— 新增「主页滚动回弹」开关

### 新增

- **「主页滚动回弹」**（默认关闭）：去掉简洁版主页滚到顶部 / 底部时的回弹（弹性过冲）动画，
  同时不再出现「滚到底部被强制显示搜索栏」。

  这两件事在宿主里是**同一套逻辑** —— 回弹把搜索栏带了出来。简洁版主页的滚动容器是自绘的
  `homepage/infoflow/view/InfoFlowScrollView`（`extends FrameLayout`，不是原生 `ScrollView`），
  回弹走 `View#overScrollBy` 那条路。开启后在容器**首次 `onLayout`** 时做两件事：

  - `overScrollMode = OVER_SCROLL_NEVER` —— 框架层不再产生边缘光晕与 Android 12+ 的过冲效果；
  - `mOverscrollDistance` / `mOverflingDistance` 置 0 —— 容器传给 `overScrollBy` 的允许越界
    距离，这是回弹幅度的直接来源。

  两道保险都做：前者管框架效果，后者管这个 View 自己的越界量。同一容器类在信息流页也复用，
  那里按 `mIsSimpleHome` 区分、保留原生手感（字段读不到时不做区分 —— 宁可生效也不静默失效）。

### 说明

- 默认关闭。拿掉的是宿主的边界手感反馈，属于「削弱宿主原有行为」的一类，按项目约定保守起步；
  设置页详情的「注意事项」里也写明了这一点。

## 1.15.6 (versionCode 45) —— 「主页快捷方式行数」新增 10 行档

### 新增

- **「主页快捷方式行数」增加「最多 10 行」选项**（原为 3 / 4 / 5 行）。机制完全不变：
  上限 = `行数 × 每行个数 − 1`，5 列时各行对应 **3 行 14 个 / 4 行 19 个 / 5 行 24 个 /
  10 行 49 个**站点格。站点不足上限时按实际数量铺，不会补空格子。

### 说明

- ⚠ 10 行时格子数最多 49 个（5 行的两倍多），内容高度远超一屏、**必定要滚动**。宿主是自绘
  网格、没有 view 复用，绘制成本随行数线性上升 —— 行数越高，1.15.5 优化掉的那部分 hook
  开销占比越小，绘制本身越容易成为瓶颈。这是功能的固有代价，设置页详情文案里也已标注。
- 本条由酷安用户 **@酩安小煸** 反馈提出。**行数上限是可选功能，没有这个需求就不用打开**
  （默认就是关闭的，不开时主页快捷方式保持宿主原样）。

## 1.15.5 (versionCode 44) —— 修「主页快捷方式多行时滑动掉帧」

### 修复

- **主页快捷方式设成 5 行后，上下滑动掉帧**。症状本身就把范围锁死在布局热路径上：关掉开关不卡；
  多行时主页内容变高、需要滚动才掉帧，而 3 行 / 4 行一屏放得下、不滚动，所以几乎察觉不到。
  滚动会反复触发宿主 `BrowserQuickLinksPage$QuickLinksPanel#onLayout`，而本功能的 after
  回调每次都要完整跑一遍 —— 三处开销正好叠在这条路径上：

  | # | 开销 | 为什么是问题 |
  |---|---|---|
  | 1 | 跨进程读 | 开关判断走 `Config.on()`，本地快照过期时（1s TTL）执行 `handle().all` —— 一次跨进程往返压在帧内 |
  | 2 | 反射无缓存 | 一次回调读 7 个字段；`Xp.field` 当时每次都重新 `getDeclaredField` + `setAccessible(true)`，字段落在父类时还要白构造一轮 `NoSuchFieldException` |
  | 3 | 参数快照 | hook 适配器对「纯 after」的回调也照做一遍数组拷贝 + 逐元素比较 |

- **三处都已处理**：

  - 新增 `Config.onCached(key)` 与 `Feature.onCached()`：**只读本地快照，绝不发起跨进程刷新**。
    布局热路径用它；快照的新鲜度交给低频调用点 —— `cap()`（即 `getShowSiteCount`，每次数据
    更新才走一次）照常走 `on()`，顺手把快照刷新上来。
  - `Xp` 增加字段查找缓存：按「运行时类 + 字段名」缓存 `Field`，「找不到」也用哨兵缓存，
    `setAccessible(true)` 随之只做一次。宿主换版后走新的 ClassLoader，缓存自然失效。
  - `SafeHook.intercept`：`before == null` 的纯 after hook 跳过 `args.copyOf()` 与 `contentEquals`。

- **另加一条零开销快速路径**：`realignMoreCell` 动手前先看 `panel.childCount`，站点格没超过
  原生 9 个（`NATIVE_CHILD_COUNT = 10`，即 9 个站点格 + 1 个「更多」格）时，宿主写死的位置 9
  本来就是对的，直接放行。开关关着、或站点本来就不多的用户，这个回调里一个反射都不做。

- 顺带修正 1.15.2 KDoc 里一处不准确的说法：「原生场景算出来和宿主一致、天然幂等」只在
  `childCount` 恰好为 10 时成立。

### 说明

- 本次优化针对的是**模块自身的开销**。多行本身的绘制成本（格子从原生 9 个涨到最多 24 个，
  宿主是自绘网格且无 view 复用）属于这个功能的固有代价，未做改动。
- 本条由酷安用户 **@酩安小煸** 反馈提出（他反馈了「快捷方式解限后滑动明显掉帧」）。

## 1.15.4 (versionCode 43) —— 补齐 APK 下载的商店版推广

### 修复

- **下载 APK 时仍会看到「应用商店审核版本」与推广**。1.15.3 只处理了普通文件那条路（小游戏推荐卡），
  漏了 APK 场景。宿主 20.27 的实际结构：

  APK 与普通文件下载共用**同一个** `download.CommonDownloadDialogImpl` 弹窗
  （`DownloadDialogFragment` 只在「带风险信息」时换成 `WarnDownloadDialogImpl`）。
  它内部按 `BaseDownloadDialogImpl#mDownloadFromMarket` 二选一加载布局：

  | `mDownloadFromMarket` | 布局 | 特征 |
  |---|---|---|
  | `true` | `download_dialog.xml` | 「应用商店安装包」标题 + 「官方检测 / 安全」标签 + 「原安装包」 |
  | `false` | `download_dialog_normal.xml` | 同一套商店区（初始 `INVISIBLE`，有商店版时才显示）+ 小游戏推荐卡 |

  两份布局都带商店区，只有显隐条件不同 —— 这就是「小米应用商店审核版本」的来源。

- **第二条链路：下载引导卡**（`com.android.browser.guidecard`）。`BrowserTab#setTab` 时创建
  `GuideCardManager`，页面加载完成后预取该页的「官方版应用」信息（请求里带 `oaid` /
  `miuiVersion` 等设备字段），预取回来直接弹一张贴屏幕底部的卡：标题「识别到你可能在找的资源：」，
  底部文案「“安全守护”已提供应用商店上架版本」。

### 变更

- `CommonDownloadDialogImpl#onCreateDialog` 的 after 兜底从「只关推荐卡」扩到
  `mGameRecommendCard` + `tvStoreTitle` + `rlStore`（商店区标题与容器）。
  **只改可见性，不动任何按钮** —— 「原安装包 / 下载」入口照旧可用。
- 新增 `guidecard.GuideCardManager#{startGuideInfoRequest, tryShowCard}` 与
  `guidecard.GuideDownloadCardView#show` 三处 hook：
  前者是所有预取请求的唯一出口（`fetchGuideInfoOnPageFinished` 与 `prefetchGuideInfo` 都调它），
  第二条是卡的唯一显示入口，第三条作兜底（前两条是 private 方法，`show()` 是 public void 无参）。
  三条里任一条挂不上都不会漏 —— 效果是「不预取、不上报、不弹卡」。
- 更正 1.15.3 注释里的一处误判：`mDownloadFromMarket` 在宿主 20.27 里**存在**，
  而且正是下载弹窗选布局的依据（不是失效残留）。本模块不去改它，只收敛可见性。

### 致谢

- 感谢酷安用户 **@闲云野鹤悠游林** 反馈本问题（下载时的闪退与推广弹窗），
  才有了 1.15.3 / 1.15.4 这两版的修复。

## 1.15.3 (versionCode 42) —— 修「普通文件下载必闪退」；「下载弹窗」改为「下载推广」

### 修复

- **用浏览器打开下载链接（如各种 .zip）会直接闪退**，取消模块即正常。这不是某个链接的问题，
  而是**普通文件下载必崩**。

  「下载弹窗」开关（`ui_download`，默认开）里挂着一条
  `download.CommonDownloadDialogImpl#onCreateDialog` 的 before hook，把返回值置成 `null`
  （意图是「不建下载弹窗」）。而宿主对返回值**不判空**：

  ```java
  // com.android.browser.DownloadDialogFragment#onCreateDialog（20.27 反汇编）
  Dialog v2 = downloadDialogInter.onCreateDialog(getArguments());   // ← 我们置 null
  v2.setCanceledOnTouchOutside(true);                               // ← 无 if-eqz，直接 NPE
  return v2;
  ```

  再往上一层 androidx `DialogFragment` 也是 `mDialog = onCreateDialog(...)` 之后立刻
  `setupDialog(mDialog, style)`，同样不判空。而这个异常抛在 hook 回调**之外**，
  模块自己的 try 接不住 —— 宿主当场闪退。

- **为什么只有部分链接崩。** 下载确认弹窗按条件三选一：

  | 条件 | 实际 impl | 本模块 | 结果 |
  |---|---|---|---|
  | `mAppData.riskInfo != null` | `WarnDownloadDialogImpl` | 不碰 | 正常 |
  | APK 下载 | `ApkDownloadDialogImpl` | 不碰 | 正常 |
  | 其余（**普通文件**，如 `.zip`） | `CommonDownloadDialogImpl` | **有 hook** | **闪退** |

  平时下载的多是 APK，所以直到下载一个普通文件才撞上。

- **顺带修掉一个更根上的问题**：弹窗是下载的**确认入口**（真正发起下载的 `onDownloadBtnClick()`
  由弹窗按钮触发），把它整条拦掉等于下载永远开始不了 —— 原功能说明里那句「下载功能本身不受影响」
  在这个实现下并不成立。

### 变更

- 功能更名 **「下载弹窗」→「下载推广」**（配置键 `ui_download` 不变，已有设置不受影响）：
  弹窗保留，只拦里面的推广内容。
  - `CommonDownloadDialogImpl#requestGameRecommend()`（方法返回 `void`）：before 阶段给结果即
    跳过原实现 → 不再请求「小游戏推荐」数据，列表永远为空，推荐卡保持布局里的初始 `INVISIBLE`。
  - `CommonDownloadDialogImpl#onCreateDialog` 改为挂 **after**：兜底把 `mGameRecommendCard`
    置 `GONE`（只改可见性，不动宿主流程与返回值）；字段读不到就放弃，静默退化不影响下载。
- APK 下载的「不跳应用市场」（`DownloadHandler$1#call()` 返回 null）**保持不变** ——
  宿主侧对 null 有判空分支（`lambda$getAppUrlInSuperMarket$10` 里 `if-eqz` + try/catch），
  与上面那条 null 的性质完全不同。

## 1.15.2 (versionCode 41) —— 主页快捷方式行数（含界面修复；1.15.0 / 1.15.1 未发布，内容并入本版）

### 新增

- **「主页快捷方式行数」**：给简洁版主页的快捷方式网格设一个行数上限，可选最多 3 / 4 / 5 行，
  默认关闭。官方没有这项设置 —— 简洁版主页写死了「站点格数不超过 9」，也就是 5 列下最多 2 行，
  再多只剩一个「更多」入口。

### 实现（对着宿主 20.27 反汇编核对过）

- **hook 目标是 `homepage.SimpleVersionHomePage#getShowSiteCount(int)`**，它返回主页网格实际铺几个
  站点格。`getShowSiteCount` 在宿主里有**两个**实现：
  - `BrowserQuickLinksPage`（父类）：`return v1`，**恒等**，入参原样返回；
  - `homepage.SimpleVersionHomePage`（子类，`extends BrowserQuickLinksPage`）：`min(总数, 9)`，
    那个 9 是父类静态常量 `SIMPLE_HOME_MAX_SITE_COUNT`，被**内联**进子类字节码。

  调用点写的是 `invoke-virtual {this$0, total}, BrowserQuickLinksPage.getShowSiteCount:(I)I`，
  运行时**虚拟派发只会落到子类重写**；而全 APK 里没有任何地方直接 `new` 父类
  （也没有第二个子类），所以 hook 父类等于什么都没挂。父类那一处仍作兜底保留。
- **上限 = 行数 × 每行个数 − 1**，不是 −0：网格总格数 = 站点格数 + 1 个「更多」/「+」格，
  宿主自己的默认值就是 `9 = 2 行 × 5 − 1`（末行第一格留给「更多」）。每行几个读网格自己的
  `mNumsPerRow`（手机 5 列，读不到时按 5 兜底）。
- **开关打开时无条件接管返回值**：宿主自己的 `min(总数, 9)` 在「9 到上限之间」这一段同样生效，
  只在越界时才改等于没改。
- **多出来的站点不删不丢**：宿主自己算 `mMoreSiteCount = 总数 − 显示数`，归进「更多」入口。

### 1.15.2 修的界面问题

- **主页第 2 行末格图标 / 文字叠在一起** —— 宿主的 `QuickLinksPanel#onLayout` 对「更多」格有硬编码位置：

  ```
  pos = (child == mShowMoreQuickLink && isInSimpleHome()) ? 9 : i
  ```

  那个 9 = `SIMPLE_HOME_MAX_SITE_COUNT − 1`，同样是**内联常量**。宿主的假设是「简洁版主页最多 9 个
  站点格（位置 0~8），第 10 格留给『更多』」，所以 `显示数 ≤ 9` 时位置正好；一旦放开到 24，
  第 10 个站点格和「更多」格**同时**落在位置 9 → 视觉上糊成一团，网格末尾还空一格。
  现在在 `onLayout` 之后把「更多」格单独按它真实的 child 下标重排一次（公式照抄宿主，读
  `mNumsPerRow` / `mSpacingBetweenItemH` / `mSpacingBetweenItemV` / `mSpacingMarginItem` /
  `mSpacingMarginTopInit` / `mIsLayoutRtl`），它就回到网格末尾。原生场景算出来和宿主一致，天然幂等。

- **「母开关卡 + 它的下拉行」看着挤成一张卡** —— 两者原先各自画同色圆角背景、间距为 0，
  圆角处连成一片。改为一张卡片组（`EntryGroup` + `EntryDivider`，组内一条细分割线），
  与其它卡片一样留出组间距。涉及「User-Agent 伪装 + UA 伪装模式」「默认搜索引擎 + 选择引擎」
  「主页快捷方式行数 + 行数」三组。

### 顺带查清的几件事（宿主 20.27）

- 主页网格是**自绘**的 `BrowserQuickLinksPage$QuickLinksPanel`（不是 RecyclerView）；
  尊享版那套 `homepage/quicklinkbox/QuickLinksViewGroup` 才走 RecyclerView + GridLayoutManager
  （手机 5 列 / 大屏 7 列）。
- 数据源 `QuickLinksDataProvider#getSites()` 全量返回，没有 SQL limit，`manageSitesData` 只做过滤
  （简洁版剔除 `mibrowser://video`）。
- 容器 `QuickLinkScrollView` 用 `mMaxHeight`（屏幕可用高 − 底栏 − 71dp）做 AT_MOST 限制，
  屏幕够高时放得下 4~5 行 —— **高度不是瓶颈，不用动**。

### 未改动

功能开关表其余项、hook 逻辑、规则引擎与注入通道全部未动。

### ⚠ 已知语义

这是**上限不是补齐**：快捷方式不足 N 行时只显示自然行数，不补空格子
（也不能补 —— 宿主的铺格子循环是 `for (i in 0 until show) sites[i - offset]`，
返回比总数大的值会越界崩主页）。想真的排到 4 / 5 行，得先有那么多快捷方式。

---

## 1.14.0 (versionCode 38) —— 用户脚本

### 改了什么

- **新增「用户脚本」**：导入油猴式 `.user.js`，按脚本头部的 `@match` / `@include` /
  `@exclude` 匹配页面，页面加载完成后注入执行。管「加功能」——自动展开、去跳转中间页
  这类 CSS 做不到的事；与「自定义拦截规则」（拦与藏）是互补关系。
  脚本管理并入「规则」Tab（列表 / 启停 / 删除 / 查看源码，与规则管理页同构）。
- **注入通道抽成共享件** `webpage/PageInjection`：原来「client 捕获 + onPageFinished 挂载 +
  evaluateJavascript 反射调用」长在 `CustomAdBlockFeature` 私有方法里，且以它自己的开关为闸 ——
  只开脚本、不开自定义规则时通道根本不会被挂上。现在通道独立，元素隐藏 CSS 与用户脚本
  各自注册消费者，捕获逻辑单例化。
- **注入语义（与油猴的差别，导入时逐条说清）**：只注入 http/https 页面（`nativechannel://`
  等宿主内部页按 scheme 过滤，脚本不会注入进宿主 UI）；`document-start` 降级为加载完成后执行
  （不做 HTML 流改写）；GM_* API 不支持，声明过的脚本照常注入（有降级路径的能正常用）。
- **安全边界**：总开关 `script_userscripts` **默认关** + 开启前风险确认；
  只支持本地文件导入（不做 URL 导入，避免远程代码供应链）；metadata 检出
  GM API / document-start / 全域匹配时弹确认浮层，用户点头才落盘；
  单脚本 380K 字符、共 64 个上限（ModuleService 单 value 400K 字符是硬天花板）。

### 存储与同步

- 脚本库存独立 SP 组 `userscripts`（与 `adrules` 物理隔离，互不挤占上限）；
  **每脚本一个 key**（`s_<id>` → JSON）+ 索引 key —— 整库一个 value 的话，
  两三个大脚本就会顶到「单 value 超限静默跳过」，每脚本一 key 后上限变成「单脚本 380K」，
  导入时超限明确拒绝。
- 宿主侧 `UserScriptChannel` 读端与 `AdRuleChannel` 同构（remote preferences + 5 秒节流 +
  指纹比对）；`UserScriptFeature` 8 秒轮询，指纹变了才重编译匹配表，回调只读 @Volatile 引用。
- verify_static.py 新增「脚本库组名两处一致」检查（与规则库同款）。

### 未动的部分

去广告 / 界面精简 / 高级各功能的 hook 逻辑、规则引擎与解析护栏、检查更新，全部未改动。

## 1.13.0 (versionCode 37) —— 检查更新

### 改了什么

**功能开关、配置键、hook 逻辑、规则引擎一行未动**，只动模块 App 侧。

- **关于页新增「检查更新」**：点按即查 GitHub Releases（`/releases/latest`，无需 token）。
  发现新版本时弹更新日志与下载入口——按钮跳浏览器（优先 APK 资产直链，退回 Releases 页），
  下载 / 校验 / 安装交给系统，不做应用内下载（省掉存储权限与安装会话）。
  已是最新、检查失败也有明确反馈。
- **打开应用时自动检查**：`MainActivity.onCreate` 触发，默认开启、每 24 小时至多一次
  （按上次**成功**检查时间节流，失败下次打开重试），**失败与「已是最新」一律静默**，
  只有发现新版本才弹窗；本进程只查一次，旋转重建不重复。
- **关于页新增「自动检查更新」开关**：存独立本地 SP（组名 `update`），
  **不进宿主开关表**——宿主不需要这条数据，也不该被全量镜像进框架数据库。

### 实现说明

- **零新增依赖**：网络用 JDK 自带 `HttpURLConnection`（OkHttp 约 +800KB，不值）；
  JSON 复用工程已有的 `kotlinx-serialization-json`。新增文件：
  `update/UpdateChecker.kt`（取数 + 版本比较 + 节流）、
  `ui/UpdateState.kt`（Compose 可观察状态）、`ui/component/UpdateDialog.kt`（浮层）。
- **版本号按段比较**（`1.9.0 < 1.10.0`），绝不字符串比较。
- **请求细节**：超时 5s/8s 快速放弃；GitHub 限流（HTTP 403）与 DNS / 超时都翻成
  用户能看懂的一句话；同一时刻只允许一个请求在飞，重复点按给「上一次检查还没结束」。
- **浮层**沿用 1.12.1 的贴底让位 + 限高方案（`DialogInsets`），长更新日志内部滚动。
- 网络只发生在**模块进程**，hook 侧与宿主进程完全无感知；`INTERNET` 权限
  1.8.0 规则 URL 导入时就有了，本版未新增权限。

## 1.12.1 (versionCode 36) —— 浮层不再被底部导航栏压住

### 修了什么

**功能、开关键、hook 逻辑、规则引擎一行未动**，只动界面层。

- **浮层位置太靠下、内容与按钮被挡**：详情 / 单选 / 确认三个浮层都是自绘的「贴底大卡片」，
  铺在主界面 Scaffold 的**内容区**里 —— 而底部导航栏是 Scaffold 后画上去的，
  于是卡片底部被底栏盖住：正文看不全、关闭按钮点不到。
  原先只加了 `navigationBarsPadding()`（只避开系统导航条），**没算上底栏这一层**。
  现在把底栏高度（`innerPadding.calculateBottomPadding()`）传给浮层，与系统导航条**取大者**
  （不是相加 —— miuix 导航条自身已带导航条内边距，相加会多留一层空白），
  底部再加一层页面边距，卡片不再贴着底栏。
- **卡片整体没限高**：以前只给正文限了 320dp，卡片本身可以无限长，屏幕一矮就顶出屏幕外，
  按钮跟着被推到看不见的地方。现在浮层用 `BoxWithConstraints` 拿到屏幕高，
  卡片限高为「屏幕高 − 底部让位 − 顶部留白」；中段（详情正文 / 选项列表）用
  `weight(1f, fill = false)` 跟随剩余空间压缩并内部滚动 ——
  标题与底部按钮**始终在屏幕内**，屏幕够高时卡片仍收着长（不撑满）。
- 同类问题一并覆盖：规则管理页的「从 URL 导入」与「规则明细」两个浮层、风险开关的确认浮层。

### 说明

- 新增 `ui/component/DialogInsets.kt`：底部让位与卡片限高两处计算集中在这里，五个浮层共用，
  下次再加浮层直接引用，不用再各自算一遍。
- `ui/CatalogComponents.kt` 的 `DetailBody` 增加 `modifier` 参数（原来固定限高 320dp、
  不参与卡片的高度分配）。

## 1.12.0 (versionCode 35) —— 规则管理页搬进 Compose，界面 100% 无 View

### 改了什么

**功能、开关键、hook 逻辑、规则引擎、解析护栏一行未动**，只动界面层与文档。

| 类别 | 之前（1.11.0） | 现在（1.12.0） |
|---|---|---|
| 规则管理页 | `RuleManagerActivity`：View + XML 布局 + `MaterialAlertDialogBuilder`，与其余页面两套观感 | `Route.RuleManager` 二级页：Compose + 同一套令牌与组件，导入 / 查看 / 删除三个弹框全部自绘 |
| 规则库概况刷新 | 靠 `ActivityResult` 回调（管理页是独立 Activity） | 同进程修订号 `RuleLibraryState.revision` + `produceState` |
| 规则库统计 | 组合期在主线程读 SP 并全量解析启用中的规则 | `Dispatchers.IO` |
| `ui/FeatureCatalog.kt` | 1204 行：目录数据 + 全部展示组件混在一起 | 529 行只管数据；组件拆到同包的 `ui/CatalogComponents.kt`（拆文件不拆包，调用点 import 不变） |
| 残留 XML | `res/layout/` 两个布局 + `strings.xml` 里 25 条界面文案 | 全部删除（`strings.xml` 只剩 manifest 用的两条，`res/layout/` 为空） |

### 修复

- **浮层叠加**：在功能详情浮层里点亮风险开关（安全检测 / 解锁隐藏项）时，确认浮层会压在详情卡之上，
  两层 `scrim`（各 50% 黑）叠成 75% 黑。现在先收起详情再弹确认。
- **列表状态错配**：「更新日志」二级页的列表没给 `key`，折叠态却记在条目内部 ——
  版本一多、条目被回收复用时，会把某个版本的展开态搬到另一个版本上。
- **主线程磁盘 IO**：规则库统计改为协程 + IO 线程（见上表）。
- **返回键落点**：主界面返回键的判定从 `currentPage` 改为 `settledPage`，滑动动画途中不再乱跳 Tab。

### 说明

- `rememberIsWideScreen()` 保留未删：1.10.3 做过的宽屏留白在 1.11.0 的 Compose 重写里丢了，
  这个函数与 `DsSpace.contentMaxWidth` 是接回它的零件，注释已标明「当前无调用」。
- `res/values/design_tokens.xml` 保留：本工程已无 View 布局消费它，留着是为了三工程对账
  （`sync_check.py` 按名单比对三边），Compose 侧真源仍是 `ui/DesignTokens.kt`。
- 令牌新增一处实质使用：强调色底上的前景色从硬编码 `Color.White` 改为 `onAccent()` 令牌；
  `DesignTokens.kt` 补了一份「本工程实际在用 / 未用」清单。

## 1.11.0 (versionCode 34) —— 设置界面重建为「三 Tab + 二级页」（Compose + miuix）

### 改了什么

界面整体重建。**功能、开关键、hook 逻辑、规则引擎一行未动**，只动界面层与构建配置。

| 类别 | 之前（1.10.3） | 现在（1.11.0） |
|---|---|---|
| 技术栈 | `PreferenceFragmentCompat` + 自绘 `SwitchRowPreference` + XML 版式 | Compose + miuix 0.9.3 + navigation3（与番茄 HookFanqie 1.2.0 同架构） |
| 页面结构 | 底部导航两栏（功能 / 关于），关于页把信息表与更新日志全铺开 | 三 Tab（功能 / 规则 / 关于）+ 横向分页；项目信息 / 更新日志 / 诊断 / 应用设置四个二级页走真正的返回栈 |
| 一级页 | 关于页两屏多 | 只放开关 + 入口，基本一屏看完（长内容全部下沉） |
| 详情弹窗 | `MaterialAlertDialogBuilder` + `dlg_feature_detail.xml` | 自绘 Box 叠层（切 Tab / 进二级页回来状态一致；切换后不关窗） |
| 下拉项 | `ListPreference`（UA 模式 / 搜索引擎） | 卡片行 + 自绘单选浮层，跟随母开关置灰 |
| 开关数据 | `res/xml/prefs.xml` + `ui/FeatureDetails.kt` + `ui/Changelogs.kt` 三处 | 合到 `ui/FeatureCatalog.kt`（目录 / 详情 / 分区 / 更新日志 / 项目信息） |
| 规则管理 | 功能页里的一个入口项 | 独立「规则」Tab：两个开关 + 规则库概况卡 + 入口（页面本身仍是 View 实现） |
| Kotlin | AGP 9 内置 2.2.10 | 覆盖到 2.4.20（miuix 0.9.3 由 Kotlin 2.4.0 编译、依赖 compose foundation 1.11.1） |

### 实现要点

- 新增 `ui/{MainActivity,DesignTokens,FeatureCatalog,SettingsPrefs}.kt`、
  `ui/{theme,navigation,utils,component}/`、`ui/page/{MainPage,MainTabPolicy,ToggleState}`
  与 `ui/page/{features,rules,about}/`、四个二级页。
- 每个 Tab 自带 `Scaffold + TopAppBar`；页面左右边距与「顶栏 + 底栏」安全区统一由
  `ui/utils/Page.kt` 的 `pageContentPadding` 给（卡片是 `fillMaxWidth()`，不给就贴屏边）。
- 开关状态提到 `ToggleState` 单点持有：`SnapshotStateMap` + `SettingsPrefs`（本地 SP 是唯一真源，
  每次写入后经 `ModuleService` 全量镜像到框架数据库）。设置页「恢复默认」后返回主界面立刻同步。
- ⛔ 三个浮层（详情 / 单选 / 风险确认）全部自绘：**不用** miuix 的 `WindowDialog` —— 它走
  navigationevent 的预测性返回，要求宿主提供 `NavigationEventDispatcherOwner`，模块自己的
  Activity 没有，一点就崩。
- ⛔ `miuix-blur` 没加（AAR 声明 minSdk 33，本模块 minSdk 26，加了 manifest 合并直接失败）。
- 删除：`SettingsActivity` / `PrefsFragment` / `AboutFragment` / `SwitchRowPreference` /
  `CardRowDecoration` / `FeatureDetails` / `Changelogs`、`res/xml/prefs.xml`、
  `res/menu`、`res/color`、七个旧 layout、`arrays.xml` 与一批不再引用的 drawable / string。
  `res/values/design_tokens.xml` 保留（三工程对账脚本仍读它）；`themes.xml` 只剩主题本身。
- `tools/verify_static.py` 跟着改：开关 key 对齐的真源从 `prefs.xml` 换成 `ui/FeatureCatalog.kt`
  （新增「分区表是否漏登记」「详情是否漏写」「选项表常量是否存在」三项），
  符号交叉检查补上顶层 `val` / 扩展函数（否则新增的 import 全被误判成无法解析）。

### 验证

`tools/verify_static.py` 通过（13 项开关 key / 分区表 / 详情 / 资源 / 括号平衡全部对齐）。
`:app:assembleRelease` 编译通过，产物 `versionCode=34` / `versionName=1.11.0`（minSdk 26 / target 34）。
首次同步需下载 Compose 编译器 2.4.20 与 miuix / navigation3 依赖。

## 1.10.3 (versionCode 33) —— 三工程统一设计规范 v2（纯样式层）

### 改了什么

与多看调谐器 1.26、番茄 HookFanqie 7.2.31 共用同一套设计令牌。页面结构、Preference 树、
开关键、跨进程写端全部未改，只动样式层。

| 类别 | 之前（1.10.2） | 现在（1.10.3） |
|---|---|---|
| 设计令牌 | 数值散落在 style / layout / Kotlin 常量里 | 新增 `res/values/design_tokens.xml`（`ds_*` 间距 / 尺寸 / 圆角 / 胶囊 / 字号 / 行距 / 动效时长 / 阴影），三工程同名同值 |
| 大屏 | 固定 16dp 页边距 | `values-sw600dp` 96dp、`values-sw720dp` 160dp，正文最大宽度 640dp |
| 行距 | 只给 fontSize，靠字体默认行高 | 正文 19sp、标签 17sp、脚注 16sp、等宽 18sp（与另两工程一致） |
| 色 | 缺 `field` / `outline` / `arrow` / `danger` / 主色上的涟漪色 | 补 `mx_field` `mx_outline` `mx_arrow` `mx_danger` `mx_ripple_on_accent`，明暗各一套 |
| 图标 | 16dp 视口、2.2 描边箭头；功能页 Tab 是实心 | 24dp 视口、1.9 描边、圆头圆角（`ic_mx_arrow` / `ic_mx_tab_features`） |
| 阴影 | 底栏 10dp | 卡片 0 / 底栏 8dp / 弹窗 16dp（`ds_elevation_*`） |
| 组件样式 | 每个 layout 各写各的属性 | `themes.xml` 里集中成 `MxText*` `MxCard*` `MxRow*` `MxSectionHeader` `MxCapsuleTag*` `MxNavIndicator` `MxDetail*` `MxInfo*`，全部引用 `@dimen/ds_*` |

### 实现要点

- 新增 `res/values/design_tokens.xml` + `values-sw600dp/` + `values-sw720dp/`；
  颜色仍沿用本工程的 `mx_*` 前缀（只补缺，不重命名），色值表见规范文档。
- `ui/CardRowDecoration.kt` 的圆角 / 行距 / 分区落差改从资源读；`ui/PrefsFragment.kt`
  的底栏高度、胶囊动效时长与圆角不再写 Kotlin 常量。
- 布局里的裸数值全部换成 `@dimen/ds_*`（`dlg_feature_detail.xml` 里重复的
  `layout_width` 一并清掉，之前是 mergeDebugResources 直接报错）。
- 单一真源：`三工程统一设计规范 v2.md`（本地设计规范库）；对账脚本
  `sync_check.py`（三边 154 项令牌/色值一致性，exit 0 = 通过）。

### 验证

`./gradlew :app:assembleDebug` 与 `:app:assembleRelease` 均通过；观感验证步骤见规范文档末节。

## 1.10.2 (versionCode 32) —— 设置页改「一条一卡」，关于页 hero 改版

### 改了什么

纯界面版式改版，功能、开关键、跨进程通道均未改动。

| 位置 | 之前（1.10.1） | 现在（1.10.2） |
|---|---|---|
| 功能页列表 | 一组一张卡（组内用细分隔线拼成一整张） | **一条一卡**：每个开关一张 20dp 圆角独立卡片，行间 10dp 缝隙 |
| 卡片内边距 | 行高 62dp、标题 14sp / 副文案 11sp | 18 / 16dp、标题 16sp 粗体 / 副文案 13sp |
| 分区标题 | 12sp 粗体、与卡片正文对齐 | 14sp 次要色、比卡片正文更靠左 8dp |
| 页面大标题 | 21sp / 副标题 12sp | 30sp / 副标题 13sp |
| 关于页 | 图标卡（白底居中）+ 简介卡 + 更新日志（一张卡里多段） | **hero 主卡**（主色 12% 底 + 22sp 粗体模块名 + 实心主色版本胶囊 + 定位句）+ 简介卡 + 「项目信息」独立小卡 + 「更新日志」一版一卡 |
| 更新日志条目 | 版本号（含 versionCode）一行 + 要点 | 版本号 16sp 粗体 + versionCode 小字 + 「当前 / 历史」tag 胶囊 + 要点列表 |
| 行水波纹 | 方形（在卡片圆角外溢出成方角） | `bg_mx_row_ripple`：mask 裁到 20dp 圆角 |

### 实现要点

- `ui/CardGroupDecoration.kt` → **`ui/CardRowDecoration.kt`**：不再按「分组」拼接卡片，
  而是给每一行画一张完整的 20dp 圆角卡片，`PreferenceCategory` 只当分区标题（不画卡、
  上方多留 22dp 落差）。旧文件已删除。
- 新增资源：`bg_mx_hero`（hero 底）、`bg_mx_pill_solid`（hero 里的实心版本胶囊，hero 底本身就是
  主色淡底，再用淡底胶囊会看不见）、`bg_mx_row_ripple`；新增颜色 `mx_ripple` `mx_on_accent`；
  新增 style `MxSectionHeader` / `MxInfoLabel` / `MxInfoValue`。
- 关于页结构由 XML 承担（`view_about.xml`），`AboutFragment` 只做三件事：填运行时版本号、
  填框架服务状态、按 `Changelogs.ALL` 生成「一版一卡」（首条挂「当前」tag）。

### 为什么改

三个兄弟工程（HookFanqie / DuokanTuner / HookBrowser）从 1.9.6 起共用同一套设计令牌，
但番茄 HookFanqie 7.2.30 把设置页改成了「一条一卡 + hero 关于页」的版式，这里跟进对齐 ——
三边观感一致，改一处令牌三边一起改（见 `docs/胶囊特效统一规范.md`）。

---

## 1.10.1 (versionCode 31) —— 补上写入端：开关真的能同步到宿主了

### 症状

1.10.0 装上后不再闪退、功能也注册了，但**改的开关不生效**。真机日志（TAG `HookBrowser`）：

```text
模块已加载（API 102，框架 LSPosed 2.2.0）
读取开关失败，回退到默认值（misc_debug=false）
【规则】规则库为空，未导入或宿主读不到：组 adrules 为空（模块进程还没写过规则库）
```

### 根因：只迁了一半

1.10.0 把**读取端**迁到了 `XposedInterface#getRemotePreferences` —— 它读的是**框架数据库**。
但**写入端**没动：模块 App 改开关时仍然写自己私有的 `shared_prefs/`。两端根本不是同一份数据。

关键判读是那句「**组 adrules 为空**」而不是「拿不到组」—— 句柄建起来了，
只是从来没人往里写过。所以这不是权限问题，也不是路径问题，是**压根没写**。

### 修法：libxposed service

写入端只能走框架服务：

1. manifest 声明 `io.github.libxposed.service.XposedProvider`，authorities 必须是
   `${applicationId}.XposedService`（框架按这个约定来找，写错同样是静默失效）；
2. 框架通过它把 `IXposedService` 的 binder 送进模块进程，`XposedServiceHelper` 接收；
3. 拿到 `XposedService` 后 `getRemotePreferences(group)` 取到**同一个**远端组，写入即生效；
4. `commit()` 是一次同步 Binder 调用（`updateRemotePreferences`），不需要额外等待。

新增 `ModuleService` 承担这一层，并把本地 SP **全量镜像**过去（覆盖式：先 clear 再逐条 put ——
本地是唯一真源，增量会累积出「本地删了、远端还在」的幽灵 key）。
服务还没连上时组名记进待推队列，连上后自动补推。

触发点：`SettingsActivity.onCreate` 连一次；`PrefsFragment` 监听本地 SP 变更后防抖 300ms 推；
`AdRuleStore.save` 写完推。

### 附带

- 「关于」页状态行改为显示框架服务的连接状态（≤1.9.9 显示的「开关文件权限」在数据库通道下已无意义）。
- `minSdk` 23 → 26：service 库要求 Android 8.0 起。
- 静态走查新增一项：manifest 必须声明 `XposedProvider` 且 authorities 以 `.XposedService` 结尾。

---

## 1.10.0 (versionCode 30) —— 迁移到 libxposed API 102

### 起因

1.9.8 为了消掉 LSPosed 的废弃警告，把 `xposedminversion` 从 93 降到 82 并删掉了
`xposedsharedprefs`（这两步确实是官方给出的消除方式）。但**副作用没被评估到**：

- 不再重定向后，模块的 SP 落到 `/data/user_de/0/<pkg>/shared_prefs/`；
- 该目录是 **uid 私有**，宿主进程（另一个 uid）`父目录[读=false 进入=false]` ——
  **连目录都进不去**，chmod 文件本身毫无意义；
- LSPosed 停用重定向后，原来那份 `/data/misc/apexdata/<uuid>/prefs/` 也不再更新，只剩旧值。

真机表现：**基本功能正常，但改的开关全部不生效**（每次注入都打
`读取开关失败，回退到默认值`）。默认 true 的广告类开关看起来「正常」，
默认 false 的 `misc_unlock_pref` / `misc_debug` / `misc_security` 永远开不起来。

1.9.9 曾试图「由模块进程把 XML 镜像到 `/data/local/tmp`」，但前提不成立：
`fix()` 跑在模块自己的进程（普通 app uid），**根本写不了**该目录。

### 这一版做了什么

**换掉整条跨进程通道，而不是继续修权限。**

| 版本 | 通道 | 结果 |
|---|---|---|
| ≤1.6.5 | `XSharedPreferences` | 异步加载 + 权限 0660 → 宿主导出空表 |
| 1.6.6 / 1.6.7 | 自己扫路径 + 直读 XML | 同步可靠，但靠 `chmod o+r` 硬撑 |
| 1.9.8 | 删 `XSharedPreferences` 消警告 | **功能全失效**（见上） |
| 1.9.9 | 镜像到 `/data/local/tmp` | 前提不成立，机制作废 |
| **1.10.0** | **`XposedInterface#getRemotePreferences`** | 存框架数据库，跨进程直读，**零权限 hack** |

### 具体改动

**构建与声明**

- `compileOnly(files("libs/api-82.jar"))` → `compileOnly("io.github.libxposed:api:102.0.0")`；
  删除 `app/libs/api-82.jar`（API 102 明确**禁止**调用旧 `de.robv.android.xposed` API）。
- 模块身份从 manifest meta-data 迁到 `META-INF/xposed/`：
  `module.prop`（minApiVersion=101 / targetApiVersion=102 / staticScope=true）、
  `java_init.list`、`scope.list`。删除 `assets/xposed_init` 与
  `xposedmodule` / `xposedminversion` / `xposedscope` meta-data、`@array/xposed_scope`。
- `proguard-rules.pro` 改为保留 `io.github.libxposed.api.XposedModule` 子类与入口类。

**入口与接口层**

- `MainHook`：`IXposedHookLoadPackage` → 继承 `XposedModule`，
  覆写 `onModuleLoaded`（把 `XposedInterface` 交给 `Hooks` / `Config` / `Log`）
  与 `onPackageLoaded`（原 `handleLoadPackage` 的功能注册逻辑原样保留）。
- `Hooks`：`XposedBridge.hookAllMethods` → `x.hook(Executable).intercept(Hooker)`。
  **对 features 保持旧的 `param` 外观**：适配器构造 `HookedCall`（`thisObject` / `args` /
  `result` / `method`），before 阶段若 `result` 被赋值就直接返回（= 旧的「阻断」），
  否则 `proceed()` 后把真实返回值喂给 after 回调。
  `result` 的 setter 会同步置位 `hasResult` —— 否则 `p.result = x` 这种写法会被静默忽略。
- 新增 `Xp`：自带反射层（`findClass` / `field` / `setField` / `call` / `callStatic` /
  `newInstance`），取代不再提供的 `XposedHelpers`。失败只记日志、绝不外抛。
- `XLog`：`XposedBridge.log` → `XposedInterface#log(priority, tag, msg)`（框架未就绪时退回 logcat）。

**开关读取**

- `Config` 重写：`getRemotePreferences("settings")` 取 `SharedPreferences`，
  句柄按组名缓存（一次跨进程往返），加 1 秒 TTL 值缓存。
  **删除** `candidateFiles()` / `parsePrefsXml` / `describe` / `fileMode` / `selfCheck`
  整套文件扫描与 XML 正则解析。
- **删除 `PrefsFileAccess.kt`**（整个文件权限机制）；`AdRuleStore.save` 不再 chmod；
  `PrefsFragment` 不再在 SP 写入后延迟修权限；`AboutFragment` 不再显示权限串。
- `AdRuleChannel` 重写：规则库改从 `getRemotePreferences("adrules")` 读，
  删除 `/data/misc/apexdata` 逐层扫描与 XML 反转义。

**文档与工具**

- `tools/verify_static.py` 升级到 18 项：新增「manifest 不得残留 xposed* legacy 声明」、
  「META-INF/xposed 三份注册文件与入口类/宿主包名对齐」、
  「全工程不得出现旧 API 的可执行引用」（注释里的历史说明不计）。
  原第 5 项（`assets/xposed_init` 对齐）与第 10 项（规则库名三处一致）随之调整为两处。
- README 的版本、依赖、目录树、判读日志全部同步。

### 需要用户验证

- API 102 需要 **LSPosed 2.x**；真机上确认 `getRemotePreferences` 能读到模块写的开关
  （日志里应有 `【诊断】remote preferences 已就绪（组=settings），初始 N 个开关：[…]`，
  `N>0` 即通）。
- 作用域由 `scope.list` 声明且 `staticScope=true`，LSPosed 的作用域界面里是**只读**的，
  不要按 1.9.x 的习惯去那里勾选。
- 规则库（`adrules` 组）如有已导入的规则，升级后需确认仍能读到；
  通道换了，但组名与 key 未变（`adrules` / `sets`）。

---

## 1.9.8 (versionCode 29) —— 移除 LSPosed 废弃项：XSharedPreferences

> ⚠ **本版引入缺陷（已由 1.10.0 修复）**：去掉框架重定向后，模块 SP 落进
> uid 私有目录 `/data/user_de/0/<pkg>/shared_prefs/`，宿主进程**连父目录都进不去**，
> 导致所有开关读不到（默认 false 的开关永远开不起来）。
> 教训：消除废弃警告时，必须同时确认**被删掉的那条通道原本承担了什么职责**。

LSPosed 模块页给本模块打了「使用了已废弃且即将移除的功能」标记。根因在 LSPosed 2.2.0 的改动：

> New XSharedPreferences is scheduled for official removal in version 2.3.0.
> Deprecation warnings have been added to the module page for modules at risk of
> compatibility issues. The probe logic identifies legacy modules that declare
> support for `xposedminversion` **and** contain an XML file with others readable
> permission. **To eliminate the warning, upgrade to libxposed or set
> `xposedminversion` to 82 and remove `xposedsharedprefs`.**

本模块**两条判定条件全中**：

| 条件 | 本模块 |
|---|---|
| `xposedminversion >= 93` | `93` |
| 存在 other 可读的 prefs XML | `xposedsharedprefs=true` + `PrefsFileAccess` 主动放开 other 读权限 |

### 修复（官方给的两步，改动最小）

1. `AndroidManifest.xml`：`xposedminversion` **93 → 82**。
2. `AndroidManifest.xml`：删除 `xposedsharedprefs` meta-data。

### 这两个东西本来就没在起作用

模块从 1.6.6/1.6.7 起就把读取链路换成了「自己扫路径 + 自己解析 XML」：

- `Config.raw()` 原先就是「直读结果优先，`XSharedPreferences` 兜底」，兜底那条在真机上
  从来没给出过有效读数（异步加载 + 权限不足）。
- `XSharedPreferences.makeWorldReadable()` 的调用被 `runCatching` 包着，本身就不依赖它成功。
- 权限放开真正靠的是模块进程的 `PrefsFileAccess.fix()`（chmod 文件本身 + 逐级父目录）。

所以本次删除的是**纯兜底代码**，功能行为不变。

### 路径变化（已覆盖，无需额外处理）

去掉 `xposedsharedprefs` 后 LSPosed 不再重定向模块 SP，文件从
`/data/misc/apexdata/<uuid>/prefs/<pkg>/` 落回 `/data/user_de/0/<pkg>/shared_prefs/`。
`Config.candidateFiles()`、`PrefsFileAccess.locateAll()`、`AdRuleChannel` 的扫描列表**都已包含该根**
（三个文件都显式枚举了 `/data/user_de/0/<pkg>/shared_prefs/`），因此读写链路不受影响。

### 顺带清理

- `Config.kt` 删除 `XSharedPreferences` 字段、`.makeWorldReadable()`/`.reload()` 调用、
  异步读数诊断线程；`raw()` 简化为纯直读。
- `AdRuleChannel.kt` / `PrefsFileAccess.kt` 的注释改为反映新路径。

### 未采纳的方案

「迁移到 libxposed API 101」改动面大（入口类、`META-INF/xposed/module.prop`、依赖、构建脚本全动），
且旧版 LSPosed 1.9.x 不再兼容。当前方案已能消除警告且零功能风险，故不采纳。

## 1.9.7 (versionCode 28) —— 错误页去广告：摘掉「热搜榜」

「无法访问」错误页底部挂一条**「热搜榜」**，点进去跳的是**大米搜索（DJY）** —— 跟用户要访问的
站点毫无关系，是一条纯推广榜单。本版把它摘掉。

### 错误页是混合页，不是普通网页

起初按老思路在 Java 侧找「渲染热搜榜的列表」，一无所获 —— 因为错误页真正的样子是：

```
native chromium 读 res/raw/miuichromium_error_page.html（119,682 字节，单行无换行）
  → 交给 WebView 渲染
  → 页面 JS 通过 JS 桥反向问宿主要数据
```

桥的出口是 `HybridActionDispatcher#call(String): String`（`send` 只是转调它），
在构造时以 `MiHybrid` 的名字挂成 JavaScriptInterface。JS 侧调用形式：

```js
window.MiHybrid.send("nativechannel://getDefaultPageInfo")
```

URL 的 **host 就是 action 名**，宿主按名去 `HybridActionInjector` 的注册表（`abi.smali` 里共
**166 条**）取实现类，反射 `newInstance` 后调 `dealAction(bean, webView)` —— **返回值就是 JS 拿到
的字符串**。（四个目标 action 都直接继承 `Object` 并实现 `IAction`，不是 `HybridAction` 子类，
所以在 `call()` 里走的是「当前线程直接 dealAction」那一支，而不是 `mMainHandler.post(...)` 那一支。）

### 热搜榜的唯一开关是一个布尔

模板 JS 里逐字核出来的判据：

```js
e = JSON.parse(o.excuteClientAction("getDefaultPageInfo"));
d = e.searchEnabled;                       // 搜索总开关
_ = e.isHotSearchAddImport || !1;          // ★ 热搜榜的唯一开关
if (!d) return 0;                          // 搜索整体关 → 连「重新搜索该网页」按钮都不加
0 === e.sceneType && e.realTimeHotSpotSwitch && ((_ ? c : n)(), E = 0);
1 === e.sceneType && e.guessYouWantSwitch     && ( 猜你想搜, E = 1, 空则回落到 (_ ? c : n)() );
```

渲染总条件 `d && ["a","c"].includes(type) && 0 < l.length`，三个分支：

| `_` | `E` | 渲染出来的是 |
| --- | --- | --- |
| `true` | 任意 | `hot_search_list` / 标题**「热搜榜」** / `newJump` → 跳大米搜索 |
| `false` | `0` | `search_result` / 标题「搜索发现」 / `jump` |
| `false` | `1` | `want_search` / 标题「猜你想搜」 / `jump` |

`_` 来自宿主 `GetDefaultPageInfoAction#dealAction` 里的 `KvPrefs.u5()`。**把它变成 false，
热搜榜就永远进不去真分支**，而「搜索发现」「猜你想搜」这两条真搜索建议刚好跑得到。

### 实现：改返回值，不拦调用

新增 `features/ErrorPageFeature.kt`，只挂 `HybridActionDispatcher#call(String)` 的 **after**，
在返回值字符串上把 `isHotSearchAddImport` 从 `true` / `1` / `!0` 改成假值。

三个考虑：

1. **不拦调用本身** —— 拦下来会让整个错误页拿不到开关数据。只改一个布尔，错误提示文案、
   `switchOn` 布局状态、以及 `refresh` / `check` / `localCheck` / `clean` / `detail` /
   `research` / `inKidsMode` 这些按钮全都不受影响。
2. **字符串替换而不是 `JSONObject` 重排** —— 解析失败只是「这次没拦到」，不会把整份数据变成
   `{}` 让页面白掉；也不用担心中间多包一层泛型。
3. **不用 `ErrorPageResource#getLoadErrorPageContent()` 改模板** —— 那是 static 方法，hook 得到，
   但 119 KB 单行模板一换版正则就静默失效，改错了直接白页。
   （备选方案留在 `docs/宿主20.27-hook目标核对.md` §3.5：二进制 patch 模板里
   `excuteClientAction:t}}()` 这个**全文件唯一**的锚点。）

开关 `ad_error_page_hot`，**默认开**。

### 顺手排查了错误页以外的面

把 `HybridActionAutoInjector_Browser#init()` 的 166 条注册表全量导出，`ad/` 与 `commerce/`
包下一共 6 条广告 action：

| action | 类 | 行为 |
| --- | --- | --- |
| `drawAdBanner` | `...ad.DrawAdBannerAction` | `WebAdManagerFactory.create(NovelBannerManager, WebView)` → `setData` + `start()` |
| `shortVideoADShow` | `...ad.ShortVideoADShowAction` | 发本地广播 `browser.action.js_action` / `…short.video.ad` |
| `openTextAnchorAd` | `...ad.OpenTextAnchorAdAction` | 发 RxBus 事件 `miuix…m1(link, docId)` |
| `openLandingPage` | `...commerce.OpenLandingPageAction` | 打开落地页 |
| `trackAdEvent` | `...commerce.TrackAdEventAction` | 广告埋点上报 |
| `getOuterAdData` | `...commerce.GetOuterAdDataAction` | 回 `OuterAdDataHolder.getItemVoListJson()` |

**错误页模板一条都没调**（模板里 `getDefaultPageInfo` / `getHotSearchData` /
`getNewHotSearchData` / `getGuessYouWantToSearchData` 各出现 1 次），它们服务于小说页 /
信息流等其它文档流页面 —— 不在本版改动范围内，已记录在文档里备查。

## 1.9.6 (versionCode 27) —— 统一三工程胶囊特效 + 详情弹窗原地留驻

多看 / 番茄 / 小米浏览器三个模块工程各自演化出了一套「胶囊」，形状与参数互不相同：
浏览器这边是 `bg_mx_pill.xml` 里写死的 `100dp` 圆角、卡片 `14dp`；多看是 `16f` 圆角、卡片 `20dp`；
番茄的版本标签干脆是个 `8dp` 圆角矩形（根本不是胶囊）。同时三边的配色令牌虽然名字相近，值却有出入。

本版以**多看 DuokanTuner 的令牌为基准**，把胶囊抽象成一份跨工程规范，三边逐值对齐。

### 胶囊形状：stadium（圆角 = 高度 / 2）

原先的 `100dp` 是靠「圆角远大于高度、由渲染层收敛」凑出来的全圆 —— 能work，但**不可读**：
看代码不知道最终圆角是多少，改高度时也没人知道要同步改这个数。现在按高度明算：

| 用途 | 高度 | 圆角 | 参数来源 |
| --- | --- | --- | --- |
| 标签胶囊（状态 / 版本 / 更新日志 tag） | 22dp | **11dp** | `bg_mx_pill.xml` / `bg_mx_pill_off.xml` |
| 动作胶囊（页头按钮，浏览器无此物） | 32dp | 16dp | 多看 `Ui.chip` |
| 底栏导航指示器 | 由 M3 给（64×32dp） | 16dp | `MxNavIndicator` 只改底色 |

代码里需要现画胶囊时（颜色过渡动画逐帧重画），圆角走 `CAPSULE_TAG_RADIUS_DP`，
与 XML 里那两个 drawable 必须一致，否则过渡到一半会看到圆角跳变。

### 顺手修掉一个误用

`dlg_feature_detail.xml` 的「注意事项」那一块用的是 `bg_mx_pill` —— 那是个由多行文字撑高
的**块**，套一个 `100dp` 圆角的胶囊底，渲染出来是个圆角矩形，属于把胶囊当块用。
新增 `bg_mx_block.xml`（12dp，与多看 `Ui.RADIUS_FIELD`、番茄的注意事项块同值）换掉它。

### 状态胶囊：切换时要有过渡

原先点「切换」是直接 `setBackground` 换 drawable —— 硬跳变。多看那边是自绘的
`ValueAnimator` + `ArgbEvaluator`（220ms），番茄是 `animateFloatAsState` + `lerp`（220ms）。
这里补上同参数的 `ValueAnimator`，起始色固定取「另一态」的颜色（胶囊只有开/关两态，
从对态插过来就是正确的前一帧，因此不需要给 View 挂状态）。

两个坑：

1. **`render(false)` 的两个场合**：刚打开弹窗、以及外部改了开关之后重新对齐 —— 这两种情况
   界面值已经是终态，再插值就是闪烁。用 `lastOn` 记录上一次真正渲染出去的状态，
   只有状态确实翻转时才放动画（顺带解决了「点切换但被风险确认框拦下、开关没动」也会闪的问题）。
2. **自己发起的 SP 写入要挡掉外部同步**：`SharedPreferencesImpl` 在主线程 `apply()` 时是
   **同步**回调监听器的，而我们监听着 SP 变化来同步胶囊 —— 不挡的话，刚起步的过渡动画会在
   同一帧被拍回终态，等于没动画。用 `suppressingExternalSync` 在 `applyToggle` 前后一开一关。

### 详情弹窗「切换」不再关窗

原先是 `setPositiveButton(label) { applyToggle(pref) }` —— 点一下弹窗就没了，想看效果得重新点开。
现在自己接管 positive button（`setOnShowListener` + 手动 `setOnClickListener`），切完**留在原地**
刷新胶囊和按钮文案。这与多看 `Ui.detailDialog`、番茄 `SettingsScreen.kt` 里 `WindowDialog` + `update(...)` 的交互一致：
三边都是「点一下看效果，不满意接着点」。

`OnDismissListener` 里把 `externalSync` 清掉，避免弹窗关了还持有已回收的 View。

### 配色令牌逐值对齐

以多看 `@color/miuix_*` 为基准（`values` / `values-night` 两套）：

| 令牌 | 旧值（浅 / 深） | 新值（浅 / 深） |
| --- | --- | --- |
| `mx_bg` | `#F2F3F5` / `#000000` | `#F2F2F7` / `#000000` |
| `mx_text_primary` | `#E6000000` / `#E6FFFFFF` | `#191919` / `#FFFFFF` |
| `mx_text_secondary` | `#99000000` / `#99FFFFFF` | `#858585` / `#999999` |
| `mx_accent` | `#3482FF` / `#3D8BFF` | `#3482FF` / `#4C8DFF` |
| `mx_accent_soft` | `#1F3482FF` / `#333D8BFF` | `#1F3482FF` / `#334C8DFF` |
| `mx_divider` | `#0F000000` / `#14FFFFFF` | `#15000000` / `#1AFFFFFF` |
| `mx_track_off` | `#26000000` / `#33FFFFFF` | `#E5E5E5` / `#3A3A3C` |

`mx_track_off` 是变化最大的一项：它同时是开关未选中轨道的颜色（`colorControlNormal`），
从「半透明黑」改成「实色浅灰」后与多看、以及 M3 的 `surfaceContainerHighest` 语义一致。

卡片圆角 `bg_mx_card.xml` / `CardGroupDecoration` 由 14dp 统一到 **20dp**。

### 影响面

- 静态校验 `tools/verify_static.py` 全部通过（开关 key 三处对齐无变化）。
- 配色与圆角是全局改动，三个 tab 的观感都会变；胶囊相关改动只落在设置页与关于页。
- 未新增任何权限、未改 hook 逻辑。

## 1.9.5 (versionCode 26) —— 修复「开关文件权限」误报「未放开」

用户在「关于」栏看到 `开关文件权限：rw-rw-r--（未放开：…）`，问是不是真的没放开。

### 根因：判据取错了位

`PrefsFileAccess.fix()` 里 `ok` 的判据是 `perm.endsWith("r")` —— 但九字符权限串的**最后一位是
other 的 `x` 位**，它的取值只有 `-` 或 `x`，**永远不可能等于 `r`**。于是：

- `good` 恒为 `null` → `Fix.ok` 恒为 `false`；
- 「关于」栏恒显示「未放开」，不管权限实际是什么；
- 更烦的是 `PrefsFragment.fixPermsQuietly()` 在**每次改动开关后**都会弹一次这个长 Toast。

也就是说：**权限早就放开了，只有判定在说谎。**

### 修法

1. **判据改成 other 的 `r` 位** —— 权限串的**第 7 位**（末三位是 other 的 `rwx`），掩码 `0x004`；
2. **缺省值取 0 而不是 -1**：`modeBits()` 在 `stat` 失败时返回 -1，而 `-1 and 0x004 == 4`，
   拿 -1 去判会把「读不到权限位」误判成「可读」；
3. **判据口径收紧到「宿主真正读的那份」**：LSPosed 把模块 SP 重定向到
   `/data/misc/apexdata/<uuid>/prefs/<pkg>/…`，宿主读的就是它。本地那份
   （`/data/user_de/0/<pkg>/shared_prefs/…`）模块进程自己就是 owner，`chmod` 必然「成功」，
   拿它当判据会**假阳性** —— 宿主明明读不到，界面却报「读得到」；
4. 展示用的 `path` / `mode` 与 `ok` 取自**同一份文件**，三者不会再互相矛盾。

没打开（`rw-rw----` 之类）时仍旧报「未放开」，`note` 里带每个候选文件的权限与 `(chmod被拒)` 标记，
继续按老办法分流：**0660/0600 = 权限问题；0664/0666 仍读不到 = SELinux**。

## 1.9.4 (versionCode 25) —— 底部导航两栏 + 「点开关即切换 / 点行看详情」

用户要求：「设计一个包含两个底部导航栏可切换的界面。左侧为功能操作区：点击按钮切换对应功能的
开启/关闭状态；点击该区域的其他位置则展示该项目的详细信息。界面再美化一下」

### 设置页：底部导航两个 tab

- **骨架**换成 `activity_settings.xml`：顶部标题区（`bg_mx_header` 淡出渐变，文字随 tab 变）
  + `FrameLayout` 内容容器 + `BottomNavigationView`（菜单 `res/menu/menu_settings_nav.xml`）。
- **左 tab「功能开关」**= `PrefsFragment`（原左栏内容，现在整页宽）；
  **右 tab「关于」**= 新增 `ui/AboutFragment`（把版本 / 简介 / 权限状态 / 更新日志从 Activity 搬进来）。
- 两个 Fragment 用 **`show/hide`** 切换（不是 `replace`）：切回来时滚动位置、装饰器、SP 监听都还在。
  实例先按 tag 找（旋转屏幕后 FragmentManager 会恢复，直接新建会得到第二份）。
- 选中配色 `res/color/mx_nav_item.xml`，选中胶囊底色 `MxNavIndicator`（M3 默认走
  `colorSecondaryContainer` 的宏，这里换成自己的 `mx_accent_soft`）。

### 交互：点开关 = 切换，点行 = 详情

这一条直接否掉了库自带的 `SwitchPreferenceCompat`，两处硬伤都是查库源码确认的：

1. 它注入到行布局 `android:id/widget_frame` 的开关（`preference_widget_switch_compat.xml`）
   写死了 `android:clickable="false"` —— 点开关等于点整行，两条路径分不开；
2. 它继承的 `TwoStatePreference#onClick` 把「整行点击」直接当切换用，行点击腾不出来
   （`performClick()` 的顺序是：`onClick()` → `mOnClickListener.onPreferenceClick()`）。

所以功能行改成自绘的 **`ui/SwitchRowPreference : TwoStatePreference`**：

- `onClick()` 覆盖成**空** —— 行点击不再切换，直接落到 `setOnPreferenceClickListener`（弹详情）；
- 开关自己画在行布局里（`MaterialSwitch`，`@+id/hb_switch`）；`onBindViewHolder` 里
  **先摘 `OnCheckedChangeListener` 再回填状态**（ViewHolder 复用，否则回填会被当成用户操作写盘）；
- 点开关走 `callChangeListener(value)`：危险开关（安全检测 / 解锁隐藏项）的确认框挂在那儿，
  被否掉就把手柄弹回，界面状态与落盘值不会打架；
- 保留 `TwoStatePreference` 的家底：`isChecked` / `persistBoolean` / `notifyDependencyChange`，
  所以 `app:dependency` 的联动（UA 模式、选择引擎）照旧。
- 详情数据在 **`ui/FeatureDetails.kt`**：作用 / Hook 目标 / 生效方式 / 注意事项，用 `Config` 的
  常量当键（改 key 忘了改表时，界面上一眼能发现绑不上）；弹窗布局 `dlg_feature_detail.xml`，
  底部按钮可以直接切换该项（同样过一遍确认逻辑）。

> ⚠ 下拉行（`ua_mode` / `ui_search_engine_target`）与「规则管理」入口的**行点击是主操作**
> （开下拉 / 进页面），所以详情只挂在开关行上。

### 顺手收紧的

- 行高 54dp → 62dp，左右留白统一到 14dp（分组标题对齐到 30dp）；开关用 M3 的 `MaterialSwitch`。
- 「关于」页去掉与标题区重复的标题，改成一排「图标 + 名称 + 版本胶囊」的头卡。
- `tools/verify_static.py`：`defs` 加 `menu` 类型（并收集 `res/menu` 里的 id，Kotlin 里能引用
  `R.id.nav_*`）；开关 key / 默认值的正则认得自绘的 `SwitchRowPreference`。

## 1.9.3 (versionCode 24) —— 界面重构成 MIUI X（左右两栏）+ 日志分档

用户要求两条：「重构界面，MIUI X 风格，整体左右两栏：左栏各项功能，右栏关于（版本 / 简介 / 更新日志）」、
「尽量减少不必要的日志输出，比如之前的测试日志就不用再输出」。

### 设置页：左右两栏，同屏不切换

- **左栏 = 各项功能开关**（原 `PrefsFragment`）
  - 每行换成自定义布局 `mx_pref_switch.xml` / `mx_pref_link.xml`，分组标题用 `mx_pref_category.xml`；
  - **分组卡片由新的 `ui/CardGroupDecoration.kt` 画**：组内首行圆上角、末行圆下角、中间行直角
    （相邻行拼成一张整卡）+ 组内细分隔线 + 组间留白。行外间距靠 `getItemOffsets`，卡片靠 `onDraw`；
  - 分组判定直接问 `PreferenceGroupAdapter.getItem(pos) is PreferenceCategory`（库自己的可见顺序，
    会跳过 `app:dependency` 不满足而隐藏的项；自己去遍历 `PreferenceScreen` 会因此错位）；
  - `PreferenceFragmentCompat` 在 `onViewCreated` 里加的全宽分隔线装饰（`DividerDecoration`）
    会被整体摘掉 —— 它和卡片打架。
- **右栏 = 常驻「关于」**（`view_about.xml`）：版本（`versionName · versionCode`，运行时读
  `PackageManager`）、简介、作用域、**开关文件权限状态**（1.6.7 的 `PrefsFileAccess` 读数从原顶部
  状态栏搬到这里）、更新日志（`ui/Changelogs.kt`，与本文档同源，只留最近 5 版）。
- **MIUI X 设计令牌**：`mx_bg` / `mx_card` / `mx_text_primary|secondary|hint` / `mx_accent` /
  `mx_accent_soft` / `mx_divider` / `mx_track_off`，浅色在 `values/colors.xml`、
  深色在 `values-night/colors.xml`；主题仍是 `Theme.Material3.DayNight.NoActionBar`，
  **开关的打开色走 `colorControlActivated`**（不自绘 switch）。
- 规则管理页（`activity_rule_manager.xml` / `item_rule_set.xml`）同步换成同套卡片配色。

> ⚠ **布局里不要写 `@android:id/switch_widget`**：`SwitchPreferenceCompat` 会把它自己的
> `preference_widget_switch_compat` inflate 进行里的 `android:id/widget_frame`
> （发生在 `PreferenceGroupAdapter.onCreateViewHolder`）。我们只留一个空的 `widget_frame` 接它，
> 自己再画一个就是两个开关。
>
> 另：`TwoStatePreference#onClick` 会翻转开关，**点击整行 = 切换**，所以行上不能挂
> `setOnPreferenceClickListener`（会连带弹窗）。左栏窄（手机竖屏约 190dp），开关说明一律压成
> 一句话，完整的 hook 类名与方法名见 README「功能与开关」表。

### 日志分档（`XLog`）

| 档 | 何时输出 | 内容 |
|---|---|---|
| `XLog.v(...)` | **只在「浏览器调试模式」（`misc_debug`）打开时**，默认完全静默 | 挂载细节、`【诊断】/【采样】/【注入】/【内置规则】` 等排查信息 |
| `XLog.i(...)` | 始终，每个进程十行以内 | 注入、功能注册完成、规则库摘要、接管/还原、规则导入结果 |
| `XLog.e(...)` | 始终 | 异常（原有的「任何 hook 失败只记日志、绝不外抛」不变） |

- 闸门**每次现查开关**（`Config` 自带 1 秒缓存，开销可忽略），所以宿主运行期间打开调试模式，
  日志当场变详细，不必重启浏览器；读不到配置回退 `false`（静默），方向安全。
- 删掉了「设置页已打开」这类只在模块进程自我确认的测试日志。

## 1.9.2 (versionCode 23) —— 用自定义规则**接管宿主自己的拦截引擎**（不再只是模块自己拦）

1.9.1 把宿主自带的规则**读**进模块引擎，但规则本体还是小米下发的那套。这一版反过来：
**hook 宿主，让它按我的规则过滤**。

### 只能改文件（反汇编结论，不是选择）

宿主把规则交给 native 的路径只有一条，`com.android.webview.chromium.ad.AdBlockHelper$Updator`：

```
updateRules(context) → 线程 → updateRuleList("black") / ("white")
                             → 把 content://com.miui.browser.adblock/… 写到
                               files/data/adblock/miui_blacklist.json / miui_whitelist.json
                             → MiuiStatics.getInstance().notifyAdBlockUpdateConfig()
```

native 按**文件路径**读，Java 侧没有任何「喂规则」的接口可 hook。所以做法是：
**hook 它的写入通道 + 覆盖规则文件 + 叫它重载**。

- `miui_blacklist.json` → 整体替换成导入的请求拦截规则
- `miui_whitelist.json` → 清空（宿主的 `@@` 例外会压掉用户规则，不处理就是「导了但拦不住」）
- 其余三个名单保持原样
- 首次接管前把 5 个文件整体备份到 `.hb_backup/`，**关闭开关自动还原**

### 三条防线防止被宿主覆盖回去

1. Application 一就绪就写（赶在 native 首次读盘之前）
2. hook `AdBlockHelper$Updator#updateRuleList` 与 `AdBlockDataUpdator#{writeJSONFile, updateAdBlackist, update}` —— 宿主一写就贴回
3. 守护线程每 8 秒校验一次：**指纹 + 文件字节数**双重比对（只看指纹文件会被骗 —— 文件还在、内容早被换掉了）

写完立刻调 `notifyAdBlockUpdateConfig()`，**不用重启浏览器**。

### 顺带

- 新增开关 `ad_host_override`，**默认关**（这是唯一会改宿主自身数据的开关）
- `##` 元素隐藏规则**不往里写**：native 不认，写进去只会刷 `<AdBlock> Parse error`，
  那部分继续由模块的 CSS 通道负责
- 与模块自己的 URL 引擎**互补不冲突**：同一请求两边都命中时结果一致（都是拦掉）

## 1.9.1 (versionCode 22) —— 上限集体放宽 + 直接读宿主自带的小米规则库

用户反馈两条：「导入界面显示 **5000 条拦截 + 4000 条隐藏**」是什么意思？「小米浏览器自己应该
内置了一定量的广告规则，**直接改那个**不行吗？」

第一个数字的答案有点难看：**5000 和 4000 正好等于解析层的两个硬上限，规则被静默截断了。**
第二个问题的答案是：**能，而且宿主那套规则早就在跑。**

### 新增：把宿主自带的规则库并进来

反汇编 `com.android.browser.util.AdBlockDataUpdator` 得到的全部事实：

| 事实 | 依据（反汇编位置） |
|---|---|
| 规则库在 `files/data/adblock/`，5 个 json | `init()`：`sParentFilePath = getFilesDir() + "/data/adblock"`；文件名 `miui_{black,white,watch,privacy,business}list.json` |
| 格式是 `{"data":[…]}` | `readBlacklist()`：`new JSONObject(str).getJSONArray("data")` |
| 内容是**标准 Adblock 语法**，喂给 chromium 的 **native** 匹配器 | 真机日志：`chromium: <AdBlock> BlockingRuleMatcher::Parse error \|\|57577.live^$csp=script-src`、`@@\|acfun.cn^$document` |

也就是说宿主早就有一套**比本模块语法更完整**的 URL 规则引擎（`$csp` / `$third-party` /
`$document` / `$generichide` 全认，本模块解析器把这些整条丢弃）。但它只管 URL 维度，
且开关在服务端配置里（`PREF_ENABLE_ADBLOCK` / `disable_webview_adblock_business`）。

所以 1.9.1 起：**只读**读这 5 个文件（`HostAdRules`，60 秒缓存），过一遍本模块的解析器
（同一套护栏 + 自动完成 `##` / URL 两路分流），与用户导入的规则合并进同一个引擎。
好处：用户不导入任何规则时模块也不空转；宿主规则里的 `##` 条目还能走 CSS 通道兑现。

**带 `$` 选项的规则不接**（`||x^$csp=…`、`@@||x^$generichide` 这类）—— 那部分交给 native
引擎。理由：本模块的解析器只会把选项**剥掉**，而剥掉后语义是**变宽**的，
`@@||x^$generichide`（原意只是「不隐藏通用元素」）会变成「放行 x 的所有请求」，
反过来把用户自己导入的规则全压掉。宁漏勿误杀。

**绝不往那个目录写。** 宿主有一套 `watermark` 增量更新协议（`checkUpdateMode` /
`addDiffAdBlockData` / `writeOTAFile`），掺进去会让它的差分对账错乱。

新增 `HostContext`：hook `ContextWrapper#attachBaseContext` 拿宿主 Application ——
那个目录是宿主**私有**目录，模块进程读不到；但 hook 代码跑在宿主进程里，权限等同宿主自己。

### 上限集体放宽（这才是「拦不住」的真凶）

| 位置 | 项 | 旧 | 新 |
|---|---|---|---|
| `AdRuleParser` | `MAX_RULES` | 5000 | **30000** |
| `AdRuleParser` | `MAX_ELEMENT_RULES` | 4000 | **15000** |
| `AdRuleEngine` | `MAX_DOMAINS` | 6000 | **40000** |
| `AdRuleEngine` | `MAX_PLAINS` | 4000 | **8000** |
| `AdRuleEngine` | `MAX_REGEXES` | 1500 | **6000** |
| `AdElementCss` | `MAX_GLOBAL` / `MAX_SCOPED` / `MAX_DOMAINS` | 1500 / 3000 / 400 | **6000 / 12000 / 2000** |
| `AdRuleCodec` | `MAX_JSON_CHARS` | 2 MB | **4 MB** |

**只放宽解析层是没用的** —— 引擎三桶会接着丢，中文规则集里带路径 / 通配的规则全进正则桶，
原来只留 1500 条。三个桶按各自成本分别涨价：域名桶走 HashSet 后缀查，放最宽；
裸串桶是唯一**无条件线性 `contains`** 的桶，只翻一倍。

**⚠ 必须重新导入规则**：被截断掉的部分**从来没有存进规则库**（截断发生在导入那一刻）。
只更新 APK 不重导，规则数还是 5000 / 4000。

**日志**（TAG `HookBrowser`）现在分得开两路来源：

```
【内置规则】宿主规则库 21450 条（miui_blacklist.json=20000 miui_whitelist.json=1450 ...）
【规则】用户 2 组（启用 2 组）：URL 6023 + 隐藏 4123 条；宿主内置 21450 条
       → 分流 URL 20000 + 隐藏 1450 条；合计生效 URL 26023 条（超限丢弃 0）、
       隐藏 5573 条（全局 2400 / 限定 3173，超限丢弃 0）
```

`【内置规则】` 那行只在内容变化时打；读不到 Context / 目录不存在会明确写出来。

## 1.9.0 (versionCode 21) —— 元素隐藏规则（`##`）生效：搜索结果页那种「页面里的广告」终于能治

1.8.1 真机日志：规则 **6023 条全部编译生效**，整场只有 **9 次【拦截】**，百度搜索页依旧满屏广告。

日志把问题指得很清楚 —— 拦到的那 9 条全是百度**埋点**（`fclick.baidu.com`、`ada.baidu.com`），
而推广位本身是搜索结果页 **DOM 里的节点**，URL 清一色是 `www.baidu.com` 自家路径。
请求维度（拦 URL）对这类广告**结构性无效**，不是规则不够多。

**新增：元素隐藏（`##`）走 CSS 注入通道**

- `##selector` / `域名##selector` 不再被丢弃，编译成一段 CSS（`sel,sel{display:none!important}`），
  在 `onPageFinished` 时通过 `evaluateJavascript` 注入 `<style>`；
- CSS 是声明式的，**插一次长期生效** —— 首屏渲染的、以及 SPA 后来动态插入的广告节点都会自动隐藏；
- 域名限定的规则按 `location.hostname` 后缀匹配才拼进 CSS（与 URL 引擎的域名语义一致）；
- 三套 WebView（hyper / miui / 百度 SDK）都靠**按形状找 `evaluateJavascript`** 反射调用，
  不做任何类型强转 —— 三套内核互不相干，强转等于一个都注入不进去。

**护栏**

- 全局规则（无域名限定）要求选择器里出现 class / id / 属性 / 组合器：`##div`、`##iframe`
  这类纯标签名会藏掉正文，直接丢；
- 选择器含 `{` `}`、含 `:style(` / `+js(` / `:contains(` 等注入语法、`#@#` / `#?#` / `#$#`
  例外与扩展语法 → 丢；
- 上限：全局 1500 条 / 域名限定 3000 条 / 域名桶 400 个，超出**记数上报**不静默。

**新增诊断【采样】**

`shouldInterceptRequest` 每个 client 类首次被调用时打一行（类名 + 方法签名 + 参数类型），
之后每 200 次汇总一行。之前的盲区是：日志里只有【拦截】，分不清「hook 没被调到」还是
「URL 取到了但规则没命中」。

**界面**：规则集列表与「查看」弹窗分开显示「N 条拦截 + M 条隐藏」，导入提示同。

**⚠ 老规则集要重新导入一次**

1.8.x 里 `##` 规则是在**导入时**就被丢掉的，规则库里没留存。升级后请到「规则管理」
把原来的 URL / 文件**重新导入一遍**（同一来源是覆盖，不会堆积）。只更新 APK 不重导，
元素隐藏仍然是空的。

## 1.8.1 (versionCode 20) —— 修自定义规则的闪退与「拦不住 / 乱拦」

1.8.0 装到真机后的三个真实故障，全部有 LSPosed 日志佐证：

**① 闪退（命中规则后 21ms 崩进程）**

```
java.lang.ClassCastException: Return value's type from hook callback does not match the hooked method
  at android.app.QuaeGreelt.shouldInterceptRequest
  at com.baidu.searchbox.sailor.BdSailorWebView$BdWebViewClientProxy.shouldInterceptRequest
```

宿主里同时装着 **hyper / MIUI / 百度 SDK 三套 WebView 体系**，`shouldInterceptRequest` 的返回类型
三家各有一个互不相干的 `WebResourceResponse`：

| 类 | 返回类型 |
|---|---|
| `hyper.webkit.WebViewClient` | `android.webkit.WebResourceResponse` |
| `miui.webkit.WebViewClient` | `com.miui.webkit.WebResourceResponse` |
| `BdSailorWebView$BdWebViewClientProxy` | `com.baidu.searchbox.sailor.variant.WebResourceResponse` |

1.8.0 一律塞 `android.webkit.WebResourceResponse` → 后两条通道当场抛异常，而且这个异常抛在
hook 回调**之外**，回调里的 try/catch 接不住。**修法**：按 `p.method.returnType` 现造响应
（原生对象能用就用，否则反射三参/四参构造器）；**造不出来就放行** —— 宁可漏一条广告，不可崩一次宿主。

**② 拦不住（"编译了 5000 条规则却什么都没拦下"）**

同一段参数解析写的是 `arg is android.webkit.WebResourceRequest`，但只有 hyper 那套恰好实现了
android 接口，MIUI / 百度 SDK 的 `WebResourceRequest` 是平行体系 → 判断恒为 false → 请求直接
`return`。**修法**：一律反射取 `getUrl()` / `isForMainFrame()`，不再依赖任何一家的类型。

**③ 乱拦（`||ads.com^` 会命中 `evilads.com`）**

`||` 是**域名锚**，但 1.8.0 生成的正则没加 `^`，匹配退化成「URL 任意位置出现」。实测：

| URL | 1.8.0 | 1.8.1 |
|---|---|---|
| `https://evilads.com/x` | ❌命中（误杀） | 不命中 |
| `https://evilads.com/ads.js` | ❌命中（误杀） | 不命中 |
| `https://ads.com/x`、`https://sub.ads.com/x` | 命中 | 命中 |

**修法**：`||` 分支加 `^` 锚，匹配点强制落在 host 域名标签边界。

---

## 1.8.0 (versionCode 19) —— 自定义拦截规则：导入 Adblock 语法规则，URL 维度真拦截

**新增能力**：可以导入自己的广告过滤规则（**URL 链接** / **本地文本文件**两种来源），
按域名、URL 路径、关键词、通配、正则匹配，命中即给宿主一个空响应。全流程在模块内完成，
宿主侧零配置，改完几秒内生效、不用重启浏览器。

### hook 落点（宿主 20.27 反汇编核对，不是猜的）

| 事实 | 依据 |
|---|---|
| 宿主 WebView 是 **hyper 内核**（`hyper.webkit.WebView` / `hyper.webkit.WebViewClient`），不是 `android.webkit.*` | `miui/browser/webview/BrowserWebView` 声明了 `setWebViewClient(Lhyper/webkit/WebViewClient;)` 与 `getWebViewClient()` |
| 请求在 Java 侧的**唯一**汇聚点是 `WebViewClient#shouldInterceptRequest`（两个重载） | `hyper/webkit/WebViewClient`：`(WebView,WebResourceRequest)` 默认实现转调 `(WebView,String)`，后者默认返回 null |
| 主浏览页的 client = `com.android.browser.Tab$MainWebViewClient`，它自己就在用 shouldInterceptRequest 做预加载缓存 | classes.dex 反汇编：命中缓存时自造 `WebResourceResponse(mime, "OK", 200, …, FileInputStream)` 返回 |
| `hyper.webkit.WebResourceRequest` 继承 `android.webkit.WebResourceRequest` | 宿主拿 hyper 的 request 实例走 `invoke-interface …, Landroid/webkit/WebResourceRequest;->isForMainFrame()` |

### 三条 hook 路一起走（只 hook 一个类名必然漏）

1. **`miui.browser.webview.BrowserWebView#setWebViewClient` + `hyper.webkit.WebView#setWebViewClient`（after）**
   → 每设置一次 client，就把**那个实例的类**挂上 `hookAllMethods("shouldInterceptRequest")`。覆盖面主力。
2. 按类名直接挂 `com.android.browser.Tab$MainWebViewClient`（它可能在模块注入之前就设好了）。
3. **兜底**挂 `hyper.webkit.WebViewClient` 基类 —— 只 override String 重载的子类会把请求交给基类。

已挂类名进 Set 去重：同一个类被 hook 两次会让同一个请求走两遍判定。

### 判定跑在网络线程，所以拆桶 + 预筛

- 编译产物是**不可变**结构，`@Volatile` 换引用即可；回调里零解析、零正则编译。
- 三类分桶：纯域名 `||ads.com^` → **HashSet 后缀查**（几个标签就是几次哈希）；
  裸字符串 → 小写 `contains`；只有真带 `*`/`^`/`/re/` 的才编正则，且**先用最长字面段预筛**
  （URL 里没有那段字面量就直接跳过整个正则匹配）—— 这是上千条正则也能跑在热路径上的关键。
- 规则库由独立线程每 8 秒轮询一次重编译，**不在** hook 热路径上读文件。

### 规则语法（Adblock Plus 的一个可用子集）

支持：`!` / `#` 注释、`[Adblock Plus 1.1]` 头部、`@@` 例外、`||host^` 域名锚（含子域）、
路径/关键词的 `*` 通配与 `^` 分隔符、`/regex/` 正则、裸子串。

**明确不支持并按类上报条数**（界面上会显示「忽略 N 条元素隐藏、M 条不合规」）：
元素隐藏规则（`##` / `#@#` / `#?#`）—— 本模块是 URL 维度拦截，不碰 DOM（误藏正文的代价远大于漏广告）；
`$domain=` 选项 —— 按域名限定的规则没法在纯 URL 维度安全还原，**整条丢弃**（宁漏勿误杀）。
其余 `$script` / `$image` / `$third-party` 这类选项**剥掉选项本体、保留规则**。

### 护栏（这些规则一旦生效会拦掉半个互联网，必须在导入时就掐掉）

- 单条 > 512 字符丢；正则 > 160 字符丢；含 `)+` / `)*`（ReDoS 特征）丢
- 裸串 < 4 字符且不含 `/` 也不含 `.` 丢（`ad` / `js` / `img` 会误杀一切）
- 通配规则去掉通配符后最长字面段 < 3 丢（`*a*` 等于全匹配）
- 总量上限：单次导入 5000 条 / 域名 6000 / 子串 4000 / 正则 1500，超限丢弃并在日志里报数

### 存储通道：独立 SP + 权限必须重修

规则库落在**独立的** `adrules.xml`，**不塞进** `settings.xml`：宿主读开关走的是
「直读 XML + 1 秒缓存」，背几百 KB 会让每一次开关判断都解析一遍几百 KB 文本。
规则库由 `AdRuleChannel` 按 5 秒 TTL 独立读、独立缓存。

写入后立刻 `PrefsFileAccess.fix`（0660 → o+r）—— 和 1.6.7 是同一个坑，
不修的结果不是报错，而是**「导入了但永远不生效」**。
`tools/verify_static.py` 新增三处文件名一致性校验，把这个静默失效点钉死。

### 整页被拦时给的是说明页，不是白屏

规则集（尤其从网上下载的）很容易过度匹配。整页命中时返回一张说明页，写明**命中的 URL 与规则原文**，
用户能立刻知道该去停用哪个规则集 —— 白屏只会让人以为浏览器坏了。

### 管理界面

设置页 →「规则管理」（普通 `<Preference>` 入口，不是开关）→ `RuleManagerActivity`：

- 从 **URL 导入**（`HttpURLConnection` 下载，15s/20s 超时，512KB 上限）
- 从 **本地文件导入**（SAF `OpenDocument`，零存储权限）
- 按组**启用 / 停用 / 删除**，**查看**规则明细（最多列 300 条）
- 按**来源**去重：同一个 URL / 文件重复导入是**覆盖**，不是堆积

### 开关

`ad_custom_rules`，默认 **开**。默认开 ≠ 默认拦东西：规则库为空时引擎是 no-op，
行为与没装模块完全一致；导入规则后不需要回来再开一次开关。

### 其他改动

- `Hooks` 新增 `hookAll(Class, method, action)`：给「运行时捕获到的实例类型」挂方法。
- `PrefsFileAccess` 改为同时放开 `settings.xml` 与 `adrules.xml`（目录 × 文件名一起枚举）。
- Manifest 新增 `INTERNET` 权限（**只**用于从 URL 拉规则）、`usesCleartextTraffic`、`RuleManagerActivity`。
- `tools/verify_static.py`：① 开关 key 对齐只看 Switch/List 条目（普通入口 `<Preference>` 不参与）
  ② Manifest 声明的 Activity 必须有对应源码 ③ 规则库 SP 名三处一致。

## 1.7.0 (versionCode 18) —— 切换栏真正出现「必应 / Google / Yandex / 百度」，默认项高亮正确，装上即生效

**1.6.9 为什么栏里还是出不来**（三条真因，本次全部修掉）

1. **`searchBoxOrder` 没补**。`SearchEngineDataProvider#getSearchEngines(scene)` 是
   `遍历 searchBoxOrder → searchBox.containsKey(key) 校验`，只往 `searchBox` 里塞、不补
   `searchBoxOrder` = 等于没塞，宿主根本看不到这三个 key。
2. **`EngineTabsManager#buildDefaultFixedOrderList` 有硬编码白名单**：
   `String[]{"onesearch","baidu","douyin","red"}`，非 AI 搜索路径用它排序 → 白名单外的
   bing / google / yandex 在这一步被整批丢弃。
3. **栏内高亮读的不是「当前引擎」**：`EngineTabAdapter#initSelectedState()` 取的是
   `getDefaultSearchEngineNameByScene("browserSearchBox")` ← `mEngineSet.defaultSearchEngine`
   这张 scene→引擎名 的表。1.6.9 只写了 `SearchModuleSettings.setSearchEngineName`，
   所以即使引擎进去了，选中的也未必是默认项。

另外还有一道过滤：`getSearchEngineList` 在 `isCustomSearchEngineDisplay()` 为假时会丢掉
「自定义引擎」——而 bing / yandex 正是走自定义通道的，一并置真。

**本版改动**

| 目标 | 做法 |
|---|---|
| `getSearchEngines`（before） | 读 `searchBoxOrder` 之前先注入：`searchBox[key]` + **`searchBoxOrder += key`** |
| `buildDefaultFixedOrderList`（after） | 从入参（`getAllSearchEngines` 的完整列表）把模块引擎按模块顺序捞回来，排在宿主白名单项之前 |
| `defaultSearchEngine["browserSearchBox"]` | 写入默认引擎 → 栏内高亮 = 默认项 |
| `SearchModuleKVPrefs#isCustomSearchEngineDisplay`（after） | 置真，否则自定义引擎在 `getSearchEngineList` 里被过滤 |
| `getSearchEngines`（after） | 模块引擎排前，宿主自有项（全网 / 抖音 / 用户自建）保持原顺序跟在后面 —— 是**新增**，不是替换 |
| `getSearchUriForQuery` / `getSearchUriForQueryWitchChannel` | **删除**。1.6.8/1.6.9 这两个兜底会把宿主引擎（抖音 / 全网）的请求也改写成 bing，正是「切来切去只有 bing」的元凶；引擎数据注入后宿主自己就能拼对 URL |
| `EngineTabsManager#buildEngineList`（after） | 按 id 去重 —— 简洁首页（`isSimpleHome`）时宿主会把「自定义引擎且非当前引擎」的项再追加一遍，bing / yandex 正是自定义引擎，会重复出两个 |
| `FullSearchActivity#buildSearchUrl`（after） | 保留，但**仅对模块引擎生效**（全屏搜索页读的是服务端 QSB JSON 配置，里面不一定有 bing） |

**默认值变化**

`ui_search_engine` 默认由 **关** 改为 **开**：常用引擎全部内置，装上即用，不需要进模块手动选。
默认引擎仍是 **bing**，可在模块设置页改为 Google / Yandex / 百度。

**预期效果**

- 首页切换栏：**必应 / Google / Yandex / 百度** + 宿主原有项（全网 / 抖音等），点哪个真的用哪个。
- 必应高亮，搜索框文字与图标与实际送出的请求一致；用户在栏里切换后完全尊重用户。
- 图标：Google / 百度用宿主原生专属图标；必应 / Yandex 用宿主自带的通用「自定义引擎」图标。
- 关掉开关即完全恢复宿主原样（含自带的「搜索引擎」设置页）。

## 1.6.9 (versionCode 17) —— 修好首页「搜索引擎切换栏」：注入引擎数据，切换栏接管

**现象**：开 1.6.8 后，首页搜索框下方那排切换栏（原生是「全网 / 百度 / 抖音」）
切来切去都只有 bing；栏里的文字和图标也没跟着换。

**根因（两条，都是 1.6.8 的设计缺陷）**

1. 1.6.8 把 8 个 URL 出口**无条件**换成 bing → 在切换栏点任何一项，出口都被覆盖，所以「只有 bing」。
2. 切换栏走的是另一条链路，1.6.8 完全没碰：

```
EngineTabsManager#buildEngineList
  ← EngineTabsConfig#getAllSearchEngines          ← 按**硬编码白名单**给图标
      ← SearchEngineDataProvider#getSearchEngineList(true,"browserSearchBox")
          ← #getSearchEngines("browserSearchBox") ← searchBoxOrder + searchBox
          ← #getItemTitle(name)                   ← 项文字
```

白名单里只有 baidu / sogou / 神马 / 360 / 抖音 / 小红书 / google / 全网，**没有 bing、yandex**；
名字不在白名单又不是「自定义引擎」→ 直接丢弃。所以 1.6.8 只改名字出口，栏里的项和图标照旧。

**1.6.8 的一处判断是错的，这里更正**：当时认为 `isEngineLoad(name, "browserSearchBox")` 读的
「服务端下发的 scene map」与 `mEngineSet.searchBox` 是**两份数据**，所以不敢注入。实测反汇编：
`getSearchEngineMapByScene("browserSearchBox")` 返回的就是 `processSearchEngineData(mEngineSet.searchBox)`
—— **同一个池子**。往 `searchBox` 塞引擎即可让 `isEngineLoad` / `getSearchEngineContentByScene` /
宿主自己拼 URL 全部自洽，压根不需要替换 URL 出口。

**改动**

| # | 内容 |
|---|---|
| 1 | `SearchEngineFeature` 重写为「注入 + 跟随」：hook `initEngineSet`(after) / `getSearchEngines`(after) 幂等往 `mEngineSet.searchBox` 补 bing / google / yandex（baidu 宿主已有则保留原样），引擎项用 `SearchEnginesEntity$SearchEngine` 无参构造 + setter（`setSearchEngineName/setSearchUrl/setChannelNo/setTitle_zh_CN/setShowIcon`） |
| 2 | hook `isCustomEngine`：bing / yandex → true，走宿主的「自定义引擎」通道，栏里才显示得出来。google / baidu 留在白名单内，继续用宿主原生专属图标；bing / yandex 用宿主自带的通用图标 `ic_search_engine_tab_custom` |
| 3 | hook `getItemTitle` / `getCurrentEngineTitle` / `SearchEngineInfo#getLabel`：显示名统一成中文（必应 / Google / Yandex / 百度） |
| 4 | hook `EngineTabsConfig#getAllSearchEngines`(after)：栏里顺序 = 默认引擎打头，其余按固定次序 |
| 5 | **默认引擎落到宿主状态**：注入完成后调一次 `SearchModuleSettings#setSearchEngineName(默认引擎)`（**仅首次**，进程内只写一次）→ 切换栏高亮、文字、图标与实际请求一致；之后用户在栏里怎么切都尊重用户 |
| 6 | URL 出口降级为**兜底**：仅当宿主当前引擎**不在**模块清单里（旧数据 / 服务端改写）时才替换；当前引擎是模块引擎时一律不干预（`SearchEngineInfo#{getSearchUriForQuery, getSearchUriForQueryWitchChannel}`、`FullSearchActivity#buildSearchUrl`） |
| 7 | `SearchEngineDataProvider#{getSearchUri, getSearchUriForDesktop, getCurrentEngineUrl}` 三个模板出口 hook **删除** —— 注入后宿主自己就对，不再需要 |

**行为**

- 切换栏变成「必应 / Google / Yandex / 百度」（顺序：下拉选中的打头），点哪个真的用哪个。
- 首次生效会把宿主的当前引擎写成下拉选中的那个（默认 bing），所以栏里高亮也是它。
- 宿主自带的「搜索引擎」设置页会同步显示这四个引擎（同一份数据）。

**已知边界 / 风险**

- 注入的是宿主**内存**数据，服务端每 30 分钟刷新会重建 → 由 `getSearchEngines`(after) 每次补齐，不需要重启。
- bing / yandex 无专属图标资源，用宿主的通用「自定义引擎」图标；文字是准确的。
- 服务端若在 `searchengine.json` 里下发同名 key（如已支持 bing），我们会跳过、保留宿主版本。
- 只接管「首页搜索框」这一个场景（`browserSearchBox`）；热榜 / 搜索发现 / widget 各自独立 map，未动。

## 1.6.8 (versionCode 16) —— 新增「默认搜索引擎」：bing / google / yandex / baidu

**需求**：把默认搜索引擎换成 bing，并提供 google、yandex，最后加上百度。

**宿主搜索链路（classes.dex，20.27.1010901 反汇编核对）**

```
模板（服务端 searchengine.json，本地兜底 res/raw/local_search_engine.json，占位符 {searchTerms}）
  → SearchEngineDataProvider.mEngineSet.searchBox[引擎名].searchUrl
  → SearchEngineInfo.mSearchEngineData      ← SearchEngineDataProvider#getSearchEngineContentByScene
  → SearchEngineInfo.searchUri() = mSearchEngineData[3]
  → SearchEngineInfo#getFormattedUri(): replaceAll("{searchTerms}", URLEncoder.encode(query,"UTF-8"))
```

调用方：`BrowserActivity$2#composeSearchUrl`（地址栏回车）、`ReloadSearchAction#performSearch`（页内搜索）
都经 `OpenSearchSearchEngine#getSearchUriForQuery` → `SearchEngineInfo#getSearchUriForQuery`；
`FullSearchActivity#buildSearchUrl` 自己读 QSB 配置拼 URL，不走这条。

**为什么改「出口」而不是改引擎数据**（⚠ **1.6.9 实测更正：这段判断是错的，保留作教训**）

- ~~`isEngineLoad(name, scene)` 判的是**服务端下发的 scene map**；`mEngineSet.searchBox` 是另一份。~~
  → 实测：`getSearchEngineMapByScene("browserSearchBox")` = `processSearchEngineData(mEngineSet.searchBox)`，
  **同一个池子**。1.6.9 改为直接注入 `searchBox`，此顾虑不成立。
- ~~要让 scene map 里有 bing，得造 `SearchEngineItem`（构造函数 15 个参数）。~~
  → 实测：`SearchEnginesEntity$SearchEngine` 有无参构造 + 完整 setter，构造极简单。
- 代价：本版把出口无条件换成目标引擎，导致**首页切换栏失效**（切来切去只有 bing）——
  1.6.9 已修（改为注入 + 跟随）。

所以本版**不动宿主任何数据**，只替换「URL 出口 + 显示名出口」的返回值。宿主内部状态保持自洽。

**改动**

| # | 内容 |
|---|---|
| 1 | 新增 `features/SearchEngineFeature.kt`（key `ui_search_engine`）：hook 8 个出口 —— `SearchEngineInfo#{getSearchUriForQuery, getSearchUriForQueryWitchChannel, getLabel}`、`SearchEngineDataProvider#{getSearchUri, getSearchUriForDesktop, getCurrentEngineTitle, getCurrentEngineUrl}`、`FullSearchActivity#buildSearchUrl` |
| 2 | `SearchEngines`（同文件）内置 4 个引擎模板，占位符沿用宿主的 `{searchTerms}`：bing 用宿主自带 define（去掉写死的 `cvid`）、baidu 保留原生渠道号 `from=1012852q` |
| 3 | 设置页「界面精简」组新增开关 + 引擎下拉（`ui_search_engine` / `ui_search_engine_target`，默认 **关**、选中 **bing**） |

**已知边界**

- 宿主自己的「搜索引擎」设置页仍显示原引擎被选中 —— 本模块开关优先。
- 只切搜索请求，不切宿主内置的搜索建议（sug）接口。
- google / yandex 需要设备本身可访问。

## 1.6.7 (versionCode 15) —— 真正修好「解锁隐藏设置项」：开关文件权限（0660）在模块进程侧放开

**根因（真机日志定案，1.6.6 的诊断一次命中）**

```
【诊断】/data/misc/apexdata/<uuid>/prefs/com.hupan.hookbrowser/settings.xml 存在=true 字节=647 读取=失败
【诊断】500ms 后 XSharedPreferences 读数=[]
```

文件在、内容也在（647 字节），但宿主进程 `open` 被拒 → **other 没有读权限**。
原因：Android 的 `SharedPreferencesImpl` 每次落盘都会把文件权限重置为 **0660**；
Manifest 里的 `xposedsharedprefs` 只保证文件落在「别的 app 进得来」的目录，**不保证文件本身可读**。
于是宿主永远读不到开关 → 全部走默认值 → 默认 true 的（广告类）看起来「正常」，
默认 false 的（解锁隐藏项 / 调试模式 / 安全检测）**永远开不起来**。与那条 `isVisible` hook 无关，
原版 base.apk 之所以能显示隐藏项，是因为它**不看开关**、无条件 `setResult(true)`。

**修法**

| # | 改动 | 说明 |
|---|---|---|
| 1 | 新增 `PrefsFileAccess`（**模块进程**调用） | 反射 `SharedPreferencesImpl.mFile` + 已知根目录 + 枚举三层，把所有候选文件 `chmod o+r`，并逐级放行父目录的 `x`/`r`。chmod 只能由 owner 做 —— 所以必须在模块进程，在宿主进程调 `makeWorldReadable()` 是无效的 |
| 2 | 设置页 `onResume` 自动修一次 | 打开模块设置页就修，顺带把权限串显示在状态栏（`rw-rw-r--` 一眼可见） |
| 3 | SP 变更后延迟 400ms 再修一次 | **写入会把权限重置回 0660**，不重修就会「改一次开关又失效」 |
| 4 | 宿主侧诊断打细 | 候选文件打印 `模式=0660`（`Os.stat` 取权限位）+ `读取=失败 <异常类>:<message>`。**660/600 = 权限问题；664/666 仍失败 = SELinux，需要换通道** |

**使用**：装好后**打开一次模块设置页**（状态栏应显示 `开关文件权限：rw-rw-r--（已放开，宿主进程读得到）`），
再打开「解锁隐藏设置项」（约 1 秒后宿主重读生效）。宿主日志里 `生效来源=` 应从「无（全部走默认值）」
变成那串 apexdata 路径，`默认关的开关现值` 里 `misc_unlock_pref=true`。

## 1.6.6 (versionCode 14) —— 空壳塌缩（残留的「查看更多」/细长空白）+ 开关改为直读 XML

### ① 卡片藏干净了，残留的空壳也一起塌掉

你实测：卡片不闪了，但**偶尔会剩一行小字「查看更多」，或者一条细长空白**。
那是被藏卡片外面的空壳 —— `ul.card__bd` / `div.card` / `div.topclick-wrap` 的 padding、边框，
以及挂在 `div.card` 里的那行「查看更多」，卡片一没就露出来了。

新增 `collapse()`：容器内**至少有一张 `li.top-click` 且全部处于「将被隐藏」状态**
（已有 `data-hb-hidden`、命中广告标、或命中安装按钮）→ 塌缩该容器；
容器里一旦重新出现正常卡片 → **立刻撤销（复活）**，联想词不会跟着消失。

三道边界：① 只认 `ul.card__bd` / `.card-list` / `.topclick-wrap` / class 含 `card` 的中间层；
② 上溯 ≤3 层，遇 `html`/`body`/`#app`/`.sug-search` 停手；③ **容器内必须有卡**才塌缩
（否则列表还没渲染就会被整层藏掉）。返回串新增 `fold`（塌缩容器数）与
`more`（「查看更多」类入口的路径 + 最终可见性 `v=0/1`），一行日志就能判断生效没生效。

### ② 「解锁隐藏设置项」无效 —— 根因是宿主读不到模块的 SP（不是那条 hook）

1.6.5 的链路自检一次定案：

```
【诊断】开关文件 /data/misc/apexdata/<uuid>/prefs/com.hupan.hookbrowser/settings.xml 存在=true 字节=647
【诊断】文件里的开关：[]                     ← 文件有 647 字节，XSharedPreferences 却读不出 key
【诊断】默认关的开关现值：misc_unlock_pref=false
【诊断】采样满 12 个：共评估 12 个 Preference，其中 2 个宿主原本判不可见   ← 宿主确实在用 isVisible 藏东西
```

即 **所有开关都在回退默认值**：默认 true 的（广告类）照常生效、看起来「正常」，
默认 false 的（本项 / `misc_debug` / `misc_security`）**永远开不起来** —— 你在设置页打开也没用。

改成**宿主侧自己扫候选路径 + 自己解析 XML**（`Config.loadFromFile()`，同步、不依赖框架的
异步加载时机），`XSharedPreferences` 只作兜底。路径候选覆盖 `/data/user_de/0/`、`/data/data/`、
以及 LSPosed 重定向后的 `/data/misc/*/*/prefs/<pkg>/settings.xml`。
自检打印每个候选的「存在 / 字节 / 读取结果 / 解出哪些 key」，外加一行
`500ms 后 XSharedPreferences 读数=` 作对照 —— 下次日志能直接分清「文件读不到」和「框架加载慢」。

### 验证

- `tools/test_js_filter.js` 新增**场景 E**：ul 内全是广告卡 → 断言 `fold≥1`、
  `ul`/`div.card`/`div.topclick-wrap` 三层都塌缩、「查看更多」随父容器不可见（`more` 里 `v=0`）、
  `body`/`#app`/`.sug-search` 一个都不许动、**插入正常卡后塌缩立刻撤销**（`fold=0`、容器恢复、
  `data-hb-empty` 清掉）、反复执行不抖动不级联 → EXIT=0
- 反向回归：把当前 JS patch 回「不塌缩 + CSS 少一条规则」再跑同套断言 → **EXIT=1**
- `tools/verify_static.py` → 全部通过；抠出的 JS `node --check` 语法 OK
- SP XML 解析正则用 Python 等价实现跑过样例（boolean / string / int 三类）

## 1.6.5 (versionCode 13) —— 消灭「一闪而过」+ 把「解锁隐藏项没效果」的成因分干净

### ① 搜索栏广告一闪而过 → 改成「首次绘制前就隐藏」

20:48 会话日志把时序钉死了：

```
20:48:37.396  sugCardApi 请求发出
20:48:38.629  卡片图片开始下载           ← 卡片已经渲染上屏，用户此时看得见
20:48:38.651  第一次 hidden=2            ← 卡片可见 ~1.25s 才被藏
20:48:39.182  btn=1（补掉第三张）
```

两个原因叠加：注入只发 3 次（0/500/1600ms），且 `MutationObserver` 回调里还压了
`setTimeout(150ms)` 防抖。**卡片必然先上屏**。

修法两条：

1. **CSS 规则前置**（1.6.5 新增 `installCss()`）：注入时往页面塞一条
   `li.top-click:has(.ads-tag){display:none!important}`。规则一进 DOM 就同帧生效，
   **之后所有渲染出来的卡片在首次绘制前就被挡掉，不经过任何 JS 回调** → 不再闪。
   只放**结构确定**的选择器：`.ads-tag` / `[class*="ads-tag"]` / `[class*="ad-tag"]`（真机确认广告卡独有，零误杀），
   外加按命名规律猜的 `top-click__btn` / `top-click__install` / `top-click__download`
   —— 猜中顺带把「无广告标但有安装按钮」那张也做到零闪，猜不中等于没写，不会误杀。
   用 `CSS.supports('selector(li:has(span))')` 检测 `:has()`（Chromium 105+）；
   不支持时整条规则自动失效，退化成纯 JS 路径，不报错。
2. **observer 回调同步化**：去掉 150ms 防抖。`MutationObserver` 回调跑在 microtask，
   浏览器在**本帧绘制前**清空 microtask 队列，所以在回调里同步改 style 能赶在首次绘制之前生效。
3. 注入次数 `0/500/1600ms` → `0/120/320/700/1400/2600ms`（前密后疏），并在
   `initSugWebView` 之后额外试注一次（页面还没 loadUrl，多半落空，但一旦成立就是最早时机）。

返回串新增 `css`（CSS 是否注入成功）与 `ob`（observer 是否注册）。
回归测试加**场景 D**：断言 `<style id="hb-css">` 真的插进了 DOM、规则里有 `:has()` 和 `!important`、
**observer 回调返回时新增卡片已经是 `display:none`**（这条直接钉死「不许再 debounce」）、
同批插入的正常卡不被误杀、以及「不支持 `:has()` 时不许崩且 JS 兜底仍生效」。

### ② 「解锁隐藏项没起作用」→ 日志分三步定位

先给结论：**20:38 与 20:48 两次会话的日志里，这个开关都是「关」**，且没有任何读取失败记录 ——
即 hook 正常挂载、`isVisible` 也确实被宿主调用了，只是模块开关没打开。
但 1.6.3 的诊断只打一次、只报值，**没法区分「你没开」和「你开了但那次日志是改之前跑的」**，这次补齐：

- `Config.attach()` 后加 SP 自检：打印开关文件路径 / 是否存在 / 字节数，以及**文件里到底有哪些 key**，
  再并排打印三个默认 false 的开关现值。**默认 true 的开关哪怕一个字节都没读到也「看起来正常」**，
  只有默认 false 的才暴露「SP 读不到」这个问题。
- `UnlockPrefFeature` 从 before hook 改成 **after hook**：先让宿主算出它自己的答案，再翻成 true。
  于是能拿到关键读数 —— **宿主原本判它可见还是不可见**。
- 开关值**变化时重打**日志（底层 SP 有 1s 缓存，改完约 1 秒生效，不用重启宿主）。
- 采样宿主实际评估的 `Preference#getKey()`（前 12 个），并汇总
  「共评估 N 个、其中 M 个宿主原本判不可见」。
  **`M=0` 就是决定性结论**：宿主没在用 `isVisible` 隐藏任何东西 → 你看不到的项不是这条路径藏起来的，
  开关开不开都一样，得换 hook 点；反之 `M>0` 且开关已开却仍看不到，就是宿主另有判据。

## 1.6.4 (versionCode 12) —— 补上「没有广告标、但带安装按钮」的推荐卡

1.6.3 的 `scout` 一次就把问题钉死了，真机读数（`modules_2026-09-18T20_38_36`，搜「a」）：

```
轮次 3   n=189 marks=1 hidden=1
scout: LI m=0 b=1 "Cellular-Z小工具应用商店版"      ← 没被藏
       LI m=1 b=1 "UC浏览器极速版-领现金实用工具应用"  ← 藏了
       LI m=0 b=0 "侧妃难当卿新小说|已完结阅读"        ← 正常联想项

第二次搜索 n=190 marks=2 hidden=2
scout: LI m=0 b=1 "安兔兔评测小工具应用商店版本号:11"  ← 没被藏
       LI m=1 b=1 "甘甘云手机-云端在线虚拟手机实用工具"  ← 藏了
       LI m=1 b=1 "手心扫描王实用工具应用商店版本号:1"   ← 藏了
```

结论：页面上稳定 **3 张推荐卡 / 2 个 ads-tag**。宿主自己那类「应用推荐卡」前端**不打广告标**，
所以只按 `ads-tag` 找永远会漏一张 —— 就是用户看到「三条变一条」的那条。

修复：`JS_FILTER` 增加**判据二 —— 卡里有真实安装按钮**（只作用于 `li.top-click`，仍走
1.6.2 的全套护栏：根容器/列表容器黑名单、`data-hb-hidden` 幂等、视口 60% 高度上限）：

| 级别 | 条件 | 说明 |
|---|---|---|
| ① | `BUTTON` 标签或 class 含 `btn/button/install/download` + 文案在按钮词表 | 常规按钮结构 |
| ② | 元素自身文本恰为「安装 / 立即下载 / 去下载 …」等强按钮文案 | 按钮没 class 时兜底 |
| ③ | **排除**「整卡文本 == 该词」 | 否则搜「安装」时那条**联想词本身**会被误杀 |

`hits` 之外新增 `bhits`（按按钮命中的卡片路径）与 `btn`（按钮卡隐藏条数），一行日志即可分辨
「隐藏条数」是来自广告标还是按钮。

回归：`tools/test_js_filter.js` 新增场景 C（无 ads-tag + 有按钮卡），并把「整卡文本恰为『安装』
的纯词联想项」作为常驻负例写进所有场景。**反向回归已验证**：拿 1.6.3 那份 JS 跑同一套断言必
退出码 1（漏掉按钮卡）。

**副作用上限不变**：只写 `display:none`，不删 DOM；判据找不到就一条不动。

## 1.6.3 (versionCode 11) —— 诊断版：定位「剩下一张广告卡」与「解锁隐藏项没生效」

只加日志，**不改任何隐藏行为**（1.6.2 的定位规则与护栏原样保留）。一次运行可同时定位两件事。

### ① 搜索栏还剩一张广告卡

1.6.2 上线后实测：广告由三条变一条。从 1.6.1 的注入回传看，页面上稳定存在 **2 个**广告标记元素
（那条日志的 `hits` 数组有 2 个元素），推断是「有标记的两张已被藏掉，剩下一张**没有广告标记**」。

为一次看清那块 DOM，`JS_FILTER` 的返回串新增 `scout`（最多 4 条），摘出 top-click 区域里
每个卡片项的摘要：

```json
"scout":[
  "LI[top-click.debug.top-click_square] m=1 btn=0 \"广告 安兔兔评测\"",
  "LI[top-click.debug.top-click_square] m=1 btn=1 \"广告 甘甘云手机 安装\"",
  "LI[top-click.debug.top-click_square] m=0 btn=1 \"豌豆加速 安装\"",
  "LI[top-click.debug.top-click_square] m=0 btn=0 \"百度一下\""
]
```

`m=1` 表示这个卡片项里有广告标记，`btn=1` 表示文本里含「安装/下载/立即」。
据此可判断剩下的那张是哪种情况：

| 观察 | 结论 | 下一步 |
|---|---|---|
| 存在 `m=0 btn=1` 的项 | 那是**没有广告标的应用推荐卡**，标记判据天然抓不到 | 按结构隐藏（`li.top-click` 内带安装按钮的卡），需先确认不会误伤 `m=0 btn=0` 的联想项 |
| 剩余项也有 `m=1` | 有标记但没藏住 → 定位或护栏把它挡了 | 看同一行的 `hidden` 与 `hits`，收紧护栏 |

### ② 「解锁隐藏设置项」测试无效（原版可生效）

静态核查结论：hook 目标（`androidx.preference.Preference#isVisible`，宿主 classes5.dex 确实存在）、
极性（`before` + `result=true`）、开关四层 key、设置页保存逻辑**都没有问题**；
与原版唯一差异是 —— 原版**装上即生效**，本工程按「保守默认值」原则把它做成
`misc_unlock_pref` 且**默认关闭**。

所以 1.6.3 给这条 hook 加了首帧诊断（设置页里每个条目都会调 `isVisible`，只打一次）：

| 日志（TAG `HookBrowser`） | 结论 |
|---|---|
| 完全没有 `【诊断】宿主在读 Preference#isVisible` | 宿主这轮没走这个方法 → 问题在宿主侧判据，与开关无关 |
| `…：开关=关（保持宿主原样…）` | hook 在跑，模块开关是关的 → **去模块设置里打开「解锁隐藏设置项」** |
| `…：开关=开（已强制可见…）` | hook 与开关都生效 → 还看不到隐藏项就是宿主用了别的判据，需要再挖 |

> 也提醒一句：**卸载重装模块会清掉 `settings` SP**，所有开关回到默认值
> （`misc_unlock_pref` 又变回关）。

### 验证

`tools/verify_static.py` 退出码 0；`tools/test_js_filter.js` 退出码 0
（新增的 `scout` 字段已纳入回传，隐藏行为与断言均无变化）。

## 1.6.2 (versionCode 10) —— 修 1.6.1 的级联事故：广告没了、搜索联想也没了

### 现象与根因

1.6.1 真机读数（用户反馈）：**搜索栏广告没了 ✓，但搜索联想也没了 ✗**。

日志里的 `【注入】` 回传直接给出元凶：

```
{"hidden":1,"hits":["…SPAN.ads-tag"],"n":126}                                  ← 第一轮只藏了小标
{"hidden":2,"hits":["…UL.card__bd…"],"n":126}                                  ← 第二轮藏了列表体
{"hidden":2,"hits":["HTML>BODY>DIV#app.flex","HTML>BODY>DIV#app.flex"],"n":126} ← 第三轮把整页藏了
```

旧 `card()` 的判据是「从广告标记往上，找**最近一个高度 ≥40px 的祖先**」：

1. 第一轮藏了祖先 → **该祖先高度归零**；
2. `MutationObserver` 下一轮再跑，从标记往上**再爬一层**（因为原祖先高度已为 0 不满足条件）；
3. 逐轮上爬：`.top-click__info` → `a.top-click__sug` → `li.top-click` → `ul.card__bd`
   → `.card.debug` → `#app.flex` → **整页 `display:none`**，联想词条与广告一起消失。

即「以高度为判据 + 反复执行」= 必然级联。

### 修法（`JS_FILTER` 重写定位规则）

| 环节 | 1.6.1（旧） | 1.6.2（新） |
|---|---|---|
| 找广告标记 | 只看自身文本是否等于「广告」 | 文本判据 **+** class 判据（`ads-tag` / `ad-tag` / `advert`） |
| 定位卡片 | 从标记往上找首个 `height>=40` 的祖先 | `closest('a.top-click__sug')` → 外层 `li.top-click`（**按结构类名**） |
| 兜底 | 无 | 上溯最多 4 层，遇根容器/列表容器即停 |
| 护栏 | 无 | ① 绝不隐藏 `html`/`body`/`#app`；② 不隐藏列表容器（`card-list`/`card__bd`/`topclick-wrap`/`sug-search`）；③ 高度 > 视口 60% 的块不动；④ `data-hb-hidden` 幂等标记，处理过的不再碰 |
| 定位失败 | 退化成把标记自身或误伤祖先隐藏 | **一条都不动**（宁漏勿误） |

日志返回值多一个 `marks`（命中的广告标记数），便于判断是「没标记」还是「标记找不到卡片」。

### 验证（无 JDK / 无真机）

- `tools/test_js_filter.js` 重写：DOM mock 改成**日志里 real 的 `sug.browser.miui.com` 结构**
  （`#app > .sug-search > … > ul.card__bd > li.top-click > a.top-click__sug > … > span.ads-tag`），
  mock 的高度计算改成「祖先隐藏 → 子不可见；子全隐藏 → 父塌缩」，**能真的复现级联**。
  新增断言：广告卡被隐藏 / **同结构无标记的正常联想项不被误藏** / 容器一个都不许动 /
  **连跑 5 轮 `apply()` 仍不许级联** / 无广告时 `hidden=0`。
- 反向回归：把测试指向 1.6.1 的旧 JS（`HB_KT=<file> node tools/test_js_filter.js`）
  → **退出码 1**，准确报出「重复执行后容器 ul 被隐藏（级联回归）」。测试不是空跑。
- `tools/verify_static.py`：退出码 0。

## 1.6.1 (versionCode 9) —— H5 定位坐实，改成往网页里注入过滤脚本

### 1.6.0 诊断版带回来的读数（决定性）

```
【诊断】sugPageUse=2                          → isNativeSugPage() 为假，下拉不是原生
【诊断】sugUrl=https://sug.browser.miui.com/  → 远端 H5
【诊断】SearchSugManager.querySug()
【诊断】queryKeyword -> {"query":"a", …, "isSearchCard":false, …}
【诊断】initRecentAppList: list=0 ad=0 optional=0   ← 应用建议链路整条是空的
```

`BaseSuggestionView#onUpdate`、`SearchSuggestionManager#querySuggest` **一次都没被调用**。
结论定案：**那三张卡片是 `sug.browser.miui.com` 这个远端页面自己渲染的**，
Java 侧没有任何列表持有它 —— ①~④ 那几条 hook 一个都拦不住（都无副作用，保留）。

### 本版做法：复用宿主自己的 JS 通道

反汇编 `com.android.browser.suggestion.SearchSugManager`（classes.dex）找到现成通道：

```
.field  mWebView:Lmiui/browser/webview/BrowserWebView;                     ← private instance
.method evaluateSugJS(String js) { mWebView.evaluateJavascript(js, null); }  ← 宿主自己就在注入 JS
```

于是：

1. `initSugWebView` 之后反射取出 `mWebView` 存档（字段名取不到就在继承链上按类型兜底扫）；
2. 每次 `BrowserWebView#queryKeyword` / `SearchSugManager#querySug` 之后，
   在主线程分 **0 / 500 / 1600ms** 三次向页面注入 `JS_FILTER`；
3. 脚本给页面挂 `MutationObserver`，把「自带『广告』小字标的元素」的**最近一个高度 ≥40px 的祖先**
   `display:none`（**只隐藏、不删 DOM**），后续异步渲染的卡片同样处理；
4. 脚本返回值（隐藏条数 / 命中路径 / 节点总数 / 页面 href）用动态代理实现 `ValueCallback`
   回传到日志，前缀 `【注入】` —— 用来验证选择器是否找对。

### 安全边界

- 只隐藏、不删除、不改宿主数据；找不到「广告」字样就一条不动 → 最坏等于没生效；
- 只对 `SearchSugManager` 那个 WebView 生效（`p.thisObject !== sugWebView` 直接跳过），不碰正常网页；
- 脚本幂等，重复注入无累积；出问题刷新页面即恢复原状。

### 新增诊断（用于找数据接口）

`sug 页面里所有请求的 URL` 会被打印（`【诊断】H5 请求 <url> → null/自造响应`，去重、封顶 40 条）。
如果 DOM 方案效果不理想，下一步就按这些 URL 改成在 `shouldInterceptRequest` 里直接改响应体。

### 判读日志

| 日志（TAG `HookBrowser`） | 含义 |
|---|---|
| `已捕获搜索建议 WebView（…）` | 注入通道拿到了 |
| `【注入】{"hidden":N,"hits":[…]}` | `N>0` 说明隐藏生效；`hits` 是卡片选择器路径 |
| `【注入】{"hidden":0,"hits":[]}` | 页面上没找到「广告」字样 → 把 `【注入】…n=` 的节点数发来，下一步换成按接口过滤 |
| `未找到 WebView#evaluateJavascript` | WebView 类型不是预期，改用其他注入方式 |
| `【诊断】H5 请求 …` | 页面请求清单，用于数据层方案 |

## 1.6.0 (versionCode 8) —— 诊断版：只加日志，不改行为

### 为什么要出这一版

你实测**原版 base.apk 也拦不住**搜索栏那三张带「安装」按钮的卡片。这条直接否掉了 1.5.2 的前提
（「原版有可用的搜索拦截点」），所以回宿主 20.27 把搜索链路整条重查了一遍，结论是：

> **那些卡片不在任何 Java 侧列表里。** 模块层没有可拦的 Java hook 点。

两条排查路径（细节与命令见 `docs/搜索栏广告-根因复核.md`）：

1. **原生卡片 `app_recommend` = `RecentAppViewImpl`**，但 `RecentAppViewHolder#bindData` 只渲染
   `getApplicationInfo(pkg, 8192)` 的图标 + `getAppName()`，布局 `res/layout/item_recent_app.xml`
   只有 `item_recent_app_icon / _name / _delete` 三个 id —— **没有安装按钮**，不是截图那三张卡。
2. **搜索框下拉是 WebView（H5）**：`SearchSugManager#initViews` 建 WebView 再载
   `SearchModuleKVPrefs#getSugUrl()`；每次输入只往网页塞
   `{query, searchid, isSearchCard, secondSearchEnable}`；
   `SearchSuggestionManager#isNativeSugPage()` 要求 `getSugPageUse()==1`，而该方法的兜底值是 **2**；
   `SearchSugManager$initSugWebView$1$1#shouldInterceptRequest` **只拦 QSB 图标**，不拦数据 ——
   卡片内容由远端页面自己拉、自己渲染。

### 顺带更正 1.5.2 的两条错误判断

- **`SugCardData#a` 不是广告开关。** 反汇编 `lambda$updateSugCardData$0()`，它只写 4 个 KvPrefs key：
  `pref_show_sug_switch_view`(display) / `pref_sug_expid` / `pref_second_search_sug` /
  `pref_show_sug`（**只在 `display==true` 时才写成 false**）。且 `pref_show_sug` 的唯一写入方
  `KvPrefs.Qb(Z)` 只会写 false → `KvPrefs.g6()` 恒 false → 它作为 `isSearchCard` 传给 H5 后恒为
  false，**卡片照样出现**。所以这条短路拦不住广告（好在也无副作用，先留着）。
- **`RecentAppManager` 展示层兜底是无效的。** 全部 LSPosed 日志里**从未出现**
  `已从应用建议列表移除 N 条广告`（多轮真机、8 个日志文件），说明这条链里没有 `isAd()` 为真的项 ——
  卡片不走这条链。`HotSearchManager#getHotSearchAdList` 同理。

### 本版做了什么

**只加日志，不改任何行为**（没有新增开关，诊断跟着 `ad_search_sug` 走，默认开）。每类只打一次，
前缀 `【诊断】`。装完强停浏览器、点一次搜索框，然后看 LSPosed 日志（TAG `HookBrowser`）：

| 日志 | 说明 |
|---|---|
| `【诊断】sugPageUse=..` | `1` = 原生下拉；其他 = WebView |
| `【诊断】sugUrl=..` | 下拉网页地址，能直接看出是不是远端 H5 |
| `【诊断】queryKeyword -> {..}` | 宿主正在把 `isSearchCard` 等塞给网页 → **H5 路径坐实** |
| `【诊断】SearchSugManager.querySug(..)` | 新实现（WebView 版）在跑 |
| `【诊断】SearchSuggestionManager.querySuggest(..)` | 旧实现（原生版）在跑 |
| `【诊断】BaseSuggestionView#onUpdate()` | 原生建议视图真被刷新了 → 卡片可能出在原生层 |
| `【诊断】initRecentAppList: list=.. ad=.. optional=..` | 应用建议链路跑没跑、里面有没有广告项 |

**判读**：`queryKeyword` 有日志而 `onUpdate` 没有 → 卡片在远端 H5 里，Java hook 到此为止，
下一步只能是给该 WebView 注入 JS/CSS（或放弃）；反之回原生层继续挖。

## 1.5.2 (versionCode 7)

搜索广告的真正拦截点找到了 —— **原版 base.apk 就干这一条，而且是实测生效的**。
上一版（1.5.1）把展示层 `RecentAppManager` 过滤当主拦点，**没命中**；主拦点其实是
`SugCardData#a()`。

### 关键发现：base.apk 的搜索广告 hook 一直在，只是我认错了

把 base.apk 的全量 hook 调用点重新做了一次无遗漏的线性仿真（这次处理了「明文方法名恰好
长得像 base64」的干扰），base.apk 的 hook 目标一共 11 个类，**其中与搜索有关的只有一条**：

```
com.android.browser.quicksearchbox.data.SugCardData#a        ← 无参 static void
```

回调实现（`Lxposed$100000017$100000007#beforeHookedMethod`）：

```
const/4 v0, #0
setResult(v0)          // = setResult(null)，before 阶段短路，方法体不执行
```

而宿主 20.27 的 `SugCardData` **确实有 `static V a()`** —— 这条 hook 是完全有效的。
之前几版一直在 `SugCardData#requestGameRecommend` 上打转，那个方法在宿主里根本不存在，
所以从来没生效过。

### 主拦点原理（宿主 classes.dex 反汇编）

```java
static final String SERVER_URL = <host> + "qsb/config/browser";

static void a() {                          // ← 拦截点
    lambda$updateSugCardData$0();          //   同步请求服务端配置
}
static void updateSugCardData() {          // 唯一入口，切后台线程执行
    Le/e;->y(new Lcom/android/browser/quicksearchbox/data/g;());
}
```

`lambda$updateSugCardData$0()` 把服务端下发的配置写进 `miui.browser.util.prefs.KvPrefs`：
`KvPrefs.Rb(display)`（搜索推荐卡片显示开关）、`KvPrefs.Pb(expId)`、
`KvPrefs.vb(queryRecommend.val != "0")`、`h6()` 为 false 时 `KvPrefs.Qb(false)`。

**卡片出不出，是服务端通过这个接口下发的。** 短路 `a()` = 宿主永远拿不到 `display=true`，
KvPrefs 保持本地默认（关），卡片不出现。

### 本版改动（`ad_search_sug` 三层）

1. **① 主拦（新增）**：`SugCardData#a` before → `setResult(null)`，与原版 base.apk 等价。
   日志会打 `已短路 ...SugCardData#a（服务端搜索推荐配置不再下发）`。
2. **②③ 展示层兜底（1.5.1 保留）**：`RecentAppManager#initRecentAppList` / `#getRecentAppList`
   的 `isAd()` 过滤。
   > 保留原因：`a()` 短路只阻止**再次刷新**，若 `KvPrefs` 里 `display` 已经被写成了 `true`
   > （模块生效前落过盘），展示层这道就能兜住。只删 `isAd()` 为真的项，对正常应用零影响。
3. **④ `HotSearchManager#getHotSearchAdList()`** 空表兜底（不变）。

### 文案
- `pref_ad_search_sug_sum` 改为按真实机制描述。

## 1.5.1 (versionCode 6)

按真机截图定位（搜索框下拉里出现「安兔兔评测 / 甘甘云手机 / 豌豆加速」三张带「安装」按钮的
卡片）重做搜索广告拦截。**1.5.0 那三层里有两层打偏了**，本版全部更正。

### 更正：1.5.0 的搜索拦截方案作废
- ❌ `SearchBasicVersionData#getAdParem()` —— 实测它**只返回两个「个性化」参数**
  （`isOpenPersonalizedRec` ← `SearchModuleSettings.isPersonalizedCustomization()`、
  `isPersonalizedAdEnabled` ← `isPersonalizedAdEnabled()`），**不含 `isAdvertisingEnabled`**。
  1.5.0 把整表改写成 `false`，既拦不住广告，又篡改了宿主个性化设置的语义。**已删除该 hook。**
- ❌ `ne.y` 的 `b` / `e` / `h` —— 实测这三个方法是**设备公共参数注入**
  （udid / oaid / androidId / fakeOaid / vaid / demei / rg / hl / nt / snt / dm / di / cv / mv /
  osVersionName / vr / cn / dp …），`b(Map)` 也只是 `c(Map, false)` 的委托，
  **完全不通广告参数**。**已删除该 hook。**
- ✅ `HotSearchManager#getHotSearchAdList()` 保留（空表兜底，本来就无害）。

### 新增：真正命中的拦截（`ad_search_sug` 重写）
那三张卡片走的是「应用建议」链路，出口在 `RecentAppManager`：

```
http://qsb.browser.miui.com/qsb/getAppSuggest
  → RecentAppVersionData#updateRecentAppData()   落盘 JSON
  → RecentAppManager#initNetworkList()           解析进 mNetworkLists
  → RecentAppManager#initRecentAppList()         ★ 分流 + 固定插位
  → RecentAppManager#getRecentAppList()          UI 取数（上限 10 条）
```

`initRecentAppList()` 的分段（反汇编实测）：先用 `RecentApp#isAd()` 把广告应用从
`mOptionalAppList` 摘进 `mRecentAdAppList`，**再把后者前两项插回 `mOptionalAppList`
的第 1、第 4 位**（这就是固定广告位），最后取满 10 条填进 `mRecentAppList`。

`RecentApp#isAd()` 的判定：`ads != null && !TextUtils.isEmpty(ads.getExt())`
—— 截图里卡片上那行「广告」字样就是 `ads.ext`。

拦法（两处，都在展示层）：
1. `RecentAppManager#initRecentAppList()` **after** → 清空 `mRecentAdAppList`，
   并把 `isAd()` 为真的项从 `mRecentAppList` 里移除。
2. `RecentAppManager#getRecentAppList()` **after** → 返回前再过滤一遍（UI 取数的公开出口）。

**刻意不在请求层动手**：`getAppSuggest` 的返回值会落盘缓存，拦住请求不等于拦住展示；
展示层一处就够，不必去赌请求链路上的副作用。

### 工程
- `Hooks` 新增 `hookAfter()`（之前只有 before 回调）与 `field()` / `call()` 两个反射辅助，
  全部失败只记日志、不抛异常。

## 1.5.0 (versionCode 5)

> ⚠ 本版「搜索广告三层拦截」的第 1、2 层经 1.5.1 复核后确认是打偏的（见 1.5.1 开头），
> 下面这段保留原文以记录演进过程。

按**真机宿主 APK**（小米浏览器 20.27.1010901，`com.android.browser`，versionCode 202710100，
245 MB / 33 个 dex）逐条核对 hook 目标后的版本。上一版关于「搜索推荐广告」的判断是错的，本版更正。

### 修正（重要，推翻上一版的结论）
- **base.apk 那条 hook 不是死代码**。上一版判定「类名解出 `CommonDownloadDialogImpl`、
  方法名解出 `requestGameRecommend`，两者不同类 → 死代码」——实测宿主后确认**这个组合完全正确**：
  `requestGameRecommend()` 就声明在 `com.android.browser.download.CommonDownloadDialogImpl`
  （classes7.dex，无参、返回 void，同类的 `mGameRecommendCard` / `mGameRecommendList` 字段就是
  弹窗里的游戏推荐卡片）。它的真实语义是**下载弹窗里的游戏推荐**，与搜索无关。
  已改挂回原类，并归到「下载弹窗」开关下。
- 上一版把搜索广告改挂到 `SugCardData#requestGameRecommend` —— 那是**死 hook**：
  宿主 `SugCardData` 一共只有 5 个方法（`<clinit>` / `<init>` / `a` / `lambda$updateSugCardData$0` /
  `updateSugCardData`），根本没有 `requestGameRecommend`。已删除。
- 删除无效 hook `CommonDownloadDialogImpl#mDownloadFromMarket`：它本来就是**字段**不是方法
  （用 hook 方法的方式永远挂不上），而且该字段在宿主 20.27 里也已不存在。

### 新增
- **搜索广告三层拦截**（`ad_search_sug` 开关，重写）：
  1. `SearchBasicVersionData#getAdParem()` → 直接返回
     `{"isOpenPersonalizedRec":"false","isPersonalizedAdEnabled":"false"}`。
     原实现是从 `SearchModuleSettings` 读这两个开关（默认开）拼进请求参数，
     `qsb.browser.miui.com/qsb/getAppSuggest`（推广 App）和
     `api.browser.miui.com/v2/bsr/update/recWord`（推荐热词）都吃这组参数。
  2. `ne.y` 的 `b`/`e`/`h`（网络公共参数注入，classes3.dex）→ 把请求 Map 里硬编码的
     `isAdvertisingEnabled="true"` 改写成 `"false"`。混淆短名，宿主升级可能失效，失效只记日志。
  3. `HotSearchManager#getHotSearchAdList()` → 永远返回空表。
- **新开关 `misc_host_ad`「宿主广告开关」**（默认开）：强制宿主自己的三个广告判断返回关闭
  —— `BrowserSettings.isShowAd()` → false、`isPersonalizedAdEnabled()` → false、
  `isAdCustomDisabled()` → true。三者都是纯 getter，只改返回值、不写 SP，
  所以宿主设置页的开关显示不变，卸载模块即完全恢复。

### 工具 / 工程
- Java/Kotlin 编译级别 8 → **17**（与 AGP 8.2.2 自带的 JDK 对齐），消除
  `源值 8 已过时 / 目标值 8 已过时` 两条 javac 警告。
- 新增 `misc_host_ad` 后四层 key 已同步（`Config.kt` / `prefs.xml` / `strings.xml` / `Features.ALL`），
  静态走查退出码 0。

### 宿主核对结果（本次实测，20.27.1010901）
| hook 目标 | 宿主是否存在 |
|---|---|
| `PremiumOperationManager#{canShowPremiumChangeHint, getHasShowPremiumGuideDialog, getHasShowSimpleToPremiumGuideDialog}` | ✅ 都在 |
| `SimpleVersionHomeLayout#{chanShowPremiumChangeLayout, userClickChangeToPremiumHome}` | ✅ 都在（该类有 107 个方法） |
| `SystemSplashAd#{getAdSplashType, getIsSupportPassiveSplashAd, getServiceIntent}` | ✅ 都在 |
| `WebViewSettingConfig#{getDefaultUserAgent, getUserAgentStringWithoutSwan, getMiuiBrowserUseragentSuffix}` | ✅ 都在 |
| `BrowserSettings#{getDebugMode, getFormalDebugMode}` | ✅ 都在 |
| `Tab$GetSecurityFlagAsyncTask` | ✅ 在 |
| `DownloadHandler$1#call` | ✅ 在 |
| `CommonDownloadDialogImpl#{onCreateDialog, requestGameRecommend}` | ✅ 都在 |
| `SugCardData#requestGameRecommend` | ❌ 不存在（已删除） |
| `CommonDownloadDialogImpl.mDownloadFromMarket`（字段） | ❌ 已移除（已删除） |
| `HotSearchAdVersionData`（搜索框广告热词数据源） | ❌ 33 个 dex 里无 class_defs，只剩悬空引用 |

## 1.4.0 (versionCode 4)

### 修复
- **宿主设置界面空白（严重）**：1.3.0 的 `HidePrefFeature` 把
  `androidx.preference.Preference#isVisible` 一律改成 `false`，而这是**全局** hook ——
  宿主设置页里每一个 Preference 都被隐藏，整页变空白。
  重新核对 base.apk 后确认原版回调的语义是 `setResult(Boolean(true))`，
  即**强制可见**（把小米浏览器藏起来的设置项放出来），1.3.0 的极性整个写反了。
  本版把该功能重命名为 `misc_unlock_pref`（「解锁隐藏设置项」）、改成返回 `true`、
  默认值改为 **false**，并补上开启前的风险确认框。
- 开关默认值语义纠偏：所有「读不到 SP 就用默认值」的路径都改为回退到保守值，
  不再存在「配置读不到 = 功能全开」的情况。
- 编译错误：`PrefsFragment` 调用了 `guardUnlockPrefSwitch()` 却漏写实现，
  报 `Unresolved reference: guardUnlockPrefSwitch`。已补齐实现，
  并把「风险开关确认框」抽成公共方法 `guardRiskySwitch(key, title, msg)`。
- `tools/verify_static.py` 增补第 7 项检查：Kotlin 符号交叉检查
  （自有 object 的成员引用 + 本项目 import 解析），专门拦「改了调用点却漏写实现」这类
  只在编译期暴露的错。已用注入假引用的方式验证该检查确实会失败。

### 新增
- **总开关 `master_enabled`**（默认开）：关闭后所有 hook 立即变成 no-op，
  等于临时卸下模块。排查「是不是模块引起的」时不必再卸载重装。

### 变更
- key 变更：`ui_hide_pref` → `misc_unlock_pref`（语义与极性都变了，旧值故意不复用，
  老用户升级后该功能回到关闭状态）。
- 设置页分组调整：「解锁隐藏设置项」移入「高级（有副作用）」。

### 已知问题（未修复，需要宿主 APK）
- **搜索栏仍会出现广告**。base.apk 里这一处 hook 的类名/方法名配错了
  （类名解出 `CommonDownloadDialogImpl`、方法名解出 `requestGameRecommend`，不同类），
  `findAndHookMethod` 直接抛异常被吞，**原版这条本来就是死代码**。
  本版按方法名语义改挂 `SugCardData#requestGameRecommend`，是否命中待真机日志确认。
  详见 README「已知问题」。

## 1.3.0 (versionCode 3)

首个改造版。基线为 base.apk（作者 Jun_ao，v1.2.0 / versionCode 2），
全部 hook 点由 dex 静态还原后重写为可读 Kotlin，并加开关与设置界面。

### 新增
- **设置界面**：`SettingsActivity` + `PrefsFragment`，分「去广告 / 界面精简 / 高级」三组，
  替代原版那个只有一个 `FUCK_MIUIBROWSER` 文本的空页面。
- **8 个功能开关** + 3 种 UA 伪装模式，全部通过 `XSharedPreferences` 跨进程实时生效，
  改完即用、无需重启浏览器。
- 「拦截网址安全检测」需经风险确认对话框才能开启，且默认关闭。
- 模块日志（`XposedBridge.log`，TAG = `HookBrowser`），每个 hook 的挂载结果一目了然。

### 修复
- **原版会让宿主崩溃**：所有 hook 失败时 `throw new NoClassDefFoundError()`，
  浏览器版本一变就闪退。改为逐功能 try/catch，失败只记日志并跳过。
- **去掉多余的自身二次加载**：原版用 `PathClassLoader` 重新加载自己的 APK 再反射调用
  `handleLoadPackage`，一旦 `寻找模块apk失败` 整个模块失效。改为直接实现 `IXposedHookLoadPackage`。
- 去掉 `debuggable="true"`。
- 去掉 StringFog 字符串加密与 `r/a/`、`r/b/` 资源路径混淆。

### 变更
- 包名由伪装的 `com.android.miuibrowser` 改为 `com.hupan.hookbrowser`（避免与系统包名撞车）。
- `targetSdk` 29 → 34；`compileSdk` 33 → 34。
- Xposed API 依赖以 `app/libs/api-82.jar` 形式内置（`compileOnly`），不再依赖已停维的 xposed 仓库。

> 兼容性提醒：`DebugModeFeature` 两个方法的返回值由方法语义推定（原 APK 该组回调同样只是
> `setResult` 一个布尔），若与新版浏览器行为不符，先关掉 `misc_debug` 再排查。
