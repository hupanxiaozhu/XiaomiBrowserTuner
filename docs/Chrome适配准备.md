# Chrome 适配准备（2026-12-24）

> **2.7.0（versionCode 75）已实现本文件方案 A**：`chrome_bookmarks.json` / `chrome_passwords.json`
> 独立桥接文件 + 两个 Chrome 来源开关；书签读 `Bookmarks` / `AccountBookmarks`；密码改为
> GMS 密码库桥接（`PasswordStoreAndroidBackendDispatcherBridgeImpl#getAllLogins` 回调字节解析）。
> **2.7.1（versionCode 76）**：书签导入增加「书签栏位置（子文件夹/主文件夹）」与「导入方式（覆盖/合并）」；
> Chrome 密码桥接类改从 `split_chrome` 类加载器解析（2.7.0 用默认 ClassLoader 找不到类，日志报「未找到 GMS 密码库桥接类」）。
>
> 当前版本：**2.7.1（versionCode 76）**，产物 `HookBrowser/app/release/app-release.apk`。
> 宿主基线：小米浏览器 **20.34.1021215**（versionCode 203410200）；「密码」App **1.1.45**（versionCode 101045）。
> Chrome：`com.android.chrome` **159.0.8154.112**（versionCode 815411204）。
> 本文件保留为适配前调研记录；已完成的行为见 `CHANGELOG.md` 的 2.7.x 一节。

## 1. 已完成的 Edge 同步链路（可直接复用）

- Edge 导出端：`sync/EdgeExporter.kt`（作用域 `com.microsoft.emmx`）
  - 书签：读 `app_chrome/*/Bookmarks` 原文 → 经模块 `SyncProvider` 写 `edge_bookmarks.json`。
  - 密码：反射 Edge 159 的 `PasswordUiView`（混淆 `nto` / `pso`，`EdgePasswordItem` 字段 a/b/c）→ 写 `edge_passwords.json`。
  - 触发：Application/Activity 生命周期 + 模块同步页「立即同步」广播 `REQUEST_EXPORT`。
  - 模块 Provider 冷启动时 `openBridgeOutput` 最多重试 8 次 × 1 秒。
- 小米浏览器导入端：`sync/XiaomiImporter.kt`
  - 书签：`XiaomiBookmarks` 镜像到「Edge 书签」文件夹。
  - 密码：`XiaomiPasswords` 把 Edge 密码以 `HBPLAIN:` 标记写入 `app_miui_webview/Default/Login Data` 的 `logins` 表；
    缺失时自建最小库（含完整 logins 表结构，成功/失败清理规则见代码）；
    hook `com.android.webview.chromium.MiuiStatics#getDecryptPassword([B)` 对 `HBPLAIN:` 返回明文；
    清零 `MigrationPreferences.migration_attempt_count` 后调用 `DataMigrationExecutorService.startDataMigration`。
  - 成功判据：浏览器 `migration_attempt_count` 变为 10（`DataMigrationHelper.markTransferDataDone` 写入）。
  - 密码 App 1.1.45 的迁移校验/导入类是 **`E2.b`**（旧版 1.1.25 是 `D2.b`）；
    `PasswordsAppHook` 优先挂 `E2.b.l`（before 返回 false 放行），旧版兜底 `D2.b.l`。
  - 关键坑：
    - 更新后的系统 App 实际 APK 在 `/data/app/...`，不要拉 `/product/app/...` 旧包（版本号可能相同、大小相近但类名不同）。始终先 `pm path`。
    - `PRAGMA busy_timeout` 有返回值，必须 `rawQuery`，不能 `execSQL`。
    - 密码 App 的 `ImporterDataProvider` 要求 `identityVerifyExtras=true`、调用包 `com.android.browser` 在白名单且签名一致、normal 权限 `MIGRATION_IMPORTER_DATA`。
    - 密码 App 无可用 LAUNCHER 入口；跳转用 `Intent("com.miui.passwords.action.OPEN_PROXY_CHECK").setPackage("com.miui.passwords").addFlags(FLAG_ACTIVITY_CLEAR_TOP)`，模块需声明 `com.miui.passwords.permission.OPEN_SETTINGS`（normal）。

## 2. 设备与作用域现状

- Chrome：`com.android.chrome`，版本 **159.0.8154.112**（versionCode 815411204），minSdk 32 / targetSdk 37。
  - 安装路径（2026-12-24）：`/data/app/~~24d8CG9JELLGzj4COfkscQ==/com.android.chrome-CRXUHR_pYG1lA4qzqVhTDw==/base.apk`
    另有 `split_chrome.apk` / `split_config.zh.apk` / `split_on_demand.apk`。
  - 数据目录：`/data/data/com.android.chrome/app_chrome`（Chromium 结构，目前未确认 `Default/Bookmarks` 是否已生成，需打开 Chrome 后核对）。
