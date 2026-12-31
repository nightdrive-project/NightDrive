package org.nightdrive.unitinfo

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.MediaCodecList
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.InputDevice
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the app reads, in one place. Reading only: nothing on the unit is changed. */
class Collector(private val activity: Activity) {
    fun collect(unit: String, screen: String, car: String, mcu: String): Report {
        val items = mutableListOf(Item("Unit", unit), Item("Screen size", screen), Report.item("Car", car))
        group(items, "Your answers") {}
        group(items, "Screen", ::display); group(items, "System", ::system); group(items, "Hardware") { it += Report.item("MCU version", mcu); hardware(it) }; group(items, "Factory apps", ::factoryApps)
        return Report(BuildConfig.VERSION_NAME, items)
    }

    /** Runs [read] and puts everything that has no heading yet under [name]. */
    private fun group(items: MutableList<Item>, name: String, read: (MutableList<Item>) -> Unit) { read(items); items.replaceAll { if (it.group.isEmpty()) it.copy(group = name) else it } }

    @Suppress("DEPRECATION")
    private fun display(out: MutableList<Item>) {
        val d = activity.windowManager.defaultDisplay
        val m = DisplayMetrics().also { d.getRealMetrics(it) }
        out += Item("Screen pixels", "${m.widthPixels}x${m.heightPixels}")
        out += Item("Screen density", "${m.densityDpi} (${m.xdpi.roundToInt()}x${m.ydpi.roundToInt()} dpi)")
        out += Item("Text size", String.format(Locale.ROOT, "%.2f", activity.resources.configuration.fontScale))
        out += Item("Screen modes", d.supportedModes.joinToString { "${it.physicalWidth}x${it.physicalHeight} ${it.refreshRate.roundToInt()} Hz" }.let(Report::clean))
        val insets = activity.window.decorView.rootWindowInsets
        val cutout = if (Build.VERSION.SDK_INT >= 29) d.cutout else insets?.displayCutout      // the display's own, also when the window lies below it
        out += Item("System bars (l t r b)", insets?.let { "${it.stableInsetLeft} ${it.stableInsetTop} ${it.stableInsetRight} ${it.stableInsetBottom}" } ?: Report.NOT_READABLE)
        out += Item("Screen cutout", cutout?.boundingRects?.joinToString { it.toShortString() }?.let(Report::clean) ?: "none")
    }

