package com.campusglass.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.campusglass.R
import com.campusglass.pickup.PickupCodeLaunchActivity

/**
 * 取件身份码小部件（v6.6，v6.6.1 合并，v6.6.2 加竖版布局）。
 *
 * 一个部件里放**两个**入口：左半边淘宝、右半边拼多多，各点各的码页面。
 * 曾经注册成横条 2x1 + 竖条 1x2 两个独立部件、且只放淘宝 —— 用户明确否掉：
 * 「取件码小部件要把淘宝和拼多多的做一起，不能只做一个」「不要自作主张做不同尺寸」。
 *
 * 尺寸口径：minWidth/Height 必须等于 70dp × 格数 − 30dp（2x1 → 110dp × 40dp），
 * 与 targetCellWidth/Height 一致；手填别的值桌面会按别的格数算，显示出来就是对不上。
 *
 * 点击为什么不能直接 startActivity 到淘宝：
 * Android 10+ 不允许后台进程直接拉起别的 App 的 Activity（小部件的 PendingIntent 点击
 * 严格说算一次合法的前台启动，但部分 ROM 仍会拦），所以统一走一个没有界面的
 * [PickupCodeLaunchActivity] 中转，由它在前台做 AppJump 的回退链。
 */
class IdentityCodeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> render(context, appWidgetManager, id) }
    }

    /** 用户拖动小部件边缘改尺寸时系统会回调这里：重新渲染，保证内容居中不被裁 */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        render(context, appWidgetManager, appWidgetId)
    }

    private fun render(context: Context, mgr: AppWidgetManager, id: Int) {
        val rv = RemoteViews(context.packageName, layoutFor(mgr, id))
        // 两个半边各自挂一个 PendingIntent：requestCode 必须不同，否则后一个会覆盖前一个
        rv.setOnClickPendingIntent(R.id.widget_code_taobao, clickPi(context, id, TAOBAO_SLOT, KEY_TAOBAO))
        rv.setOnClickPendingIntent(R.id.widget_code_pdd, clickPi(context, id, PDD_SLOT, KEY_PDD))
        runCatching { mgr.updateAppWidget(id, rv) }
    }

    /**
     * 按桌面实际给出的格子形状选布局（v6.6.2）。
     *
     * 为什么要这样：部件内容是两个入口，横向格子适合左右并排，竖向格子适合上下排列。
     * 不同桌面换算 minWidth/minHeight 的口径不一样，实测 lawnchair 会把 2x1 的部件摆成
     * 1x2 的竖长格子；只做横版的话内容被挤在中间、上下各留一大片空白。
     * 系统在 [onAppWidgetOptionsChanged] 里会把最新格子尺寸塞进 options，这里读出来比一比即可。
     */
    private fun layoutFor(mgr: AppWidgetManager, id: Int): Int {
        val opts = runCatching { mgr.getAppWidgetOptions(id) }.getOrNull() ?: return R.layout.widget_code
        val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        if (android.util.Log.isLoggable("IdentityWidget", android.util.Log.DEBUG)) {
            android.util.Log.d(
                "IdentityWidget",
                "id=$id min=${w}x${h} max=" +
                    opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) + "x" +
                    opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
            )
        }
        // 高比宽大就算竖格子；拿不到尺寸（0）时退回横版
        return if (w > 0 && h > w) R.layout.widget_code_v else R.layout.widget_code
    }

    private fun clickPi(context: Context, id: Int, slot: Int, key: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            id * 4 + slot,
            Intent(context, PickupCodeLaunchActivity::class.java)
                .putExtra(PickupCodeLaunchActivity.EXTRA_KEY, key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private companion object {
        /** [com.campusglass.pickup.PickupLinks] 里的入口 key */
        const val KEY_TAOBAO = "taobao_code"
        const val KEY_PDD = "pdd_code"
        const val TAOBAO_SLOT = 1
        const val PDD_SLOT = 2
    }
}
