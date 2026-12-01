package com.campusglass.ui.theme
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.toArgb

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

/**
 * 外观与个性化偏好（设置页可改，持久化）：
 * 主题模式（跟随系统/浅色/深色）· 主题色（7推荐+系统+自定义调色盘）·
 * 亚克力开关 · 底栏液态玻璃 · 自定义背景（含裁切模式）· 课表字号/周末列。
 */
object ThemePrefs {

    enum class ThemeMode { SYSTEM, LIGHT, DARK }
    enum class BgCrop { CENTER, TOP, BOTTOM, FIT_WIDTH }

    /**
     * v6.6：课表格子里显示哪几行内容。
     *
     * [All] 课名 + 地点 + 教师（默认）· [NameLocation] 课名 + 地点（不要教师）·
     * [NameOnly] 只放课名（字更大，一节课就看得清是什么课）
     */
    enum class CellContent { All, NameLocation, NameOnly }

    val themeMode = mutableStateOf(ThemeMode.SYSTEM)   // 深色模式三态
    val acrylicEnabled = mutableStateOf(true)          // 全局亚克力开关
    val liquidGlassEnabled = mutableStateOf(true)      // 底栏液态玻璃（v5.6，默认开）

    /** 0=系统主题色(动态) 1..7=推荐色 8=自定义(调色盘) */
    val themeColorIndex = mutableIntStateOf(0)
    val customColor = mutableStateOf(Color(0xFF3B5BFF))
    val colorStyle = mutableIntStateOf(0)          // 色彩风格：0 标准 / 1 鲜艳 / 2 柔和（小米色彩风格风格）
    val colorTemp = mutableFloatStateOf(0f)        // 色温：-20(冷) ~ +20(暖)

    val bgImagePath = mutableStateOf("")
    val bgCropMode = mutableStateOf(BgCrop.CENTER)
    val bgNonce = mutableIntStateOf(0)                 // 换图时+1，强制刷新缓存

    /** 课表字号（v6.6）：格子里的字直接按 sp 走，8~16、步进 0.5，默认 10（比旧「中」11sp 小一号） */
    val scheduleFontSp = mutableFloatStateOf(10f)

    /** 课表格子放多少内容（v6.6）：All 课名+地点+教师 / NameLocation 课名+地点 / NameOnly 只放课名 */
    val cellContent = mutableStateOf(CellContent.All)
    val showWeekend = mutableStateOf(true)

    val THEME_COLORS = listOf(
        "蓝" to Color(0xFF2962FF),
        "紫" to Color(0xFF7C4DFF),
        "绿" to Color(0xFF00897B),
        "橙" to Color(0xFFEF6C00),
        "红" to Color(0xFFD32F2F),
        "青" to Color(0xFF0097A7),
        "粉" to Color(0xFFE91E63),
    )

    private fun prefs(c: Context) = c.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        themeMode.value = runCatching {
            ThemeMode.valueOf(p.getString("themeMode", "SYSTEM") ?: "SYSTEM")
        }.getOrDefault(ThemeMode.SYSTEM)
        acrylicEnabled.value = p.getBoolean("acrylic", true)
        liquidGlassEnabled.value = p.getBoolean("liquidBar", true)
        themeColorIndex.value = p.getInt("colorIdx", 0).coerceIn(0, 8)
        customColor.value = Color(p.getLong("customColor", 0xFF3B5BFFL).toInt())   // ARGB Int 约定（P0-3）
        colorStyle.value = p.getInt("colorStyle", 0).coerceIn(0, 2)
        colorTemp.value = p.getFloat("colorTemp", 0f).coerceIn(-20f, 20f)
        bgImagePath.value = p.getString("bgImage", "") ?: ""
        bgCropMode.value = runCatching {
            BgCrop.valueOf(p.getString("bgCrop", "CENTER") ?: "CENTER")
        }.getOrDefault(BgCrop.CENTER)
        // v6.6：字号由三档（fontScale 0/1/2）改为连续 sp。
        // 老用户按 旧小9 / 旧中11 / 旧大13 迁移一次；迁移后只认新 key，
        // 否则用户把字号调成 9 会被遗留的旧档位又盖回去。
        scheduleFontSp.value = (
            when {
                p.contains("scheduleFontSp") -> p.getFloat("scheduleFontSp", 10f)
                p.contains("fontScale") -> when (p.getInt("fontScale", 1)) {
                    0 -> 9f
                    2 -> 13f
                    else -> 11f
                }
                else -> 10f
            }
            ).coerceIn(8f, 16f)
        cellContent.value = runCatching {
            CellContent.valueOf(p.getString("cellContent", "All") ?: "All")
        }.getOrDefault(CellContent.All)
        showWeekend.value = p.getBoolean("showWeekend", true)
    }

    fun setThemeMode(c: Context, m: ThemeMode) {
        themeMode.value = m
        prefs(c).edit().putString("themeMode", m.name).apply()
    }

    fun setAcrylic(c: Context, on: Boolean) {
        acrylicEnabled.value = on
        prefs(c).edit().putBoolean("acrylic", on).apply()
    }

    /** 底栏液态玻璃（v5.6）：关掉后底栏退回纯色面板 */
    fun setLiquidGlass(c: Context, on: Boolean) {
        liquidGlassEnabled.value = on
        prefs(c).edit().putBoolean("liquidBar", on).apply()
    }

    fun setColorIndex(c: Context, idx: Int) {
        themeColorIndex.value = idx.coerceIn(0, 8)
        prefs(c).edit().putInt("colorIdx", themeColorIndex.value).apply()
    }

    fun setCustomColor(c: Context, color: Color) {
        customColor.value = color
        themeColorIndex.value = 8
        prefs(c).edit()
            .putLong("customColor", color.toArgb().toLong())   // 存 ARGB Int（P0-3）
            .putInt("colorIdx", 8)
            .apply()
    }

    fun setBgImage(c: Context, path: String) {
        bgImagePath.value = path
        bgNonce.value = bgNonce.value + 1
        prefs(c).edit().putString("bgImage", path).apply()
    }

    fun setBgCrop(c: Context, crop: BgCrop) {
        bgCropMode.value = crop
        bgNonce.value = bgNonce.value + 1
        prefs(c).edit().putString("bgCrop", crop.name).apply()
    }

    /** v6.6：设置课表字号（按 0.5 步进取整，夹在 8~16） */
    fun setScheduleFontSp(c: Context, sp: Float) {
        val v = (kotlin.math.round(sp * 2f) / 2f).coerceIn(8f, 16f)
        scheduleFontSp.value = v
        prefs(c).edit().putFloat("scheduleFontSp", v).apply()
    }

    /** v6.6：设置课表格子显示内容 */
    fun setCellContent(c: Context, v: CellContent) {
        cellContent.value = v
        prefs(c).edit().putString("cellContent", v.name).apply()
    }

    fun setColorStyle(c: Context, v: Int) {
        colorStyle.value = v.coerceIn(0, 2)
        prefs(c).edit().putInt("colorStyle", colorStyle.value).apply()
    }

    fun setColorTemp(c: Context, v: Float) {
        colorTemp.value = v.coerceIn(-20f, 20f)
        prefs(c).edit().putFloat("colorTemp", colorTemp.value).apply()
    }

    fun setShowWeekend(c: Context, on: Boolean) {
        showWeekend.value = on
        prefs(c).edit().putBoolean("showWeekend", on).apply()
    }
}
