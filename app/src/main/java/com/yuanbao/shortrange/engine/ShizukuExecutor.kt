package com.yuanbao.shortrange.engine

import android.content.Context
import android.os.IBinder

/**
 * Shizuku 真实执行（ADR-0023）：不再只 ping/探活，而是用 ShizukuBinderWrapper 包装
 * system service binder，拿到 IPackageManager 后调用隐藏应用这类 shell 级 API。
 *
 * 参考 Shizuku 特权 API 官方用法：
 * IPackageManager pm = IPackageManager.Stub.asInterface(
 *     new ShizukuBinderWrapper(SystemServiceHelper.getSystemService("package")));
 * 包装器把 binder 事务转到 Shizuku 服务进程（shell/root 身份）执行，而不是调用方普通 UID。
 *
 * 诚实边界：方法签名各 Android 版本不同，逐个 fallback；失败不抛异常、返回可读原因，
 * 调用结果一律写 LogBook。隐藏是可逆的（hidden=false 恢复），白名单包永不动。
 */
object ShizukuExecutor {
    data class Op(val ok: Boolean, val message: String)

    private val NEVER = setOf("com.android.dialer", "com.android.mms", "com.android.settings",
        "com.yuanbao.shortrange")

    private fun packageManagerProxy(): Any? = runCatching {
        val wrapperCls = Class.forName("rikka.shizuku.ShizukuBinderWrapper")
        val sm = Class.forName("android.os.ServiceManager")
        val raw = sm.getMethod("getService", String::class.java).invoke(null, "package") as? IBinder
            ?: return null
        val wrapper = wrapperCls.getConstructor(IBinder::class.java).newInstance(raw)
        val stub = Class.forName("android.content.pm.IPackageManager\$Stub")
        stub.getMethod("asInterface", IBinder::class.java).invoke(null, wrapper)
    }.getOrNull()

    /**
     * shell 进程 `am force-stop`：ADR-0030 修复「假强停」。
     * IPackageManager 根本没有 forceStopPackage 方法，旧 forceStop() 在它上面找同名方法
     * 永远返回 0/N，等于「时间到了没杀掉」。Shizuku 官方 API 允许以 shell UID 起进程。
     */
    private fun shellForceStop(pkg: String): Boolean = runCatching {
        val cls = Class.forName("rikka.shizuku.Shizuku")
        val m = cls.methods.firstOrNull { it.name == "newProcess" } ?: return false
        val p = m.parameterTypes
        val args: Array<Any?> = when {
            p.size == 3 -> arrayOf(arrayOf("am", "force-stop", pkg), null, null)
            p.size == 2 -> arrayOf(arrayOf("am", "force-stop", pkg), null)
            else -> return false
        }
        val proc = m.invoke(null, *args) ?: return false
        for (name in listOf("getInputStream", "getErrorStream", "getOutputStream")) {
            runCatching {
                val st = proc.javaClass.getMethod(name).invoke(proc)
                st?.javaClass?.getMethod("close")?.invoke(st)
            }
        }
        val wait = proc.javaClass.methods.firstOrNull { it.name == "waitFor" && it.parameterTypes.isEmpty() }
        (wait?.invoke(proc) as? Int ?: -1) == 0
    }.getOrDefault(false)

    /** IActivityManager 反射回落：binder 包装方式与 IPackageManager 一致（ShizukuBinderWrapper）。 */
    private fun activityManagerProxy(): Any? = runCatching {
        val wrapperCls = Class.forName("rikka.shizuku.ShizukuBinderWrapper")
        val sm = Class.forName("android.os.ServiceManager")
        val raw = sm.getMethod("getService", String::class.java).invoke(null, "activity") as? IBinder
            ?: return null
        val wrapper = wrapperCls.getConstructor(IBinder::class.java).newInstance(raw)
        val stub = Class.forName("android.app.IActivityManager\$Stub")
        stub.getMethod("asInterface", IBinder::class.java).invoke(null, wrapper)
    }.getOrNull()

