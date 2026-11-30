package com.campusglass.update

import com.campusglass.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** 检查更新结果 */
data class UpdateCheck(
    val message: String,
    val newTag: String?,
    val downloadUrl: String? = null,
    val fileName: String? = null,
    val sha256: String? = null,
    val sigUrl: String? = null,      // B-2：Ed25519 签名资产地址
)

/**
 * 检查更新：读 GitHub Releases 最新版（带 User-Agent + 重试；GitHub API 强制要求 UA）。
 *
 * 从 SettingsScreen 抽出（v4.18），供「设置页手动检查」与「启动时自动检查」共用，
 * 避免两处各写一份解析逻辑（旧版曾因 assets 取值顺序出过误取问题）。
 */
fun checkUpdate(): UpdateCheck {
    val url = "https://api.github.com/repos/Blank2007/fafu-campus-assistant/releases/latest"
    var lastErr = ""
    repeat(2) {
        runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 12_000
            conn.readTimeout = 12_000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "FAFU-Campus-Assistant/" + BuildConfig.VERSION_NAME)   // SET-4
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                lastErr = "未找到发布信息"
                return@runCatching
            }
            if (code == 403) {
                // T7：限流专属文案 + 尊重 Retry-After
                val wait = conn.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 5) ?: 2
                conn.disconnect()
                lastErr = "GitHub 接口限流，请 ${wait}s 后再试"
                Thread.sleep(wait * 1000)
                return@runCatching
            }
            if (code != 200) {
                conn.disconnect()
                lastErr = "HTTP $code"
                return@runCatching
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            conn.disconnect()
            val latest = json.optString("tag_name", "").removePrefix("v").removePrefix("V")
            val body = json.optString("body", "").trim()      // 更新日志
            // U7：下载地址/文件名/sha256 来自 API 资产（不硬编码）
            // B-2：按名称匹配 .apk 与配套 .apk.sig（不盲取 assets[0]，防资产顺序变化误取）
            val assetsArr = json.optJSONArray("assets")
            var apkObj: JSONObject? = null
            var sigObj: JSONObject? = null
            if (assetsArr != null) {
                for (i in 0 until assetsArr.length()) {
                    val o = assetsArr.optJSONObject(i) ?: continue
                    val n = o.optString("name")
                    if (n.endsWith(".apk") && apkObj == null) apkObj = o
                    if (n.endsWith(".apk.sig")) sigObj = o
                }
            }
            val a0 = apkObj
            val assetUrl = a0?.optString("browser_download_url")?.ifBlank { null }
            val assetName = a0?.optString("name")?.ifBlank { null }
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val assetSha = a0?.optString("digest")?.removePrefix("sha256:")?.ifBlank { null }
            val sigUrl = sigObj?.optString("browser_download_url")?.ifBlank { null }
            val current = BuildConfig.VERSION_NAME
            // SET-4：数字段比大小（兼容 3.2 / v3.2.0 / 3.2.zilyf 等写法），旧版不再误报
            val a = verParts(latest); val b = verParts(current)
            val cmp = (0 until maxOf(a.size, b.size)).fold(0) { acc, i ->
                if (acc != 0) acc else (a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 })
            }
            return when {
                latest.isBlank() -> UpdateCheck("没获取到版本信息，请稍后再试", null)
                cmp <= 0 -> UpdateCheck("已是最新版本（v$current）✅", null)
                else -> UpdateCheck(
                    "发现新版本 v$latest（当前 v$current）" +
                        // v6.2：发布说明是 markdown（含 "## "、"**"、"|" 表格），原样塞进弹窗会满屏
                        // 星号和竖线，读不成句。这里只做去标记的轻量净化，正文一字不删。
                        if (body.isNotBlank()) "\n\n📋 更新日志：\n" + plainNotes(body).take(800) else "",
                    latest,
                    assetUrl,
                    assetName,
                    assetSha,
                    sigUrl,
                )
            }
        }.onFailure {
            // v6.2：区分失败原因，用户才知道是自己网络的事还是 App 的事
            lastErr = when (it) {
                is java.net.UnknownHostException ->
                    "连不上 GitHub（域名解析失败，可能需要用代理或换网络）"
                is java.net.SocketTimeoutException -> "连接 GitHub 超时"
                else -> it.message ?: "网络异常"
            }
        }
    }
    return UpdateCheck("检查失败：$lastErr（可能是网络不畅，可直接点「浏览器下载」查看）", null)
}

