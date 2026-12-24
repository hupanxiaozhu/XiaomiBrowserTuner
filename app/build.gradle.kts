plugins {
    // AGP 9 内置 Kotlin：不要再加 org.jetbrains.kotlin.android（会直接报错）
    id("com.android.application")
    // Compose 编译器（版本由根工程钉死，等于 KGP 2.4.20）
    id("org.jetbrains.kotlin.plugin.compose")
    // Route 是 @Serializable 的 NavKey（navigation3 的状态保存依赖它）
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.hupan.hookbrowser"
    // libxposed api/service 102 的 AAR 元数据声明 minCompileSdk=37（service 101 也要 36），
    // checkReleaseAarMetadata 会硬卡，降不回去 —— 只能跟着抬到 37。
    // 这只影响编译期可见的 API，targetSdk 34 不动，运行时行为不变。
    compileSdk = 37

    defaultConfig {
        applicationId = "com.hupan.hookbrowser"
        // service 库要求 26（它用到 Android 8.0 起的 API）；模块本身不跑在低版本设备上
        minSdk = 26
        targetSdk = 34
        // 1.15.4：APK 下载的商店版推广补齐 —— 弹窗内的「应用商店安装包」区块
        // （tvStoreTitle / rlStore，含「官方检测 / 安全」标签）与
        // guidecard.GuideCardManager 的「下载引导卡」（预取 + 贴底弹卡）一并收敛。
        // （问题由酷安用户 @闲云野鹤悠游林 反馈，同上版）
        // 1.15.3：「下载弹窗」不再拦 download.CommonDownloadDialogImpl#onCreateDialog
        // （宿主对返回值不判空，返回 null = 普通文件下载必闪退；且弹窗是下载的确认入口）。
        // 改为只拦弹窗内的推广：不请求小游戏推荐 + after 把推荐卡置 GONE；功能更名「下载推广」。
        // 1.15.2：修「主页快捷方式行数」放开上限后的两处界面问题 ——
        // ① 宿主的「更多」格在 onLayout 里被写死在位置 9，站点格超过 9 个就和它重叠；
        //    现在 onLayout 之后单独把「更多」格按真实 child 下标重排一次；
        // ② 「母开关卡 + 下拉行」原先各自画圆角背景且零间距，视觉上连成一片，
        //    改为一张卡片组（EntryGroup + EntryDivider）。
        // 1.15.1：修「主页快捷方式行数」——hook 目标改到真正生效的
        // homepage.SimpleVersionHomePage#getShowSiteCount（父类那个是恒等实现，虚拟派发不会走到），
        // 且开关打开时无条件接管返回值；上限改成「行数 × 每行个数 − 1」（末行第一格留给「更多」）。
        // 1.15.0：新增「主页快捷方式行数」（未发布，实现有误，内容并入 1.15.1）。
        // 1.14.0：新增「用户脚本」（油猴式 .user.js，复用 onPageFinished 注入通道），
        // 注入通道抽成共享件 webpage/PageInjection；其余功能与 hook 逻辑未动。
        // 1.15.8：修「功能页顶部把已装的宿主显示成『未安装』」—— manifest 缺 <queries> 包
        // 可见性声明（targetSdk 34 受 Android 11+ 包可见性过滤），补上并让文案区分「查不到」。
        // 2.2.1（59）：平板补原生建议广告过滤 —— 20.6 的搜索下拉还有一套原生实现
        // （NativeSugManager + NativeSugItem.type=AD），H5 注入打不到
        // 2.3.0（60）：新增「外部下载器」测试版 —— 普通文件下载可交给 ADM / 1DM
        // 2.3.1（61）：UA 伪装补挂 getUserAgentString / getCustomUserAgent + 支持自定义 UA
        // 2.3.2（62）：必应换 www.bing.com；「接管默认搜索引擎」拆成独立开关
        // 2.4.0（63）：新增 Edge→小米同步（书签单向镜像 + 密码导入），作用域加入 Edge / Chrome
        // 2.4.1（64）：简化流程 —— 切回小米浏览器自动检查导入 + Edge 导出完成广播，不再需要冷启动
        // 2.5.0（65）：适配密码外置 App —— 修 Edge 密码取数、迁移进「密码」App、宿主设置页同步入口 + 模块同步页
        // 2.5.1（66）：放弃已失效的 MiuiPasswordUIView JNI，改走 Login Data + getDecryptPassword 原生迁移
        // 2.5.2（67）：Login Data 不存在时自建最小库，清数据后也能触发迁移
        // 2.5.3（68）：修 PRAGMA 不能 execSQL 导致建表失败；Edge 写桥接文件加冷启动重试
        // 2.5.4（69）：加迁移关键阶段与密码 App provider 诊断日志；Edge 桥接重试延长到 8 秒
        // 2.5.5（70）：记录 provider 请求参数与 D2.b.l 原值，定位 getTransferData 返回 null 的校验项
        // 2.5.6（71）：改用 hookAll(before) 挂 D2.b.l 并打印挂载数
        // 2.5.7（72）：密码 App 1.1.45 混淆类改名 E2.b / x2.e，适配新类名
        // 2.6.0（73）：同步页体验优化（状态自动刷新、快照统计、打开 Edge/密码 App、关于页入口）
        // 2.6.1（74）：修密码 App 打开方式；宿主适配范围放宽到 20.34
        // 2.7.0（75）：新增 Chrome 159 来源适配（书签读 AccountBookmarks/Bookmarks；
        //   密码走 GMS PasswordStoreAndroidBackendDispatcherBridgeImpl 回调字节解析），
        //   桥接文件独立 chrome_*，同步页加两个 Chrome 开关与状态
        // 2.7.1（76）：书签导入支持「书签栏位置（子文件夹/主文件夹）」与「导入方式（覆盖/合并）」；
        //   Chrome 密码桥接类改从 split_chrome 类加载器解析
        // 2.8.0（77）：界面向 miuix 原生组件对齐（squircle Card / BasicComponent / SmallTitle /
        //   RadioButton）；浮层统一 32dp 圆角与居中标题；宽屏内容居中
        versionCode = 77
        versionName = "2.8.0"
    }

    buildTypes {
        release {
            // 2.0.1：打开 R8 + 资源裁剪。
            // 之前一直全关，11 MB 的包里 Compose / miuix / 图标集都是未裁剪的原始字节码。
            // keep 规则见 app/proguard-rules.pro：框架反射入口（MainHook）、写穿通道
            // （ModuleService）、feature 包与更新模型。宿主侧的类名是字符串（Class.forName），
            // 不参与本 APK 的裁剪，不受影响。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        // JDK 17：AGP 8.x 自带的 jbr 就是 17，跟 javac 对齐后不再有「源值 8 已过时」警告
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            // AGP 9 内置 Kotlin 的新 DSL（替代 kotlinOptions）；顶层 kotlin {} 块
            jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
            freeCompilerArgs.add("-Xjvm-default=all")
        }
    }

    buildFeatures {
        // 设置页（1.11.0 起）是 Compose；规则管理页仍是 View（AppCompatActivity + RecyclerView）
        compose = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/*.kotlin_module"
            )
        }
    }

    lint {
        // 只保留真正的错误，压掉 targetSdk/依赖版本之类的噪音警告
        warningsAsErrors = false
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        // 纯 JVM 单测：Android 侧调用返回默认值（不执行真实实现），
        // 这样不依赖 Robolectric 也能覆盖 compareVersions 这类纯逻辑
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // libxposed API 102：现代 Xposed 模块 API（取代 de.robv.android.xposed 旧 API）
    // compileOnly —— 运行时由框架提供，绝不打包进 APK
    // 1.10.0 起全工程不再依赖 api-82.jar（旧 API 在 API 102 下被禁止调用）
    compileOnly("io.github.libxposed:api:102.0.0")

    // 模块进程侧的写入端：宿主读开关走框架数据库，模块 App 必须经这个服务才能写进去。
    // 没有它就会出现「界面上开关是开的、宿主读到空表」（1.10.1 修的就是这个）。
    // 与 api 不同，这个是 implementation —— 它要真打进 APK（内含 XposedProvider）。
    implementation("io.github.libxposed:service:102.0.0")

    // service 库的方法签名上带 androidx.annotation.@NonNull，显式声明以免依赖传递断了时编不过
    implementation("androidx.annotation:annotation:1.7.1")

    implementation("androidx.core:core-ktx:1.15.0")

    // ---- 界面 ----
    // 设置页（Compose）需要；也供规则管理页的 AppCompatActivity 使用
    implementation("androidx.activity:activity-compose:1.13.0")
    // 规则管理页仍是 View 实现：MaterialAlertDialogBuilder + 布局
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")

    // miuix（HyperOS 设计语言的 Compose 实现）。三个模块都来自 Maven Central，无需私仓凭据。
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.3")
    // 图标集（MiuixIcons.extended.*）：底栏 / 入口行 / 顶栏返回统一走它，不再自绘 vector
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.9.3")
    // navigation3 的 miuix 风格转场（NavDisplay 由它传递提供，含 navigation3-ui 依赖）
    implementation("top.yukonga.miuix.kmp:miuix-navigation3-ui-android:0.9.3")
    implementation("androidx.navigation3:navigation3-runtime:1.1.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    // 纯 JVM 单测（src/test）：只覆盖不依赖 Android 运行时的纯函数，
    // 目前是 update/VersionCompare.kt 的版本号比较
    testImplementation("junit:junit:4.13.2")

    // ⛔ 不要加 miuix-blur：它的 AAR 声明 minSdk 33，本模块 minSdk 26，
    //    加进来会让 manifest 合并直接失败（界面也没有模糊背板）。
    // ⛔ 不要再加 androidx.preference：prefs.xml 已随 1.11.0 的界面重建删除。
}
