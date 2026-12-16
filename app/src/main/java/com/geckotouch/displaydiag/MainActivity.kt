package com.geckotouch.displaydiag

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {
    private val green = Color.rgb(96, 216, 18)
    private val darkGreen = Color.rgb(6, 125, 6)
    private val dark = Color.rgb(55, 60, 55)
    private val cream = Color.rgb(247, 249, 242)
    private var report = ""
    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.statusBarColor = cream
        window.navigationBarColor = cream
        window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 16, 22, 16)
            setBackgroundColor(cream)
        }
        root.addView(TextView(this).apply {
            text = "GECKO DISPLAY DIAGNOSTICS 0.1\nAmlogic / Android display probe"
            textSize = 23f; setTextColor(darkGreen); setTypeface(null, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Только чтение. Приложение не изменяет параметры дисплея, sysfs или прошивку. Accessibility и MediaProjection не используются."
            textSize = 14f; setTextColor(dark); setPadding(0, 8, 0, 12)
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        actions.addView(Button(this).apply { text = "СОБРАТЬ ДИАГНОСТИКУ"; setOnClickListener { runProbe() } })
        actions.addView(Button(this).apply { text = "ПОДЕЛИТЬСЯ ОТЧЁТОМ"; setOnClickListener { shareReport() } })
        root.addView(actions)
        output = TextView(this).apply {
            text = "Нажмите «СОБРАТЬ ДИАГНОСТИКУ».\n\nБудут проверены доступные системные свойства, характеристики дисплея и наличие известных интерфейсов Amlogic: free_scale, free_scale_axis, window_axis."
            textSize = 14f; setTextColor(dark); setPadding(12, 12, 12, 12); setBackgroundColor(Color.WHITE)
        }
        val scroll = ScrollView(this)
        scroll.addView(output)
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

        section("DISPLAY")
        val display = if (Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display?.getRealMetrics(metrics)
        lines += "Real size: ${metrics.widthPixels} x ${metrics.heightPixels}"
        lines += "Density: ${metrics.density} (${metrics.densityDpi} dpi)"
        lines += "Refresh rate: ${display?.refreshRate ?: "unknown"} Hz"
        lines += "Rotation: ${display?.rotation ?: "unknown"}"
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        lines += "OpenGL ES requirement reported by system: ${am.deviceConfigurationInfo.reqGlEsVersion.toString(16)}"

        section("SYSTEM PROPERTIES (getprop)")
        val propertyKeys = listOf("ro.hardware", "ro.board.platform", "ro.product.board", "ro.product.device", "ro.build.version.incremental", "ro.build.fingerprint", "ro.boot.hardware", "ro.vendor.platform", "ro.opengles.version")
        propertyKeys.forEach { key -> lines += "$key = ${readProperty(key)}" }

        section("AMLOGIC / DISPLAY SYSFS READ-ONLY PROBES")
        val paths = listOf(
            "/sys/class/graphics/fb0/free_scale",
            "/sys/class/graphics/fb0/free_scale_axis",
            "/sys/class/graphics/fb0/window_axis",
            "/sys/class/graphics/fb0/scale", "/sys/class/graphics/fb0/virtual_size",
            "/sys/class/display/axis", "/sys/class/display/mode", "/sys/class/display/display_mode",
            "/sys/class/video/axis", "/sys/class/video/screen_mode",
            "/sys/class/graphics/fb0/mode", "/sys/class/graphics/fb0/name",
            "/sys/module/am_vecm/parameters", "/sys/class/amlvideo", "/sys/class/aml_media"
        )
        paths.forEach { path ->
            val f = File(path)
            val state = when {
                !f.exists() -> "NOT_FOUND"
                f.isDirectory -> "DIRECTORY (listing not attempted)"
                !f.canRead() -> "EXISTS_BUT_NOT_READABLE"
                else -> "READABLE: ${runCatching { f.readText().trim().take(500) }.getOrElse { "READ_ERROR: ${it.javaClass.simpleName}" }}"
            }
            lines += "$path\n  $state"
        }

        section("PERMISSIONS / LIMITATIONS")
        lines += "App UID: ${android.os.Process.myUid()}"
        lines += "No root access requested. No sysfs writes performed."
        lines += "This report only shows nodes visible to an ordinary application. Missing/unreadable nodes do not prove that the kernel lacks the feature."
        lines += "dumpsys, SurfaceFlinger internals, vendor HAL and protected nodes are not queried by this APK."

        report = "GECKO DISPLAY DIAGNOSTICS 0.1\nGenerated: ${java.util.Date()}\n" + lines.joinToString("\n")
        output.text = report
    }

    private fun readProperty(key: String): String = try {
        val process = Runtime.getRuntime().exec(arrayOf("/system/bin/getprop", key))
        val value = process.inputStream.bufferedReader().use { it.readText().trim() }
        process.waitFor()
        value.ifBlank { "(empty / unavailable)" }
    } catch (e: Exception) { "UNAVAILABLE: ${e.javaClass.simpleName}" }

    private fun shareReport() {
        if (report.isBlank()) { runProbe() }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Gecko Display Diagnostics 0.1")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        startActivity(Intent.createChooser(intent, "Отправить диагностический отчёт"))
    }
}
