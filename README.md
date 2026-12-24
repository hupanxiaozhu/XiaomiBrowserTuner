<div align="center">

# XiaomiBrowserTuner

**小米浏览器净化模块 · Xposed / LSPosed**

[![Release](https://img.shields.io/github/v/release/hupanxiaozhu/XiaomiBrowserTuner?style=flat-square&label=release&color=3482FF)](https://github.com/hupanxiaozhu/XiaomiBrowserTuner/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#安装)
[![LSPosed](https://img.shields.io/badge/LSPosed-2.3%2B-FF6B6B?style=flat-square)](#安装)
[![libxposed API](https://img.shields.io/badge/libxposed_API-102-4C8DFF?style=flat-square)](#兼容性)
[![Host](https://img.shields.io/badge/host-20.34_%2F_pad_20.6-FF8C00?style=flat-square)](#兼容性)
[![License](https://img.shields.io/badge/license-proprietary-red?style=flat-square)](#许可与免责)

</div>

- 包名 `com.hupan.hookbrowser`　作用域 `com.android.browser` + `com.microsoft.emmx`（Edge）/ `com.android.chrome`（Chrome）/ `com.miui.passwords`（同步用）　当前版本 **2.8.0**（versionCode 77）
- 🧑‍💻 **原作者 Jun_ao**（原模块「干掉小米浏览器广告」，QQ 群 **1094704567**）。本工程由原作者的 `base.apk` 反编译还原后重写，功能思路与手法全部来自原作者，详见 [原作者与致谢](#原作者与致谢)。

> ⚠️ 只对**小米浏览器**（MIUI / HyperOS 内置的那个）生效。装到 Chrome、AOSP Browser 或任何第三方套壳浏览器上，不会有任何效果。

## 特性

每个功能都是独立开关，改完即时生效，不需要重启浏览器。

| 分组 | 功能 | 做什么 | 默认 |
|---|---|---|---|
| 去广告 | **开屏广告** | 拦 MSA 联盟开屏广告 | ✅ 开 |
| 去广告 | **首页推广位** | 屏蔽首页推广位与切换引导 | ✅ 开 |
| 去广告 | **搜索推荐广告** | 藏掉搜索下拉里的推广卡片（手机 + 平板两套实现） | ✅ 开 |
| 去广告 | **错误页热搜榜** | 摘掉「无法访问」页底部的热搜榜单 | ✅ 开 |
| 去广告 | **宿主广告开关** | 强制关闭宿主自己的广告判断 | ✅ 开 |
| 界面精简 | **下载推广** | 下载弹窗内的推广与应用商店引导全部不出（弹窗本身保留） | ✅ 开 |
| 界面精简 | **外部下载器** | 点下载时把任务交给 ADM / 1DM（测试版，只接普通文件） | ⬜ 关 |
| 界面精简 | **主页快捷方式行数** | 给简洁版主页的快捷方式设行数上限（3 / 4 / 5 / 10 行） | ⬜ 关 |
| 界面精简 | **UA 伪装** | 抹掉 UA 里的小米浏览器标识；4 种模式，可自定义输入 | ✅ 开 |
| 界面精简 | **默认搜索引擎** | 把必应 / Google / Yandex 内置进切换栏（必应用 `www.bing.com`，无代理自动落 cn 站） | ✅ 开 |
| 界面精简 | **接管默认搜索引擎** | 由模块把当前默认引擎设成它；关掉就只注入、不改你的选择 | ✅ 开 |
| 界面精简 | **解锁隐藏设置项** | ⚠️ 强制放出宿主设置页的隐藏项 | ⬜ 关 |
| 界面精简 | **浏览器调试模式** | 放开宿主调试模式 + 输出模块详细日志 | ⬜ 关 |
| 界面精简 | **拦截网址安全检测** | ⚠️ 不再提示钓鱼 / 恶意站点 | ⬜ 关 |
| 同步（Edge / Chrome → 小米） | **Edge 书签导入（单向）** | 打开 Edge 后把书签镜像到小米浏览器「Edge 书签」文件夹 | ⬜ 关 |
| 同步（Edge / Chrome → 小米） | **Edge 密码导入** | 把 Edge 已保存密码经 WebView 迁移通道写入「密码」App | ⬜ 关 |
| 同步（Edge / Chrome → 小米） | **Chrome 书签导入（单向）** | 打开 Chrome 后把书签镜像到小米浏览器「Chrome 书签」文件夹 | ⬜ 关 |
| 同步（Edge / Chrome → 小米） | **Chrome 密码导入** | 把 Chrome 已保存密码（Google 密码管理）经同一条迁移通道写入「密码」App | ⬜ 关 |

- **总闸**：关掉「启用模块」后所有 hook 立即变 no-op，等于临时卸下模块。
- ⚠️ 标了风险的三项会改变宿主的默认行为，打开时会弹确认框。

## 安装

| 项 | 要求 |
|---|---|
| 宿主（手机） | 小米浏览器 **20.27 – 20.34**（当前基线 20.34.1021215） |
| 宿主（平板） | 小米浏览器平板版 **20.6**（核对基线 20.6.1020915） |
| 框架 | **LSPosed 2.3+**（模块基于 libxposed API 102） |
| 系统 | Android 8.0+（minSdk 26） |

1. 从 [Releases](https://github.com/hupanxiaozhu/XiaomiBrowserTuner/releases) 下载 APK 并安装。
2. LSPosed → 模块 → 启用 **XiaomiBrowserTuner**。
3. 模块详情里把**作用域**勾上「小米浏览器」；要同步 Edge 还需勾上 **Edge**，要同步 Chrome 还需勾上 **Chrome**，并勾上「**密码**」App（`com.miui.passwords`）。
4. **强制停止**小米浏览器再打开（作用域变更只在目标进程重启后生效，这步不能省）。
5. 打开本模块设置页，看顶部状态行：「框架服务已连接」= 一切正常；「模块未激活」/「框架服务未连接」= 回到第 2 步排查。

## 使用

- 底部两栏：**功能**（去广告 / 界面精简 / 高级三个分区，顶部一张宿主版本比对卡）与**关于**（检查更新、项目信息、更新日志、诊断、应用设置）。
- **点开关**=切换；**点行的其他区域**=弹出功能详情（作用 / Hook 目标 / 生效方式 / 注意事项）。
- **Edge / Chrome 同步怎么用**：模块里打开对应来源的同步开关 → 正常用 Edge 或 Chrome → 切回小米浏览器即自动导入（onResume 检查 + 来源导出完成广播），不用冷启动/杀进程。也可从 **小米浏览器设置 → 通用 →「Edge / Chrome 书签与密码同步」** 或 **模块关于页 →「书签与密码同步」** 进入同步页（四个来源开关、两组快照数量/时间自动刷新、打开 Edge、打开 Chrome、立即同步、打开密码 App）。书签分别进「Edge 书签」/「Chrome 书签」文件夹；密码经浏览器内置迁移通道进入「密码」App（因此 LSPosed 需勾选 `com.miui.passwords`）。
  - Chrome 书签读 `app_chrome/Default/Bookmarks` 或 `AccountBookmarks`；Chrome 密码来自 GMS「Google 密码管理」（Chrome 159 已移除旧 `PasswordUiView`），需 Chrome 已登录 Google 账号并同步过密码。
  - Edge 与 Chrome 两个来源可同时开启：书签各写各的文件夹；密码合并后按 url+username+password 去重，只触发一次原生迁移。
  - 同步页「书签选项」可调：**书签栏位置** `子文件夹`（默认，来源文件夹下建「收藏夹栏」）/ `主文件夹`（来源文件夹本身直接作为书签栏）；**导入方式** `覆盖`（默认，清空来源文件夹重建）/ `合并`（保留已有，按 URL 去重追加）。改完选项后回到小米浏览器会自动重导入一次。
- 2.0.0 起模块不再自带规则引擎与用户脚本：小米浏览器 20.32 起支持装扩展，网页层去广告交给 uBlock Origin 这类扩展更合适。
- 出问题自查：打开「浏览器调试模式」→ 复现 → LSPosed 日志搜 TAG `HookBrowser`，每个 hook 都会打「已挂载 / 未找到」。

## 常见问题（摘选）

- **装完没任何变化**：作用域没勾、或没强停浏览器。先看设置页顶部状态行。
- **改了开关不生效**：状态行是否「框架服务已连接」；部分功能要重开页面（例如 UA 伪装，WebView 创建时取一次 UA）。
- **功能页显示「浏览器未安装」**：Android 11+ 包可见性，或装了隐藏应用列表（HMA）这类模块。hook 本身不受影响。
- **下载没交给 ADM**：需先装 ADM / 1DM；没装或启动失败会自动回落到浏览器自己下载；测试版只接普通文件，APK 与 m3u8 走宿主原链路。
- 更多历史问答见 [`docs/archive/README-full.md`](docs/archive/README-full.md)。

## 兼容性

- 历史全量核对基线：手机 **20.32.1011110** 与平板 **20.6.1020915**；20.34.1021215 已实测书签/密码同步与密码 App 迁移链路。
- 版本判断只看版本线（20.27–20.34，平板 20.6），换构建号不会误报。
- 所有 hook 都是「挂不上就跳过 + 打日志」，宿主升级不会崩，最多某项功能安静失效。
- 逐条核对表见 [`docs/宿主20.27-hook目标核对.md`](docs/宿主20.27-hook目标核对.md)。

## 从源码构建

```bash
./gradlew :app:assembleRelease          # 产物：app/build/outputs/apk/release/
python tools/verify_static.py           # 交付前静态走查（13 项，须 0）
```

- minSdk 26 / targetSdk 34 / compileSdk 37，JDK 17。
- 依赖 `compileOnly io.github.libxposed:api:102.0.0` + `implementation io.github.libxposed:service:102.0.0`；模块身份由 `META-INF/xposed/` 声明。
- 跨进程开关：**读**走 `XposedInterface#getRemotePreferences`，**写**走 `XposedService`。
- 签名脚本：`tools/sign-release.ps1`（口令以 Windows DPAPI 密文保存，不进命令行也不进仓库）。

## 项目结构

```
app/src/main/java/com/hupan/hookbrowser/
  MainHook.kt        入口（libxposed API 102）
  Config.kt          开关的跨进程读写与快照
  features/          每个功能一个 Feature，回调第一行判开关
  download/          外部下载器 Intent 适配（ADM / 1DM / 系统选择器）
  ui/                Compose 设置界面（两个 Tab + 二级页）
tools/               静态走查与签名脚本
docs/                分析报告；archive/ 下是全量 README 与 CHANGELOG
```

## 文档

- 精简更新日志 → [`CHANGELOG.md`](CHANGELOG.md)
- 全量更新日志（逐版本、逐 hook 细节）→ [`docs/archive/CHANGELOG-full.md`](docs/archive/CHANGELOG-full.md)
- 全量 README（Hook 目标表、实现细节、机制分析）→ [`docs/archive/README-full.md`](docs/archive/README-full.md)
- Chrome 适配准备（2.6.1 收尾交接，2.7.0 已实现）→ [`docs/Chrome适配准备.md`](docs/Chrome适配准备.md)

## 原作者与致谢

| 项 | 内容 |
|---|---|
| 原作者 | **Jun_ao** |
| 原模块 | 「干掉小米浏览器广告」，v1.2.0（产物 `base.apk`） |
| 原作者 QQ 群 | **1094704567** |

本工程只做两件事：把 `base.apk` 反编译还原成可维护的源码工程；把原先写死的去广告逻辑改成「每组功能一个开关 + 一个设置界面」。

- ✅ 想找原版模块、反馈原模块问题、支持原作者 → 加那个群。
- ❌ 本重写版的 bug、构建失败、开关不生效 → 提到[本仓库 Issues](https://github.com/hupanxiaozhu/XiaomiBrowserTuner/issues)，**别去打扰原作者**。
- ⚠️ 本工程不是原作者的官方后续版本，也未获其授权或背书；如原作者对分发方式有异议，请联系删除。

来源分析见 [`docs/base.apk-分析报告.md`](docs/base.apk-分析报告.md)。

## 许可与免责

**本项目不是开源项目**，完整条款见 [`LICENSE`](LICENSE)：

- ✅ 允许阅读代码、为个人学习修改、在自己设备上编译自用。
- ❌ 禁止商业使用、再分发编译产物（APK）、上传到任何应用商店或模块仓库、移除版权标识。
- ⚠️ 与小米公司无任何关联，未获授权或认可；「小米」「MIUI」「HyperOS」等商标归小米科技有限责任公司所有。
- ⚠️ 按「现状」提供，不附带担保；修改宿主运行时行为可能影响稳定性，请先备份再试。
