package com.hupan.hookbrowser.sync

import android.os.Bundle
import com.hupan.hookbrowser.Hooks
import com.hupan.hookbrowser.XLog
import com.hupan.hookbrowser.Xp

/**
 * 「密码」App（`com.miui.passwords`）进程里的放行钩子（2.5.0）。
 *
 * 迁移入口 `ImporterDataProvider` 在导入前会调 `D2.b.l(Context, pkg)`：
 * 读「密码」App 自己的 `migration_status` SharedPreferences，若
 * `migration_completed_<pkg>` ≥ 10 就返回 true 并拒绝本次迁移。
 *
 * 本机此前已迁移过 `com.android.browser`（计数为 10），所以需要放行一次：
 * hook `D2.b.l` 的 after 把返回值改写为 false。是否真的导入仍由「密码」App
 * 原有的校验（调用包名白名单 + 签名一致 + 加密通道）把关。
 *
 * 注意：该类名是「密码」App 1.1.25 的混淆名，宿主升级后可能变动；找不到只记日志。
 */
internal object PasswordsAppHook {

    /** 密码 App 1.1.45 起迁移辅助类由 D2.b 改名为 E2.b；保留旧名兜底 */
    private const val CLS_STATUS_NEW = "E2.b"
    private const val CLS_STATUS_OLD = "D2.b"
    private const val METHOD = "l"

    fun install(cl: ClassLoader) {
        // 2.5.4 诊断：记录 provider 每个命令的返回结果与 D2.b.m 结果
        runCatching {
            Hooks.hook(cl, "com.miui.passwords.migration.ImporterDataProvider", "call") { call ->
                val cmd = call.args.getOrNull(0) as? String
                val extras = call.args.getOrNull(2) as? Bundle
                val pkg = runCatching {
                    Xp.call(call.thisObject, "getCallingPackage") as? String
                }.getOrNull()
                XLog.i("密码 App provider 请求：$cmd pkg=$pkg extras=${bundleSummary(extras)}")
            }
            Hooks.hookAfter(cl, "com.miui.passwords.migration.ImporterDataProvider", "call") { call ->
                val cmd = call.args.getOrNull(0) as? String
                XLog.i("密码 App provider：$cmd -> ${bundleSummary(call.result as? Bundle)}")
            }
            val clsName = if (Xp.findClass(CLS_STATUS_NEW, cl) != null) CLS_STATUS_NEW else CLS_STATUS_OLD
            Hooks.hookAfter(cl, clsName, "m") { call ->
                XLog.i("密码 App $clsName.m -> ${call.result}")
            }
        }.onFailure { XLog.v { "密码 App 诊断钩子安装失败：${it.javaClass.simpleName}" } }

        val clsName = if (Xp.findClass(CLS_STATUS_NEW, cl) != null) CLS_STATUS_NEW else CLS_STATUS_OLD
        val cls = Xp.findClass(clsName, cl)
        if (cls == null) {
            XLog.i("密码 App：未找到 $CLS_STATUS_NEW / $CLS_STATUS_OLD，跳过迁移放行钩子")
            return
        }
        val n = Hooks.hookAll(cls, METHOD) { call ->
            call.result = false
        }
        if (n > 0) {
            XLog.i("密码 App：迁移完成状态放行钩子已安装（$clsName#$METHOD -> false，$n 个重载）")
        } else {
            val names = runCatching {
                cls.declaredMethods.joinToString(",") { "${it.name}/${it.parameterCount}" }
            }.getOrDefault("?")
            XLog.i("密码 App：$clsName#$METHOD 未挂上（方法列表：$names）")
        }
    }

    private fun bundleSummary(b: Bundle?): String {
        if (b == null) return "null"
        return runCatching {
            b.keySet().joinToString(", ") { k ->
                val v = b.get(k)
                val s = when (v) {
                    is ByteArray -> "ByteArray(${v.size})"
                    null -> "null"
                    else -> v.toString().take(100)
                }
                "$k=$s"
            }
        }.getOrDefault("?")
    }
}