    private fun iamForceStop(pkg: String): Boolean = runCatching {
        val iam = activityManagerProxy() ?: return false
        iam.javaClass.methods.filter { it.name == "forceStopPackage" }.any { m ->
            val p = m.parameterTypes
            if (p.isEmpty() || p[0] != String::class.java) return@any false
            val args = when (p.size) { 1 -> arrayOf<Any>(pkg); 2 -> arrayOf<Any>(pkg, 0); else -> return@any false }
            runCatching { m.invoke(iam, *args); true }.getOrDefault(false)
        }
    }.getOrDefault(false)

    /** 尝试多个版本的方法名与签名，返回第一个成功的调用。 */
    private fun invoke(pm: Any, pkg: String, hidden: Boolean): Boolean {
        val names = listOf("setApplicationHiddenAsUser", "setApplicationHidden")
        for (name in names) {
            for (m in pm.javaClass.methods.filter { it.name == name }) {
                val p = m.parameterTypes
                if (p.isEmpty() || p[0] != String::class.java) continue
                val args = when (p.size) {
                    2 -> arrayOf<Any>(pkg, hidden)
                    3 -> arrayOf<Any>(pkg, hidden, 0)
                    else -> continue
                }
                val r = runCatching { m.invoke(pm, *args) }.getOrNull() ?: continue
                if (r !is Boolean || r) return true
            }
        }
        return false
    }

    /** setPackagesSuspended：冻结受管应用（比隐藏更彻底，图标仍在但点不开）。 */
    fun applySuspended(ctx: Context, packages: Set<String>, suspended: Boolean): Op {
        if (ShizukuBackend.state(ctx) != ShizukuBackend.State.READY)
            return Op(false, "Shizuku 未就绪：先装 Shizuku 并授权本应用")
        val pm = packageManagerProxy()
            ?: return Op(false, "拿不到 Shizuku 包装的 IPackageManager")
        val targets = packages - NEVER
        if (targets.isEmpty()) return Op(false, "没有可操作的应用")
        var ok = 0
        for (pkg in targets) {
            val ms = pm.javaClass.methods.filter { it.name == "setPackagesSuspended" }
            for (m in ms) {
                val p = m.parameterTypes
                if (p.size < 2 || p[0] != Array<String>::class.java) continue
                val args: Array<Any?> = when (p.size) {
                    3 -> arrayOf<Any?>(arrayOf(pkg), suspended, 0)
                    4 -> arrayOf<Any?>(arrayOf(pkg), suspended, null, 0)
                    else -> continue
                }
                val r = runCatching { m.invoke(pm, *args) }.getOrNull() ?: continue
                // 返回 String[] 表示未成功的包；空数组即成功
                if (r is Array<*> && r.isEmpty()) { ok++; break }
                if (r == null) { ok++; break }
            }
        }
        val verb = if (suspended) "冻结" else "解冻"
        val msg = "Shizuku 已" + verb + " " + ok + "/" + targets.size + " 个应用"
        com.yuanbao.shortrange.data.LogBook.append(ctx, "shizuku_suspend", detail = msg,
            code = if (ok > 0) 200 else 422)
        com.yuanbao.shortrange.sync.LogUploadWorker.enqueue(ctx)
        return Op(ok > 0, msg)
    }

    /** forceStopPackage：立即停掉受管应用后台（谨慎，白名单永不动）。 */
    fun forceStop(ctx: Context, packages: Set<String>): Op {
        if (ShizukuBackend.state(ctx) != ShizukuBackend.State.READY)
            return Op(false, "Shizuku 未就绪")
        val pm = packageManagerProxy() ?: return Op(false, "拿不到 IPackageManager")
        val targets = packages - NEVER
        var ok = 0
        for (pkg in targets) {
            // 优先级：shell 进程 > IActivityManager > IPackageManager 上的同名方法（部分 ROM 有）
            val done = shellForceStop(pkg) || iamForceStop(pkg) ||
                pm.javaClass.methods.filter { it.name == "forceStopPackage" }.any { m ->
                    val p = m.parameterTypes
                    if (p.isEmpty() || p[0] != String::class.java) return@any false
                    val args = when (p.size) { 1 -> arrayOf<Any>(pkg); 2 -> arrayOf<Any>(pkg, 0); else -> return@any false }
                    runCatching { m.invoke(pm, *args); true }.getOrDefault(false)
                }
            if (done) ok++
        }
        val msg = "已强停 " + ok + "/" + targets.size + " 个应用"
        com.yuanbao.shortrange.data.LogBook.append(ctx, "shizuku_force_stop", detail = msg,
            code = if (ok > 0) 200 else 422)
        return Op(ok > 0, msg)
    }

