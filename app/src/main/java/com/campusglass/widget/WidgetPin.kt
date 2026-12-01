package com.campusglass.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.campusglass.MainActivity

/**
 * 桌面小部件的「一键添加」与引导状态（v6.6）。
 *
 * requestPinAppWidget 从 Android 8 起就有，但不是每套桌面都实现（第三方 launcher 常不实现），
 * 所以这里统一返回 Boolean，失败时由调用方给「手动添加」的指路文案，而不是点了没反应。
 */
object WidgetPin {

    const val KIND_TODAY = "today"

    /** 取件身份码（淘宝 + 拼多多合在一个 2x1 部件里，v6.6.1） */
    const val KIND_CODE = "code"

    private const val PREFS = "widget"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 每个引导条各记一个键，关掉课表那条不影响取件那条 */
    private fun promoKey(kind: String) = "promo_dismissed_" + kind

    /** 该页面的小部件引导条是否已被用户关掉（老键 promo_dismissed 兼容课表） */
    fun isPromoDismissed(c: Context, kind: String = KIND_TODAY): Boolean {
        val p = prefs(c)
        if (p.getBoolean(promoKey(kind), false)) return true
        return kind == KIND_TODAY && p.getBoolean("promo_dismissed", false)
    }

    fun dismissPromo(c: Context, kind: String = KIND_TODAY) {
        runCatching { prefs(c).edit().putBoolean(promoKey(kind), true).apply() }
    }

    fun providerOf(kind: String): Class<out AppWidgetProvider>? = when (kind) {
        KIND_TODAY -> TodayWidgetProvider::class.java
        KIND_CODE -> IdentityCodeWidget::class.java
        else -> null
    }

    /** 这套桌面支持不支持弹出系统确认框 */
    fun isSupported(c: Context): Boolean = runCatching {
        AppWidgetManager.getInstance(c).isRequestPinAppWidgetSupported
    }.getOrDefault(false)

    /**
     * 唤起系统「添加到桌面」确认框。
     * @return true = 已弹出系统确认框；false = 这套桌面不支持，调用方要给 [toastManual] 的指路提示
     */
    fun request(c: Context, kind: String): Boolean {
        val cls = providerOf(kind) ?: return false
        if (!isSupported(c)) return false
        val mgr = AppWidgetManager.getInstance(c) ?: return false
        val onAdded = PendingIntent.getActivity(
            c,
            0,
            Intent(c, MainActivity::class.java)
                .putExtra("openTab", "schedule")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return runCatching {
            mgr.requestPinAppWidget(ComponentName(c, cls), null, onAdded)
        }.getOrDefault(false)
    }

    /**
     * 手动添加三步（v6.6.2：各页面弹窗统一用这一份文案）。
     *
     * 为什么需要它：requestPinAppWidget 只有在桌面「明确不支持」时才返回 false，
     * 部分定制 ROM / 第三方桌面实现了这个接口却在被调用时什么都不弹 —— App 侧无法感知，
     * 用户看到的就是「点了没反应」。所以除了失败弹窗，页面里也常驻这段步骤作为兜底说明。
     */
    const val MANUAL_STEPS: String = "1. 回到桌面，长按空白处（部分系统是双指捏合）\n" +
        "2. 点「小部件 / 小组件」\n" +
        "3. 找到「农小助」，把要的小部件拖到桌面"

    fun displayName(kind: String): String = when (kind) {
        KIND_TODAY -> "今日课表"
        KIND_CODE -> "取件身份码"
        else -> "小部件"
    }

    /** 桌面不支持一键添加时的指路 Toast */
    fun toastManual(c: Context, kind: String) {
        Toast.makeText(
            c,
            "当前桌面不支持一键添加：长按桌面空白处 → 小部件 → 农小助 → ${displayName(kind)}",
            Toast.LENGTH_LONG,
        ).show()
    }
}