    private fun system(out: MutableList<Item>) {
        out += Item("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), patch ${Build.VERSION.SECURITY_PATCH}")
        out += Report.item("Firmware", Build.DISPLAY)
        out += Report.item("Model", "${Build.MANUFACTURER}, ${Build.MODEL}, ${Build.DEVICE}")
        out += Report.item("Board", "${Build.BOARD}, ${Build.HARDWARE}, ${prop("ro.board.platform") ?: "-"}")
        out += Report.item("Processor", Build.SUPPORTED_ABIS.joinToString(" "))
        val mem = ActivityManager.MemoryInfo().also { (activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
        out += Item("Memory", "${(mem.totalMem / 1_000_000.0).roundToInt()} MB")
        out += Report.item("Update slot", prop("ro.boot.slot_suffix") ?: "none")
        out += Report.item("Kernel", System.getProperty("os.version"))
    }

    private fun hardware(out: MutableList<Item>) {
        out += Report.item("Main chip", if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else runCatching { File("/proc/cpuinfo").useLines { l -> l.first { it.startsWith("Hardware") }.substringAfter(':') } }.getOrNull())
        out += Report.item("Module firmware", Build.getRadioVersion()?.substringBefore(','))
        out += Report.item("Storage", runCatching { "${StatFs(activity.filesDir.path).totalBytes / 1_000_000_000}GB for apps" }.getOrNull())
        out += Report.item("Touch chip", InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.filter { it.supportsSource(InputDevice.SOURCE_TOUCHSCREEN) && !it.isVirtual }.joinToString { it.name })
        out += Report.item("Cameras", runCatching { (activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager).cameraIdList.size.toString() }.getOrNull())
        out += Report.item("Video decoders", runCatching { decoders() }.getOrNull())
        out += Report.item("i2c ports", names("/dev", "i2c-"))
        out += Report.item("Sound chip", prop("ro.audioIc.type"))
        out += Report.item("Unit type", prop("persist.sys.UnitType"))
        out += Report.item("Bluetooth type", prop("persist.sys.bluetooth.type"))
        out += Item("Camera types", listOf("reverse" to "persist.bc.cam.model", "recorder" to "persist.dvr.cam.model", "360" to "persist.PanoramicSelection").joinToString { (n, p) -> "$n ${prop(p) ?: "-"}" })
        out += Report.item("Microphone", prop("persist.hcsetting.mic") ?: "-")
        out += Report.item("360 app", runCatching { Settings.System.getString(activity.contentResolver, "sys_has_360app") }.getOrNull())
        templates(out)
    }

    /**
     * The factory's config templates, the same on every unit with this firmware: their names say which hardware it was made for. The unit's OWN config is not
     * read; a few of its hardware choices are also public system properties, listed above.
     */
    private fun templates(out: MutableList<Item>) {
        val files = listOf("/system/andrich/config", "/vendor/andrich").firstNotNullOfOrNull { d -> runCatching { File(d).listFiles { f -> f.name.startsWith("FactoryConfig_") }?.sortedBy { it.name }?.ifEmpty { null } }.getOrNull() }.orEmpty()
        out += Report.item("Templates", files.joinToString(" ") { it.name.removePrefix("FactoryConfig_").removeSuffix(".xml") })
        val own = files.firstOrNull { it.name.contains("_ad", true) } ?: files.firstOrNull()
        out += Report.item("Template version", runCatching { Regex("<item id=\"2\">.*?<value>([^<]*)</value>", RegexOption.DOT_MATCHES_ALL).find(own!!.readText())!!.groupValues[1] }.getOrNull())
    }

    /** The chip's own decoders for the two formats phone projection uses, with the frame rate each promises at this screen's width. */
    private fun decoders(): String = listOf("H.264" to "video/avc", "H.265" to "video/hevc").joinToString { (label, type) ->
        val chip = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { c -> !c.isEncoder && !c.name.contains("google", true) && !c.name.startsWith("c2.android") && c.supportedTypes.any { it.equals(type, true) } }
        val fps = chip?.let { runCatching { it.getCapabilitiesForType(type).videoCapabilities.getSupportedFrameRatesFor(1920, 720).upper.roundToInt() }.getOrNull() }
        "$label ${if (chip == null) "no" else fps?.let { "$it fps" } ?: "yes"}"
    }

    private fun factoryApps(out: MutableList<Item>) {
        for (p in FACTORY_APPS) {
            val v = runCatching { activity.packageManager.getPackageInfo(p, 0).versionName ?: "no version" }.getOrDefault("not installed")
            out += Item(p.removePrefix("com."), Report.clean(v))
        }
    }

    private fun names(dir: String, prefix: String): String? = runCatching { File(dir).list()?.filter { it.startsWith(prefix) }?.sorted()?.joinToString(" ") }.getOrNull()

    /** A public system property (what `getprop` shows). Only the ones named in this file are asked for. */
    private fun prop(name: String): String? = runCatching {
        (Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as String).ifEmpty { null }
    }.getOrNull()

    companion object {
        /** The same list as <queries> in the manifest. */
        val FACTORY_APPS = listOf("com.hc.maincontroller", "com.hc.audimmi", "com.hc.backcar", "com.hc.bluetooth", "com.hc.ahd_dvr", "com.hc.ahdrearview", "com.zjinnova.zlink",
            "com.mct.luxurycar.setting", "com.mct.audiosetting", "com.mct.luxurycar.alert", "james.dsp", "com.baony.avm360", "com.rsnav.diplay.s3")
    }
}