/** v6.2：「## 更新内容」区块（发版时写给用户看的那段） */
private val USER_BLOCK_RE = Regex("(?ms)^##[ \\t]*更新内容[ \\t]*$(.*?)(?=^##[ \\t]|\\z)")

/**
 * v6.2：取发布说明里的「正文日志」，并去掉 markdown 标记。
 *
 * 两件事，都是为了检查更新弹窗能读：
 * 1. 发布日志的开头是一段元信息 —— 版本号、日期、上一版、签名证书 SHA-256、APK 大小与哈希、
 *    Ed25519 签名哈希。这段对用户没有意义（用户原话：只要体现日志就行，版本号/签名别写），
 *    所以从第一个二级标题（「## 一、这一版做了什么」）起截取，前面整段丢掉。
 *    若发布说明本来就没有二级标题（旧版就一句话），则原样保留。
 * 2. GitHub 的 body 是 markdown：标题有 "#"、加粗有 "**"、列表有 "- "、表格用 "|"。
 *    直接摆进 AlertDialog 像乱码，这里把标记换成正常排版，文字一个不删。
 */
internal fun plainNotes(md: String): String {
    // v6.2：优先只取「## 更新内容」这一段 —— 发版时会在发布说明中间写一段给用户看的人话
    // （「修好了滑到底被挡住」「新增了什么功能」那种），这段前后都是给开发者看的细节。
    val userBlock = USER_BLOCK_RE.find(md)?.groupValues?.get(1)
    // 旧版本的发布说明没有这一段，退回正文：从第一个 "## " / "### " 二级标题开始取；没有就整段用
    val bodyOnly = userBlock
        ?: Regex("(?m)^#{2,3}\\s").find(md)?.let { md.substring(it.range.first) }
        ?: md
    return bodyOnly
        .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")     // 标题井号
        .replace(Regex("(?m)^\\s*[-*+]\\s+"), "· ")          // 列表符号
        .replace(Regex("(?m)^\\s*\\d+\\.\\s+"), "· ")      // 有序列表 1. 2.
        .replace(Regex("(?m)^\\s*[-—]{3,}\\s*$"), "")          // 分隔线 ---
        .replace("|", " ")                                    // 表格竖线
        .replace("**", "").replace("__", "").replace("`", "")    // 加粗/代码
        .replace(Regex("\\n{3,}"), "\\n\\n")               // 多余空行
        .trim()
}

/** SET-4：把版本串拆成数字段，用于比较（兼容 3.2 / v3.2.0 / 3.2.zilyf） */
internal fun verParts(s: String): List<Int> = s.split(Regex("[^0-9]+")).mapNotNull { it.toIntOrNull() }

/** 仓库地址（网页）。检查更新只走 API，网页地址只给「浏览器下载」用 */
internal const val REPO_WEB = "https://github.com/Blank2007/fafu-campus-assistant"

/**
 * v6.5：「浏览器下载」要落到**具体某一版**的发布页，而不是 /releases 那个所有版本的列表页。
 *
 * 用户实测：点了「浏览器下载」打开的是 Releases 列表（一长串历史版本，还得自己找最新那条），
 * 期望的是直接看到这一版的说明与两个资产。
 *
 * - 有版本号 → 该版本的 tag 页 /releases/tag/v<tag>（GitHub 的 tag 名带 v，而 API 回来的
 *   tag_name 已去掉 v，这里补回去）
 * - 没有版本号（检查失败 / 限流 / 已是最新版）→ /releases/latest，GitHub 会 302 到最新那版，
 *   依然不是列表页
 *
 * tag 会做与下载地址同级别的白名单净化（防注入、限长）。
 */
fun releasePageUrl(tag: String?): String {
    val t = tag?.trim()
        ?.removePrefix("v")?.removePrefix("V")
        ?.replace(Regex("[^A-Za-z0-9._-]"), "")
        ?.take(32)
        // 净化后可能只剩 ".." 之类（输入是 "../.."），那不是一个版本号，退回 latest
        ?.takeIf { raw -> raw.any { it.isLetterOrDigit() } }
        .orEmpty()
    return if (t.isEmpty()) "$REPO_WEB/releases/latest" else "$REPO_WEB/releases/tag/v$t"
}

/** 版本比较：a > b 返回正数 */
fun compareVersion(a: List<Int>, b: List<Int>): Int =
    (0 until maxOf(a.size, b.size)).fold(0) { acc, i ->
        if (acc != 0) acc else (a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 })
    }
