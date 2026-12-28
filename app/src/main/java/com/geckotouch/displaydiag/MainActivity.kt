package com.geckotouch.displaydiag

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.system.Os
import android.system.OsConstants
import android.util.DisplayMetrics
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {
    private val darkGreen = Color.rgb(6, 125, 6)
    private val dark = Color.rgb(55, 60, 55)
    private val cream = Color.rgb(247, 249, 242)
    private var report = ""
    private lateinit var output: TextView
    private lateinit var rootLayout: LinearLayout
    private var testSurface: SurfaceView? = null
    private var testVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.statusBarColor = cream
        window.navigationBarColor = cream
        window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 16, 22, 16); setBackgroundColor(cream) }
        rootLayout = root
        root.addView(TextView(this).apply {
            text = "GECKO DISPLAY DIAGNOSTICS 0.4.0\nAmlogic T7 / DRM state, Writeback & HWC inspector"
            textSize = 23f; setTextColor(darkGreen); setTypeface(null, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Только чтение. Не изменяет параметры дисплея, sysfs или прошивку. Не использует Accessibility, MediaProjection или root."
            textSize = 14f; setTextColor(dark); setPadding(0, 8, 0, 12)
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        actions.addView(Button(this).apply { text = "СОБРАТЬ ДИАГНОСТИКУ"; setOnClickListener { runProbe() } })
        actions.addView(Button(this).apply { text = "ПОДЕЛИТЬСЯ ОТЧЁТОМ"; setOnClickListener { shareReport() } })
        actions.addView(Button(this).apply { text = "ТЕСТ OSD-СЛОЯ"; setOnClickListener { toggleSurfaceTest() } })
        root.addView(actions)
        output = TextView(this).apply {
            text = "Нажмите «СОБРАТЬ ДИАГНОСТИКУ». Версия 0.5.0 добавляет безопасный SurfaceView-тест дополнительного масштабируемого слоя и сравнение DRM/HWC-состояния."
            textSize = 14f; setTextColor(dark); setPadding(12, 12, 12, 12); setBackgroundColor(Color.WHITE)
        }
        val scroll = ScrollView(this); scroll.addView(output)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun runProbe() {
        val lines = mutableListOf<String>()
        fun section(name: String) { lines += "\n========== $name ==========" }
        section("DEVICE")
        lines += "Manufacturer: ${Build.MANUFACTURER}"
        lines += "Brand: ${Build.BRAND}"
        lines += "Model: ${Build.MODEL}"
        lines += "Device: ${Build.DEVICE}"
        lines += "Product: ${Build.PRODUCT}"
        lines += "Board: ${Build.BOARD}"
        lines += "Hardware: ${Build.HARDWARE}"
        lines += "Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        lines += "Build fingerprint: ${Build.FINGERPRINT}"

        section("DISPLAY MODES")
        val d = if (Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        d?.getRealMetrics(metrics)
        lines += "Real size: ${metrics.widthPixels} x ${metrics.heightPixels}"
        lines += "Density: ${metrics.density} (${metrics.densityDpi} dpi)"
        lines += "Refresh rate: ${d?.refreshRate ?: "unknown"} Hz"
        lines += "Rotation: ${d?.rotation ?: "unknown"}"
        if (d != null && Build.VERSION.SDK_INT >= 23) runCatching {
            lines += "Active mode: ${d.mode.physicalWidth}x${d.mode.physicalHeight}@${d.mode.refreshRate}Hz (id=${d.mode.modeId})"
            lines += "Supported modes: " + d.supportedModes.joinToString { "${it.physicalWidth}x${it.physicalHeight}@${it.refreshRate}Hz#${it.modeId}" }
        }.onFailure { lines += "Mode query error: ${it.javaClass.simpleName}" }
        // Keep external-display probing to stable public properties only.
        // Some Android vendor SDK stubs expose additional Display fields inconsistently.
        val dm = getSystemService(DISPLAY_SERVICE) as DisplayManager
        dm.displays.forEach { ext ->
            lines += "Display id=${ext.displayId}, name=${ext.name}"
        }
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        lines += "OpenGL ES requirement: 0x${am.deviceConfigurationInfo.reqGlEsVersion.toString(16)}"

        section("SYSTEM PROPERTIES")
        listOf("ro.hardware", "ro.board.platform", "ro.product.board", "ro.product.device", "ro.build.version.incremental", "ro.build.fingerprint", "ro.boot.hardware", "ro.vendor.platform", "ro.opengles.version", "ro.hardware.egl", "ro.hardware.vulkan", "vendor.hwc", "ro.soc.manufacturer", "ro.soc.model").forEach { key -> lines += "$key = ${readProperty(key)}" }

        section("KNOWN SYSFS DISPLAY NODES")
        listOf(
            "/sys/class/graphics/fb0/free_scale", "/sys/class/graphics/fb0/free_scale_axis", "/sys/class/graphics/fb0/window_axis",
            "/sys/class/graphics/fb0/scale", "/sys/class/graphics/fb0/virtual_size", "/sys/class/graphics/fb0/mode",
            "/sys/class/display/axis", "/sys/class/display/mode", "/sys/class/display/display_mode",
            "/sys/class/video/axis", "/sys/class/video/screen_mode", "/sys/module/am_vecm/parameters"
        ).forEach { lines += describePath(File(it)) }

        section("DISCOVERED DISPLAY / OSD / DRM NODES")
        val roots = listOf("/sys/class/graphics", "/sys/class/display", "/sys/class/video", "/sys/class/drm", "/sys/devices/platform")
        val interesting = Regex("(?i)(scale|axis|window|osd|plane|display|mode|blend|crop|free|size|position|transform|rotation|fb[0-9])")
        val seen = linkedSetOf<String>()
        roots.forEach { rootPath ->
            val root = File(rootPath)
            if (!root.exists() || !root.canRead()) lines += "$rootPath: ROOT_NOT_VISIBLE_OR_NOT_READABLE"
            else scanTree(root, 0, 3, 500, interesting, seen).forEach { lines += it }
        }
        lines += "Unique scanned entries: ${seen.size}; depth <= 3; per-root budget <= 500."

        section("DISPLAY ACCESS / OWNERSHIP PROBE")
        val accessPaths = listOf(
            "/sys/class/graphics", "/sys/class/display", "/sys/class/video",
            "/sys/class/drm", "/sys/kernel/debug/dri", "/dev/dri", "/dev/graphics",
            "/dev/amvideo", "/dev/ion", "/dev/dma_heap",
            "/sys/class/video/axis", "/sys/class/video/screen_mode",
            "/sys/class/video/hscaler_8tap_en", "/sys/class/video/pre_hscaler_rate",
            "/sys/class/video/pre_vscaler_rate", "/sys/class/video/axis_pip",
            "/sys/class/video/axis_pip2", "/sys/class/video/crop",
            "/sys/class/video/force_pre_scaler", "/sys/class/drm/card0",
            "/sys/class/drm/renderD128", "/dev/dri/card0", "/dev/dri/renderD128"
        )
        accessPaths.forEach { lines += describeAccess(File(it)) }

        section("DRM CONNECTOR / PLANE SYSFS DETAILS")
        val drmRoot = File("/sys/class/drm")
        if (drmRoot.isDirectory && drmRoot.canRead()) {
            drmRoot.listFiles()?.sortedBy { it.name }?.forEach { entry ->
                if (entry.name.startsWith("card") && entry.isDirectory) {
                    lines += "OBJECT ${entry.name}: ${if (entry.name.contains("-")) "connector candidate" else "card/device"}"
                    listOf("status", "enabled", "dpms", "modes", "mode", "uevent", "name", "type", "type_id", "scale").forEach { attr ->
                        val f = File(entry, attr)
                        if (f.exists()) lines += "  ${f.path}: ${if (f.canRead()) runCatching { f.readText().trim().take(500) }.getOrElse { "READ_ERROR:${it.javaClass.simpleName}" } else "NOT_READABLE"}"
                    }
                }
            }
        } else {
            lines += "/sys/class/drm: NOT_VISIBLE_OR_NOT_READABLE"
        }
        lines += "Note: standard sysfs connector attributes do not enumerate DRM planes or prove that Android composition can be scaled."

        section("DRM DEVICE OPEN TEST (OPEN/CLOSE ONLY; NO IOCTL / NO WRITE)")
        listOf("/dev/dri/card0", "/dev/dri/renderD128", "/dev/amvideo").forEach { path ->
            lines += probeDeviceOpen(File(path))
        }
        lines += "Successful open only confirms that the process can obtain a file descriptor. It does NOT prove modeset, plane, or full-screen control permission."

        section("DRM CAPABILITIES / CONNECTORS / PLANES / WRITEBACK")
        lines += try { NativeDrmProbe.runNative() } catch (e: Throwable) { "Native DRM probe unavailable: ${e.javaClass.simpleName}: ${e.message}" }

        section("DRM NODE DETAILS")
        listOf("/dev/dri", "/sys/class/drm").forEach { dirPath ->
            val dir = File(dirPath)
            lines += "$dirPath: " + if (dir.isDirectory && dir.canRead()) {
                val entries = dir.listFiles()?.sortedBy { it.name }.orEmpty()
                if (entries.isEmpty()) "EMPTY_OR_FILTERED" else entries.joinToString("\n") { describeAccess(it) }
            } else "NOT_VISIBLE_OR_NOT_READABLE"
        }

        section("DISPLAY DEVICE / DEBUG PATHS")
        listOf("/sys/kernel/debug/dri", "/sys/kernel/debug", "/sys/class/drm", "/dev/dri", "/dev/graphics", "/dev/amvideo", "/dev/ion", "/dev/dma_heap").forEach { path ->
            val f = File(path)
            lines += "$path: " + when {
                !f.exists() -> "NOT_FOUND_OR_HIDDEN"
                !f.canRead() -> "EXISTS_BUT_NOT_READABLE"
                f.isDirectory -> "DIRECTORY; entries=${f.list()?.take(40)?.joinToString() ?: "unavailable"}"
                else -> "EXISTS (file=${f.isFile})"
            }
        }

        section("DRM / HWC STATE SNAPSHOT (READ-ONLY)")
        val statePaths = listOf(
            "/sys/kernel/debug/dri/0/state", "/sys/kernel/debug/dri/0/clients",
            "/sys/kernel/debug/dri/0/name", "/sys/kernel/debug/dri/128/state",
            "/sys/kernel/debug/dri/128/clients", "/sys/kernel/debug/dri/128/name",
            "/sys/kernel/debug/dri/0/framebuffer", "/sys/kernel/debug/dri/0/framebuffers"
        )
        statePaths.forEach { path ->
            val f = File(path)
            lines += if (!f.exists()) "$path: NOT_FOUND_OR_HIDDEN" else if (!f.canRead()) "$path: EXISTS_BUT_NOT_READABLE" else
                "$path: " + runCatching { f.readText().take(12000).ifBlank { "(empty)" } }.getOrElse { "READ_ERROR: ${it.javaClass.simpleName}: ${it.message}" }
        }
        section("WRITEBACK CONNECTOR SYSFS SNAPSHOT (READ-ONLY)")
        val wb = File("/sys/class/drm")
        if (wb.isDirectory && wb.canRead()) wb.listFiles()?.filter { it.name.contains("Writeback", true) }?.forEach { connector ->
            lines += "WRITEBACK OBJECT: ${connector.name}"
            connector.listFiles()?.sortedBy { it.name }?.forEach { attr ->
                if (attr.isFile) lines += "  ${attr.name}: " + if (attr.canRead()) runCatching { attr.readText().trim().take(2000).ifBlank { "(empty)" } }.getOrElse { "READ_ERROR: ${it.javaClass.simpleName}" } else "NOT_READABLE"
            }
        }
        section("AMLOGIC SCALER INTERFACE INVENTORY (READ-ONLY)")
        listOf("/sys/class/video", "/sys/class/display").forEach { dirPath ->
            val dir = File(dirPath)
            if (dir.isDirectory && dir.canRead()) dir.listFiles()?.filter { Regex("(?i)(axis|scale|crop|screen_mode|window|pip|blend|position)").containsMatchIn(it.name) }?.sortedBy { it.name }?.forEach { f ->
                lines += "${f.path}: " + if (f.canRead()) runCatching { f.readText().trim().take(1000).ifBlank { "(empty)" } }.getOrElse { "READ_ERROR: ${it.javaClass.simpleName}" } else "NOT_READABLE"
            }
        }

        section("PERMISSIONS / LIMITATIONS")
        lines += "App UID: ${android.os.Process.myUid()}"
        lines += "No root access requested. No sysfs writes performed."
        lines += "Ordinary-app UID only. No privileged shell commands, dumpsys, hidden SurfaceFlinger APIs or vendor HAL calls."
        lines += "NOT_FOUND_OR_HIDDEN means the path is not visible to this app; it does not prove the kernel/HAL lacks the feature. SELinux may hide nodes."
        report = "GECKO DISPLAY DIAGNOSTICS 0.5.0\nGenerated: ${java.util.Date()}\n" + lines.joinToString("\n")
        output.text = report
    }

    private fun toggleSurfaceTest() {
        if (testVisible) {
            testSurface?.let { rootLayout.removeView(it) }
            testSurface = null
            testVisible = false
            report += "\\n\\n========== SURFACEVIEW OSD CANDIDATE TEST: AFTER HIDE ==========\\n" + readDrmStateForTest()
            output.text = report
            return
        }
        report = "GECKO DISPLAY DIAGNOSTICS 0.5.0\\nGenerated: ${java.util.Date()}\\n" +
            "========== SURFACEVIEW OSD CANDIDATE TEST: BEFORE SHOW ==========\\n" + readDrmStateForTest()
        val surface = SurfaceView(this)
        surface.setZOrderOnTop(false)
        surface.holder.setFormat(android.graphics.PixelFormat.RGBA_8888)
        surface.holder.setFixedSize(640, 360)
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) { drawTestPattern(holder) }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { drawTestPattern(holder) }
            override fun surfaceDestroyed(holder: SurfaceHolder) {}
        })
        val params = LinearLayout.LayoutParams(1280, 720)
        params.gravity = Gravity.CENTER_HORIZONTAL
        rootLayout.addView(surface, 3, params)
        testSurface = surface
        testVisible = true
        output.text = "Тестовый SurfaceView показан в окне 1280×720 с буфером 640×360. Это обычный Android-слой; прямые DRM/OSD-команды не выполняются. Снимок HWC будет добавлен через секунду. Нажмите «ТЕСТ OSD-СЛОЯ» повторно, чтобы убрать слой и записать контрольный снимок."
        Handler(Looper.getMainLooper()).postDelayed({
            if (testVisible) {
                report += "\\n\\n========== SURFACEVIEW OSD CANDIDATE TEST: WHILE VISIBLE ==========\\n" + readDrmStateForTest()
                report += "\\n\\nTEST CONFIG: SurfaceView buffer=640x360; destination=1280x720; scaling requested through public Android SurfaceView sizing; no DRM ioctls for modeset/plane assignment and no sysfs writes."
                output.text = "Снимок состояния во время показа слоя добавлен в отчёт. Уберите тестовый слой повторным нажатием, чтобы получить контрольный снимок после скрытия."
            }
        }, 1200)
    }

    private fun drawTestPattern(holder: SurfaceHolder) {
        val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.drawColor(Color.rgb(20, 35, 55))
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            paint.color = Color.WHITE
            paint.textSize = 34f
            canvas.drawText("GECKO OSD / SURFACEVIEW TEST", 28f, 52f, paint)
            paint.color = Color.rgb(0, 220, 180)
            canvas.drawRect(RectF(20f, 80f, w - 20f, h - 20f), paint.apply { style = Paint.Style.STROKE; strokeWidth = 5f })
            paint.style = Paint.Style.FILL
            for (i in 1..7) {
                val x = w * i / 8f
                val y = h * i / 8f
                paint.color = if (i % 2 == 0) Color.YELLOW else Color.CYAN
                canvas.drawLine(x, 90f, x, h - 30f, paint)
                canvas.drawLine(30f, y, w - 30f, y, paint)
            }
            paint.color = Color.WHITE
            paint.textSize = 24f
            canvas.drawText("640x360 buffer -> 1280x720 view", 34f, h - 42f, paint)
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    private fun readDrmStateForTest(): String {
        val paths = listOf("/sys/kernel/debug/dri/0/state", "/sys/kernel/debug/dri/0/clients", "/sys/kernel/debug/dri/0/name")
        return paths.joinToString("\\n") { path ->
            val f = File(path)
            "$path: " + if (!f.exists()) "NOT_FOUND_OR_HIDDEN" else if (!f.canRead()) "EXISTS_BUT_NOT_READABLE" else
                runCatching { f.readText().take(16000).ifBlank { "(empty)" } }.getOrElse { "READ_ERROR: ${it.javaClass.simpleName}: ${it.message}" }
        }
    }

    private fun probeDeviceOpen(file: File): String {
        if (!file.exists()) return "${file.path}: NOT_FOUND_OR_HIDDEN"
        fun attempt(flags: Int): String {
            return try {
                val fd = Os.open(file.absolutePath, flags, 0)
                Os.close(fd)
                "SUCCESS"
            } catch (e: Exception) {
                val detail = if (e is android.system.ErrnoException) "errno=${e.errno}" else e.javaClass.simpleName
                "FAILED($detail)"
            }
        }
        val readOnly = attempt(OsConstants.O_RDONLY or OsConstants.O_CLOEXEC)
        val readWrite = attempt(OsConstants.O_RDWR or OsConstants.O_CLOEXEC)
        return "${file.path}: open(O_RDONLY)=$readOnly; open(O_RDWR)=$readWrite; descriptor closed immediately"
    }

    private fun describeAccess(f: File): String {
        if (!f.exists()) return "${f.path}: NOT_FOUND_OR_HIDDEN"
        val stat = runCatching { Os.stat(f.absolutePath) }.getOrNull()
        val mode = stat?.st_mode?.let { "0${Integer.toOctalString(it and 0xFFF)}" } ?: "unavailable"
        val owner = stat?.let { "uid=${it.st_uid}, gid=${it.st_gid}, mode=$mode" } ?: "owner/mode unavailable"
        val kind = when { f.isDirectory -> "directory"; f.isFile -> "file"; else -> "node/other" }
        val read = runCatching { f.canRead() }.getOrDefault(false)
        val write = runCatching { f.canWrite() }.getOrDefault(false)
        val content = if (f.isFile && read) runCatching { f.readText().trim().take(180) }.getOrElse { "READ_ERROR:${it.javaClass.simpleName}" } else "not read"
        return "${f.path}: $kind; $owner; appReadable=$read; appWritable=$write; value=$content"
    }

    private fun describePath(f: File): String {
        val state = when {
            !f.exists() -> "NOT_FOUND_OR_HIDDEN"
            f.isDirectory -> "DIRECTORY; entries=${f.list()?.take(30)?.joinToString() ?: "unavailable"}"
            !f.canRead() -> "EXISTS_BUT_NOT_READABLE"
            else -> "READABLE: ${runCatching { f.readText().trim().take(350) }.getOrElse { "READ_ERROR: ${it.javaClass.simpleName}" }}"
        }
        return "${f.path}\n  $state"
    }

    private fun scanTree(root: File, depth: Int, maxDepth: Int, budget: Int, pattern: Regex, seen: MutableSet<String>): List<String> {
        val result = mutableListOf<String>()
        if (depth > maxDepth || seen.size >= budget || !root.canRead()) return result
        val children = runCatching { root.listFiles()?.sortedBy { it.name } }.getOrNull() ?: return result
        for (child in children) {
            if (seen.size >= budget) break
            if (!seen.add(child.path)) continue
            if (pattern.containsMatchIn(child.name)) result += describePath(child)
            val isLink = runCatching { java.nio.file.Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
            if (child.isDirectory && depth < maxDepth && !isLink) result += scanTree(child, depth + 1, maxDepth, budget, pattern, seen)
        }
        return result
    }

    private fun readProperty(key: String): String = try {
        val process = Runtime.getRuntime().exec(arrayOf("/system/bin/getprop", key))
        val value = process.inputStream.bufferedReader().use { it.readText().trim() }
        process.waitFor()
        value.ifBlank { "(empty / unavailable)" }
    } catch (e: Exception) { "UNAVAILABLE: ${e.javaClass.simpleName}" }

    private fun shareReport() {
        if (report.isBlank()) runProbe()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Gecko Display Diagnostics 0.4.0"); putExtra(Intent.EXTRA_TEXT, report)
        }
        startActivity(Intent.createChooser(intent, "Отправить диагностический отчёт"))
    }
}