    /** 批量隐藏/恢复已勾选应用；返回逐项结果，UI 只显示汇总。 */
    fun applyHidden(ctx: Context, packages: Set<String>, hidden: Boolean): Op {
        if (ShizukuBackend.state(ctx) != ShizukuBackend.State.READY) {
            return Op(false, "Shizuku 未就绪：先装 Shizuku 并授权本应用")
        }
        val pm = packageManagerProxy()
            ?: return Op(false, "拿不到 Shizuku 包装的 IPackageManager（系统版本差异）")
        val targets = packages - NEVER
        if (targets.isEmpty()) return Op(false, "没有可操作的应用")
        var ok = 0
        val failed = mutableListOf<String>()
        for (pkg in targets) {
            if (invoke(pm, pkg, hidden)) ok++
            else failed.add(pkg)
        }
        val verb = if (hidden) "隐藏" else "恢复"
        val msg = "Shizuku 已" + verb + " " + ok + "/" + targets.size + " 个应用" +
            if (failed.isNotEmpty()) "；失败 " + failed.take(2).joinToString("、") else ""
        com.yuanbao.shortrange.data.LogBook.append(ctx, "shizuku_apply",
            detail = msg, code = if (ok > 0) 200 else 422)
        com.yuanbao.shortrange.sync.LogUploadWorker.enqueue(ctx)
        return Op(ok > 0, msg)
    }

    /**
     * 到期硬拦截（ADR-0030）：强停 → 隐藏 → 挂起，三层任一成功即「打不开」。
     * 借鉴 Amarok / Canta 的 Shizuku 隐藏调用与异常包裹写法（只借 API 顺序，不借 UI）。
     * 没有 Shizuku 时不抛异常，由 EngineActions 降级到无障碍 HOME + 全屏遮罩。
     */
    fun hardBlock(ctx: Context, packages: Set<String>): Op {
        val targets = packages - NEVER
        if (targets.isEmpty()) return Op(false, "没有可操作的应用")
        if (ShizukuBackend.state(ctx) != ShizukuBackend.State.READY)
            return Op(false, "Shizuku 未就绪：已降级为无障碍回桌面 + 全屏遮罩")
        val stopped = forceStop(ctx, targets)
        val hidden = applyHidden(ctx, targets, true)
        val suspended = applySuspended(ctx, targets, true)
        val layers = listOf(stopped.ok, hidden.ok, suspended.ok).count { it }
        val msg = "硬拦截 " + targets.size + " 个应用，生效 " + layers + "/3 层（强停/隐藏/挂起）"
        com.yuanbao.shortrange.data.LogBook.append(ctx, "hard_block_api",
            detail = msg, code = if (layers > 0) 200 else 422)
        com.yuanbao.shortrange.sync.LogUploadWorker.enqueue(ctx)
        return Op(layers > 0, msg)
    }

    /**
     * 放行窗口开启：先取消隐藏、再取消挂起，顺序写反会出现「窗口内点开没反应」。
     * force-stop 过的包处于 stopped 状态，解冻后由 Launcher 重新拉起（用户点开动作天然晚于本次调用）。
     */
    fun grantWindow(ctx: Context, packages: Set<String>): Op {
        if (ShizukuBackend.state(ctx) != ShizukuBackend.State.READY)
            return Op(false, "Shizuku 未就绪：窗口仍由无障碍放行，图标不会自动解冻")
        val pm = packageManagerProxy() ?: return Op(false, "拿不到 IPackageManager")
        val targets = packages - NEVER
        if (targets.isEmpty()) return Op(false, "没有可操作的应用")
        var ok = 0
        for (pkg in targets) if (invoke(pm, pkg, false)) ok++
        val uns = applySuspended(ctx, targets, false)
        val msg = "放行窗口开启：解冻 " + ok + "/" + targets.size + "（" + uns.message + "）"
        com.yuanbao.shortrange.data.LogBook.append(ctx, "window_grant", detail = msg,
            code = if (ok > 0) 200 else 422)
        return Op(ok > 0, msg)
    }
}
