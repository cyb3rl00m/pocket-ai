package com.pocketai.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.io.File

enum class Fit(val label: String) {
    GREAT("Runs great"),
    OK("Runs OK"),
    TOO_BIG("Too heavy for this phone"),
}

data class DeviceProfile(
    val totalRamBytes: Long,
    val cores: Int,
    val maxFreqGHz: Double,
    val chip: String,
    val hasDotProd: Boolean,
    val hasI8mm: Boolean,
) {
    val ramGB: Double get() = totalRamBytes / 1_073_741_824.0

    /** CPU strength 0.5..1.0 — slow or old cores get a smaller model budget. */
    val cpuFactor: Double
        get() {
            var f = 1.0
            if (!hasDotProd) f -= 0.3
            if (maxFreqGHz in 0.1..2.2) f -= 0.15
            if (cores < 6) f -= 0.1
            return f.coerceIn(0.5, 1.0)
        }

    /**
     * Largest GGUF file we let this phone run. The model plus its KV cache must sit in RAM next to
     * Android and other apps, so we take ~45% of RAM, scaled down for weak CPUs.
     */
    val maxModelBytes: Long get() = (totalRamBytes * 0.45 * cpuFactor).toLong()

    /** Roughly 0.6 bytes per parameter at 4-bit quantization. */
    val maxParamsB: Double get() = maxModelBytes / 0.6e9

    val contextTokens: Int
        get() = when {
            ramGB >= 11 -> 8192
            ramGB >= 7 -> 4096
            else -> 2048
        }

    /** Big cores only; using the little cores too makes generation slower, not faster. */
    val threads: Int get() = (cores / 2).coerceIn(2, 6)

    val tierName: String
        get() = when {
            maxModelBytes >= 4_500_000_000 -> "Flagship"
            maxModelBytes >= 2_500_000_000 -> "High-end"
            maxModelBytes >= 1_200_000_000 -> "Mid-range"
            else -> "Entry"
        }

    fun fit(fileBytes: Long): Fit = when {
        fileBytes <= maxModelBytes * 0.6 -> Fit.GREAT
        fileBytes <= maxModelBytes -> Fit.OK
        else -> Fit.TOO_BIG
    }
}

/** Reads RAM and CPU facts once, silently, at app start. */
object DeviceScanner {
    fun scan(context: Context): DeviceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val cpuinfo = runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("")
        val features = Regex("(?m)^Features\\s*:\\s*(.*)$").findAll(cpuinfo)
            .flatMap { it.groupValues[1].split(' ') }.toSet()
        val maxKHz = (0 until 16).mapNotNull { i ->
            runCatching {
                File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
            }.getOrNull()
        }.maxOrNull() ?: 0L
        val chip = if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL != Build.UNKNOWN) {
            "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}"
        } else {
            Build.HARDWARE
        }
        return DeviceProfile(
            totalRamBytes = mi.totalMem,
            cores = Runtime.getRuntime().availableProcessors(),
            maxFreqGHz = maxKHz / 1_000_000.0,
            chip = chip,
            hasDotProd = "asimddp" in features || features.isEmpty(), // unreadable cpuinfo: assume modern core
            hasI8mm = "i8mm" in features,
        )
    }
}
