package com.campusglass.pickup

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * 取件身份码跳转（重写版，取代原来只服务拼多多/支付宝的两条硬编码链路）。
 *
 * 思路参考 chuhe0719/QuickJump（MIT）与 EidenLiu/pickup-code-launcher（MIT）：
 * 一个入口 = 一组候选内部链接，逐级回退，最后总能落到「打开 App 首页」或「开网页」，
 * 而不是点了没反应。
 *
 * 回退顺序：
 * 1. 候选链接（自定义的排在默认前面）逐条试：先带 setPackage 定向打开，失败再不带包名试；
 * 2. 全失败 → packageManager 的 launcher intent 打开 App 首页 + Toast 说明；
 * 3. 还失败 → 系统浏览器打开网页兜底地址；
 * 4. 还失败 → Toast「未安装该应用」。
 *
 * 所有 Intent 都带 FLAG_ACTIVITY_NEW_TASK（调用方可能是非 Activity 的 Context），
 * 并且逐个 catch ActivityNotFoundException / SecurityException / IllegalArgumentException。
 */
object AppJump {

    /** 自定义链接存在哪：SharedPreferences("pickup_jump")，key = 入口 key，值 = 多行文本 */
    private fun prefs(context: Context) =
        context.getSharedPreferences(PickupLinks.PREFS_NAME, Context.MODE_PRIVATE)

    /** 读取某个入口的自定义链接（已按行拆分；没设置过就是空列表） */
    fun customUris(context: Context, key: String): List<String> =
        PickupLinks.parseCustom(runCatching { prefs(context).getString(key, "") }.getOrNull().orEmpty())

    /** 保存自定义链接（多行文本，一行一条；保存空串等于恢复默认） */
    fun saveCustomUris(context: Context, key: String, text: String) {
        runCatching { prefs(context).edit().putString(key, text.trim()).apply() }
    }

    /** 恢复默认链接：直接删掉这个 key */
    fun resetCustom(context: Context, key: String) {
        runCatching { prefs(context).edit().remove(key).apply() }
    }

    /**
     * 是否装了目标 App。
     * Android 11+ 受包可见性限制，必须在 AndroidManifest 的 <queries> 里声明过包名才有结果，
     * 所以这里判不出来只会导致少显示一个小标，不会影响跳转本身。
     */
    fun isInstalled(context: Context, pkg: String): Boolean =
        runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)

    /** 按回退链打开一个入口 */
    fun open(context: Context, entry: PickupEntry) {
        val candidates = PickupLinks.withCustom(entry.uris, customUris(context, entry.key))
        for (uri in candidates) {
            if (startView(context, uri, entry.pkg)) return          // 先定向给目标 App
            if (startView(context, uri, null)) return               // 再交给系统自己挑
        }
        val launch = runCatching {
            context.packageManager.getLaunchIntentForPackage(entry.pkg)
        }.getOrNull()
        if (launch != null && startIntent(context, launch)) {
            Toast.makeText(context, "没有公开直达链接，已打开 App", Toast.LENGTH_SHORT).show()
            return
        }
        if (startView(context, entry.webFallback, null)) return
        Toast.makeText(context, "未安装该应用", Toast.LENGTH_SHORT).show()
    }

    /** 发一个 ACTION_VIEW；pkg 非空时定向给它。返回是否真的启动成功 */
    private fun startView(context: Context, uri: String, pkg: String?): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        if (pkg != null) intent.setPackage(pkg)
        return startIntent(context, intent)
    }

    private fun startIntent(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        }
    }
}
