package com.deck.terminal.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

data class DeckProcessInfo(
    val pid: Int,
    val name: String,
    val commandLine: String,
    val rssKb: Long,
    val state: String,
    val isSelf: Boolean
)

data class SystemSnapshot(
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val internalUsedBytes: Long,
    val internalTotalBytes: Long,
    val sdFreeBytes: Long?,
    val sdTotalBytes: Long?,
    val localIp: String,
    val cpuCores: Int,
    val uptimeMs: Long,
    val abi: String,
    val androidVersion: String,
    val processes: List<DeckProcessInfo>
)

fun collectSystemSnapshot(context: Context): SystemSnapshot {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)
    val ramTotal = memInfo.totalMem.coerceAtLeast(1L)
    val ramUsed = (ramTotal - memInfo.availMem).coerceAtLeast(0L)

    val dataStat = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
    val intTotal = dataStat?.totalBytes?.coerceAtLeast(1L) ?: 1L
    val intAvail = dataStat?.availableBytes?.coerceAtLeast(0L) ?: 0L
    val intUsed = (intTotal - intAvail).coerceAtLeast(0L)

    val sdStat = runCatching { StatFs(Environment.getExternalStorageDirectory().absolutePath) }.getOrNull()
    val sdTotal = sdStat?.totalBytes?.takeIf { it > 0L }
    val sdFree = sdStat?.availableBytes?.takeIf { it >= 0L }

    return SystemSnapshot(
        ramUsedBytes = ramUsed,
        ramTotalBytes = ramTotal,
        internalUsedBytes = intUsed,
        internalTotalBytes = intTotal,
        sdFreeBytes = sdFree,
        sdTotalBytes = sdTotal,
        localIp = detectLocalIpv4() ?: "Нет сети",
        cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
        uptimeMs = SystemClock.elapsedRealtime(),
        abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" },
        androidVersion = "Android ${Build.VERSION.RELEASE}",
        processes = scanDeckProcesses()
    )
}

fun killProcessByPid(pid: Int): Result<Unit> = runCatching {
    if (pid <= 1) error("Некорректный PID")
    if (pid == Process.myPid()) error("Главный процесс Deck нельзя завершить")
    Os.kill(pid, OsConstants.SIGTERM)
    Thread.sleep(120L)
    if (File("/proc/$pid").exists()) {
        runCatching { Os.kill(pid, OsConstants.SIGKILL) }
    }
}

fun formatStorageGb(bytes: Long): String {
    val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.1f GB", gb)
    } else {
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        String.format(Locale.US, "%.0f MB", mb)
    }
}

fun formatUptimeShort(millis: Long): String {
    val totalMin = (millis / 60_000L).coerceAtLeast(0L)
    val days = totalMin / (60L * 24L)
    val hours = (totalMin % (60L * 24L)) / 60L
    val mins = totalMin % 60L
    return when {
        days > 0L -> "${days}д ${hours}ч"
        hours > 0L -> "${hours}ч ${mins}м"
        else -> "${mins}м"
    }
}

private fun scanDeckProcesses(): List<DeckProcessInfo> {
    val myPid = Process.myPid()
    val procDir = File("/proc")
    val entries = procDir.listFiles() ?: return emptyList()
    val result = mutableListOf<DeckProcessInfo>()

    for (dir in entries) {
        val nameStr = dir.name
        if (nameStr.isEmpty() || !nameStr.all(Char::isDigit)) continue
        val pid = nameStr.toIntOrNull() ?: continue
        val cmdFile = File(dir, "cmdline")
        if (!cmdFile.canRead()) continue

        val rawCmd = runCatching { cmdFile.readBytes() }.getOrNull() ?: continue
        if (rawCmd.isEmpty()) continue
        val cmdLine = rawCmd.toString(Charsets.UTF_8)
            .replace('\u0000', ' ')
            .trim()
        if (cmdLine.isEmpty()) continue

        val comm = runCatching { File(dir, "comm").readText(Charsets.UTF_8).trim() }
            .getOrDefault("")
            .ifBlank { cmdLine.substringBefore(' ').substringAfterLast('/') }

        var rssKb = 0L
        var state = "?"
        runCatching {
            File(dir, "status").forEachLine(Charsets.UTF_8) { line ->
                when {
                    line.startsWith("VmRSS:") -> {
                        rssKb = line.removePrefix("VmRSS:").trim().substringBefore(' ').toLongOrNull() ?: 0L
                    }
                    line.startsWith("State:") -> {
                        state = line.removePrefix("State:").trim().take(1)
                    }
                }
            }
        }

        result.add(
            DeckProcessInfo(
                pid = pid,
                name = comm,
                commandLine = cmdLine,
                rssKb = rssKb,
                state = state,
                isSelf = pid == myPid
            )
        )
    }

    return result.sortedWith(
        compareBy<DeckProcessInfo> { it.isSelf }
            .thenByDescending { it.rssKb }
            .thenByDescending { it.pid }
    )
}

private fun detectLocalIpv4(): String? {
    val found = mutableListOf<Pair<Int, String>>()
    runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (ifaces.hasMoreElements()) {
            val iface = ifaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val name = iface.name.lowercase(Locale.US)
            val priority = when {
                name.startsWith("wlan") -> 1
                name.startsWith("ap") || name.startsWith("swlan") -> 2
                name.startsWith("eth") -> 3
                else -> 4
            }
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val host = addr.hostAddress ?: continue
                    if (!host.startsWith("169.254.")) found.add(priority to host)
                }
            }
        }
    }
    return found.minByOrNull { it.first }?.second
}