- LSPosed 当前模块作用域已包含：`com.android.browser`、`com.microsoft.emmx`、`com.android.chrome`、`com.miui.passwords`（从带 WAL 的 `modules_config.db` 核实）。
- 不需要为本轮 Chrome 适配再改 LSPosed 作用域。

## 3. Chrome 适配要做的事

1. **拉 Chrome 实际 APK**：`adb shell pm path com.android.chrome`，把 base + 相关 split 拉到临时目录；先确认 Chrome 的密码管理类（不要直接套 Edge 的 `nto`/`pso`/`settings.edge.PasswordUiView`）。
   - 候选入口：`org.chromium.chrome.browser.password_manager.settings.*`、`PasswordUiView` / `PasswordManagerHandler` / `SavedPasswordEntry` / `PasswordListBridge`（Chrome 159 可能再次混淆；用 androguard/apkanalyzer 全 dex 搜 `PasswordUiView`、`GetPasswordsCallback`、`onPasswordsGot`、`EdgePasswordItem` 类似结构）。
   - 复用 Edge 的“刷新 + 回调 + 计数/枚举兜底”取数策略；字段名/回调签名按 Chrome 实际类调整。
2. **书签**：先验证 Chrome 是否同样使用 `app_chrome/Default/Bookmarks`（或 `app_chrome/*/Bookmarks`）。若相同，`findBookmarksFile` 可直接复用；只需按包名/来源命名输出。
3. **桥接文件与 UI 方案（需先定一个）**：
   - 方案 A（推荐）：新增 `chrome_bookmarks.json` / `chrome_passwords.json`，`SyncContract.FILES`、`SyncProvider`、`XiaomiImporter` 支持；同步页增加「来源：Edge / Chrome」选择或两个独立开关；书签文件夹名按来源显示（如「Chrome 书签」）。
   - 方案 B：共用 `edge_*.json`，同一时刻只启用一个来源；实现简单但 UI 需要说明“最后导出的来源覆盖另一个”，容易误用。
4. **触发链路**：Chrome 进程 `EdgeExporter.install` 改为按 pkg 分流（或新建 `ChromeExporter`）；`isMainProcess()` 仍跳过 `:privileged_process0` 等子进程。导出完成广播 `ACTION_SYNC_READY` 给小米浏览器，浏览器 `XiaomiImporter` 读取对应来源文件。
5. **密码迁移目标不变**：Chrome 导出的密码仍由小米浏览器进程写入自己的 `Login Data` 并经 `XiaomiPasswords` 触发浏览器原生迁移到「密码」App；Chrome 不需要直接调密码 App provider（provider 白名单/签名只认 `com.android.browser`）。
6. **包可见性**：模块 manifest `<queries>` 已声明 `com.android.chrome`（以及 Edge/密码 App）；新增跳转按钮时按需复用 `launchApp`。
7. **验证步骤**：
   - 打开 Chrome，确认日志 `模块已注入 com.android.chrome`、书签导出路径/密码回调；
   - 切回小米浏览器，确认桥接文件、书签镜像、密码写入 Login Data；
   - 检查 `/data/adb/lspd/log/modules_*.log` 中 `HookBrowser` 的 `E2.b.m -> true`、`finalDecryption=true`、`密码迁移：成功`；
   - 密码 App `privacyData.db` 的 `password_record` 条数增加。

## 4. 新会话可直接用的提示词

```text
继续 F:\Work\android\XiaomiBrowserHook 的 HookBrowser 模块（当前 2.6.1 / vc74，基线小米浏览器 20.34.1021215，「密码」App 1.1.45）。先读 HookBrowser/docs/Chrome适配准备.md 和 CHANGELOG.md。现在适配 Chrome（com.android.chrome 159.0.8154.112）：拉实际 APK（先 pm path，不要用 /product 旧包）分析 Chrome 密码管理类，复用现有 Edge 导出→桥接→小米浏览器→密码 App 迁移链路；决定并实现桥接文件/来源选择/UI（建议 chrome_* 独立文件 + 来源开关），完成后升版本、更新 CHANGELOG/README/FeatureCatalog、verify_static、构建签名安装到手机。不要擅自改 LSPosed 作用域（Chrome 已在作用域内）；改功能前先看项目规则。
```
