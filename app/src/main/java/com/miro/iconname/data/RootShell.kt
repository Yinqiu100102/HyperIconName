package com.miro.iconname.data

import android.os.SystemClock

/** 极简 root 执行器；所有调用都应在 IO 线程。 */
object RootShell {
    private const val ACTIVE_FILE = "/data/system/iconname/active"

    private fun run(vararg args: String): String = runCatching {
        val p = ProcessBuilder(*args)
            .redirectErrorStream(true)
            .start()
        val out = p.inputStream.bufferedReader().use { it.readText() }.trim()
        p.waitFor()
        out
    }.getOrElse { "ERROR: ${it.message ?: it.javaClass.simpleName}" }

    fun exec(cmd: String): String = run("su", "-c", cmd)

    /**
     * 在全局挂载命名空间中执行。Android 17 的 App 命名空间里 /data/user_de 是私有 tmpfs，
     * 普通 su 继承 App 的命名空间，读写 /data/user_de/0/com.miui.home/... 会落到假目录。
     * KernelSU 的 `su -M` 在全局命名空间执行，桌面进程才能看到写入的文件。
     */
    fun execGlobal(cmd: String): String = run("su", "-M", "-c", cmd)

    fun hasRoot(): Boolean = exec("id").contains("uid=0")

    /** 本次开机后 system_server 里的 ModernHook 是否写过 active 标记。 */
    fun hookActive(): Boolean {
        val raw = exec("cat $ACTIVE_FILE 2>/dev/null").trim()
        val ts = raw.toLongOrNull() ?: return false
        val bootAt = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        return ts >= bootAt - 120_000L
    }

    fun kill(pkg: String): String {
        // HyperOS 4 的桌面进程 exe 是 hyos_spawner，killall 有时匹配不到；按 pidof 杀最稳。
        val out = exec(
            "p=\$(pidof $pkg); if [ -z \"\$p\" ]; then echo no_process; " +
                "else pkill -9 -x $pkg 2>/dev/null || kill -9 \$p 2>/dev/null; echo killed \$p; fi",
        )
        return when {
            out.contains("no_process") -> "$pkg 当前没有运行，无需重启"
            out.startsWith("ERROR:") -> "无法获取 Root（${out.removePrefix("ERROR: ")}）"
            out.contains("killed") -> "已重启 $pkg"
            out.isNotEmpty() -> "重启失败：$out"
            else -> "已重启 $pkg"
        }
    }
}
