package com.campusglass.update

import com.campusglass.BuildConfig
import org.json.JSONArray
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
    val channel: String? = null,     // v6.7：这次结果来自哪个发布渠道（Gitee / GitHub）
    val webRepo: String? = null,     // v6.7：「浏览器下载」用哪个仓库的网页地址
)

/**
 * v6.7：发布渠道。
 *
 * 用户在国内，GitHub 的 API 与资产 CDN 经常连不上（历史版检查更新失败多半是这个原因），
 * 所以主通道换成 Gitee，GitHub 降为备用。**GitHub 通道不能停**：v6.6 及更早的版本里
 * checkUpdate() 写死了 GitHub 地址，那些装机还在跑老代码，只能靠 GitHub 拿到更新。
 *
 * 两个渠道的接口差异（实测，别按 GitHub 的假设写 Gitee）：
 * - Gitee 的 /releases/latest **不排除预发布**（实测别人仓库返回的是 beta），
 *   所以 Gitee 走列表接口，自己挑「第一条 prerelease=false 且安装包与签名都在的」；
 * - Gitee 的资产对象**没有 digest**，拿不到 sha256，完整性只能靠配套的 .apk.sig（Ed25519）验签；
 * - Gitee 的 /releases/tags/{tag} 在「不存在」时返回 200 + 正文 null（不是 404），别拿状态码当存在性。
 */
internal data class ReleaseChannel(
    val name: String,
    val url: String,
    val webRepo: String,
    /** true = URL 返回发布列表，需要自己挑稳定版；false = URL 直接返回单个最新发布 */
    val picksStableFromList: Boolean,
)

internal val CHANNEL_GITEE = ReleaseChannel(
    name = "Gitee",
    url = "https://gitee.com/api/v5/repos/Void_Blank2007/fafu-campus-assistant/releases?per_page=20&direction=desc",
    webRepo = "https://gitee.com/Void_Blank2007/fafu-campus-assistant",
    picksStableFromList = true,
)

internal val CHANNEL_GITHUB = ReleaseChannel(
    name = "GitHub",
    url = "https://api.github.com/repos/Blank2007/fafu-campus-assistant/releases/latest",
    webRepo = "https://github.com/Blank2007/fafu-campus-assistant",
    picksStableFromList = false,
)

/** 按顺序试：主通道（Gitee）不通或没传齐资产时自动落回备用通道（GitHub） */
internal val CHANNELS = listOf(CHANNEL_GITEE, CHANNEL_GITHUB)

/** 某个渠道这轮用不了（不是致命错误，换下一个渠道） */
internal class ChannelUnavailable(val reason: String) : Exception(reason)

/** 一个发布（从渠道 JSON 里读出来的最小集合，与 org.json 解耦，方便单测） */
internal data class RawAsset(val name: String, val url: String?, val sha256: String?)
internal data class RawRelease(
    val tag: String,
    val body: String,
    val prerelease: Boolean,
    val assets: List<RawAsset>,
)

/**
 * 检查更新：按 [CHANNELS] 顺序问各渠道的最新发布。
 *
 * 从 SettingsScreen 抽出（v4.18），供「设置页手动检查」与「启动时自动检查」共用，
 * 避免两处各写一份解析逻辑（旧版曾因 assets 取值顺序出过误取问题）。
 * v6.7 起支持多渠道，结果里带 channel/webRepo，供「浏览器下载」落到对应平台。
 */
fun checkUpdate(): UpdateCheck {
    val current = BuildConfig.VERSION_NAME
    val failures = ArrayList<String>()
    for (ch in CHANNELS) {
        try {
            return queryChannel(ch, current)
        } catch (e: ChannelUnavailable) {
            failures += ch.name + "：" + e.reason
        } catch (e: Exception) {
            failures += ch.name + "：" + friendlyError(e)
        }
    }
    return UpdateCheck(
        "检查失败：" + failures.joinToString("；") + "（可能是网络不畅，可直接点「浏览器下载」查看）",
        null,
    )
}

/** 问一个渠道：成功返回结果；用不了就抛 [ChannelUnavailable] 让上层换下一个 */
private fun queryChannel(ch: ReleaseChannel, current: String): UpdateCheck {
    val text = httpGet(ch.url) ?: throw ChannelUnavailable("接口没有返回内容")
    return parseChannelBody(ch, text, current)
}

/** 渠道 JSON 文本 → 检查结果（HTTP 之外的部分全在这里，逻辑可单测） */
internal fun parseChannelBody(ch: ReleaseChannel, text: String, current: String): UpdateCheck =
    decideUpdate(ch, chooseRelease(parseReleases(text)), current)

/** 渠道 JSON → 发布列表（单个对象的响应也包成一元列表；Gitee 的列表是倒序） */
internal fun parseReleases(text: String): List<RawRelease> {
    val trimmed = text.trim()
    if (trimmed.startsWith("[")) {
        val arr = JSONArray(trimmed)
        val out = ArrayList<RawRelease>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { out += toRawRelease(it) }
        }
        return out
    }
    // 单个对象；正文是 "null"（Gitee 查不到时的返回）就当空列表
    val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
    return listOf(toRawRelease(obj))
}

private fun toRawRelease(o: JSONObject): RawRelease {
    val assets = ArrayList<RawAsset>()
    val assetsArr = o.optJSONArray("assets")
    if (assetsArr != null) {
        for (i in 0 until assetsArr.length()) {
            val a = assetsArr.optJSONObject(i) ?: continue
            assets += RawAsset(
                name = a.optString("name", ""),
                url = a.optString("browser_download_url").ifBlank { null },
                sha256 = a.optString("digest").removePrefix("sha256:").ifBlank { null },
            )
        }
    }
    return RawRelease(
        tag = o.optString("tag_name", ""),
        body = o.optString("body", "").trim(),
        prerelease = o.optBoolean("prerelease", false),
        assets = assets,
    )
}

/**
 * 从渠道返回的发布里挑一条能用的：
 * - 跳过预发布（Gitee 的 latest 会把 beta 当最新）；
 * - 跳过资产没传齐的（发布到一半那种：只有 apk 没 .apk.sig，老用户点更新会被拒绝安装）；
 * - 列表按发布倒序，所以第一条满足条件的通常就是最新正式版。
 */
internal fun chooseRelease(list: List<RawRelease>): RawRelease {
    for (r in list) {
        if (r.prerelease || r.tag.isBlank()) continue
        if (hasApk(r) && hasSig(r)) return r
    }
    throw ChannelUnavailable("这个渠道还没有可用的正式版")
}

private fun hasApk(r: RawRelease) = r.assets.any { it.name.endsWith(".apk") && it.url != null }
private fun hasSig(r: RawRelease) = r.assets.any { it.name.endsWith(".apk.sig") && it.url != null }

/**
 * 选定发布 + 当前版本 → 检查结果。
 *
 * @throws ChannelUnavailable 资产没传齐（换下一个渠道，绝不返回一个「能查到但不能装」的结果）
 */
internal fun decideUpdate(ch: ReleaseChannel, r: RawRelease, current: String): UpdateCheck {
    val latest = r.tag.removePrefix("v").removePrefix("V")
    if (latest.isBlank()) throw ChannelUnavailable("没解析到版本号")
    // B-2：按名称匹配 .apk 与配套 .apk.sig（不盲取 assets[0]，防资产顺序变化误取）
    val apk = r.assets.firstOrNull { it.name.endsWith(".apk") && it.url != null }
    val sig = r.assets.firstOrNull { it.name.endsWith(".apk.sig") && it.url != null }
    if (apk == null || sig == null) throw ChannelUnavailable("这一版没传齐安装包与签名文件")

    val cmp = compareVersion(verParts(latest), verParts(current))
    return when {
        // SET-4：数字段比大小（兼容 3.2 / v3.2.0 / 3.2.zilyf 等写法），旧版不再误报
        cmp <= 0 -> UpdateCheck(
            "已是最新版本（v" + current + "）✅",
            null,
            channel = ch.name,
            webRepo = ch.webRepo,
        )
        else -> UpdateCheck(
            "发现新版本 v" + latest + "（当前 v" + current + "）" +
                // v6.2：发布说明是 markdown（含 "## "、"**"、表格），原样塞进弹窗会满屏
                // 星号和竖线，读不成句。这里只做去标记的轻量净化，正文一字不删。
                (if (r.body.isNotBlank()) "\n\n📋 更新日志：\n" + plainNotes(r.body).take(800) else ""),
            latest,
            apk.url,
            apk.name.replace(Regex("[^A-Za-z0-9._-]"), "_"),
            apk.sha256,
            sig.url,
            ch.name,
            ch.webRepo,
        )
    }
}

/**
 * 「直接下载安装」的准入检查：返回 null 表示可以下，返回非空就是给用户看的原因。
 *
 * 硬门槛只有一条 —— [UpdateCheck.sigUrl] 必须存在（Ed25519 签名，验签用的是内置公钥，
 * 能证明这个包确实是发布方发的）。SHA-256 **不能当门槛**：Gitee 的资产对象没有 digest 字段，
 * 拿不到 sha256（见 [CHANNELS] 的注释），而 v6.7 起主通道就是 Gitee —— 旧版把 sha256 也算门槛，
 * 结果国内用户在首选通道上永远点不动「直接下载安装」，只能跳浏览器（v6.7.1 修）。
 * sha256 只在「有」的时候用来快速发现下载途中的损坏，真正的信任根还是签名。
 */
internal fun directInstallBlocker(c: UpdateCheck): String? {
    if (c.sigUrl == null) {
        return "⛔ 这一版没有提供 Ed25519 签名文件（没有签名就无法确认安装包是发布方发的），" +
            "已禁用直接安装，请用「浏览器下载」"
    }
    return null
}
/**
 * v6.8：「浏览器下载」直接给安装包直链，不再打开发布页。
 *
 * 用户要的是「点了就开始下」—— 发布页还得再点一次资产链接，多一步；国内打开 Gitee / GitHub
 * 的发布页本身也慢。渠道返回的 [UpdateCheck.downloadUrl] 就是资产直链
 * （GitHub 形如 `https://github.com/<o>/<r>/releases/download/<tag>/<file>`，Gitee 同构），
 * 浏览器点开即下载。
 *
 * 退路：直链为空或不安全（非 https / 超长 / 被渠道塞了别的东西）时，仍退到
 * [releasePageUrl] 的发布页 —— 至少用户还能自己点一下。
 *
 * 直链跟着 tag 走、资产名固定，所以同名重发后旧链接依然可下（Gitee 侧尤其重要）。
 */
internal fun browserDownloadUrl(c: UpdateCheck): String {
    val direct = c.downloadUrl?.trim()
    if (direct != null && direct.startsWith("https://") && direct.length < 300) return direct
    return releasePageUrl(c.newTag, c.webRepo)
}

/**
 * 「浏览器下载」需要额外提醒时返回那句话，否则 null。
 *
 * 只有 Gitee 需要这句话：它的下载服务器把 .apk 标成 `Content-Type: application/zip`（实测，
 * 不是我们传错），Chromium 系浏览器看到类型和扩展名不一致就会在文件名后面补 `.zip`，
 * 用户拿到的就成了 `xxx.apk.zip`，点不开安装 —— 这不是 App 的问题，但不说一句用户会以为下坏了。
 * GitHub 那边返回的是正确的 `application/vnd.android.package-archive`，存下来就是 .apk，不用提醒。
 *
 * 注意判据是「最终打开的是 Gitee 的资产直链」而不是「这次更新来自 Gitee 渠道」：
 * 直链缺失退回发布页时不需要这句提醒（发布页里点资产也是同样的 MIME，老早就这样）。
 */
internal fun browserDownloadHint(c: UpdateCheck): String? = giteeZipHint(browserDownloadUrl(c))

/** 同上，但判据是「即将打开的那个地址」—— v6.7.5 起浏览器下载要用户自己选地址 */
internal fun browserDownloadHintFor(url: String): String? = giteeZipHint(url)

private fun giteeZipHint(url: String): String? {
    if (!url.contains("gitee.com/") || !url.contains("/releases/download/")) return null
    // 提示语要短：Android 的 Toast 只给两行，写长了尾巴会被截掉（实测 MuMu 上就是「把后缀…」）
    return "Gitee 的包会被浏览器存成 .apk.zip，下载完把后缀改回 .apk 就能装。"
}

/**
 * v6.7.5：浏览器下载的可选地址（用户要求自己挑，不再替他决定）。
 *
 * 起因：v6.8 起「浏览器下载」直接把当前渠道的资产直链甩给浏览器。用户原话：
 * 「去浏览器下载时让用户自己选择下载地址，在 GitHub 地址后写上备用地址」。现实理由也成立 ——
 * Gitee 偶尔抽风、GitHub 在国内时通时不通，只给一个地址等于把失败转嫁给用户。
 *
 * 顺序固定「Gitee 主通道 → GitHub 备用地址」，与 [CHANNELS] 一致。
 * 有版本号时给资产直链（点开即下）；两个平台的资产名是发布脚本固定拼的
 * （FAFU-Campus-Assistant-v<tag>.apk），所以任取一边的文件名拼另一边也成立。
 * 没有版本号（检查失败/限流）时退回各自仓库的 /releases/latest 发布页。
 */
internal data class DownloadChoice(val label: String, val url: String)

internal fun browserDownloadChoices(c: UpdateCheck): List<DownloadChoice> {
    val tag = c.newTag?.trim()
        ?.removePrefix("v")?.removePrefix("V")
        ?.replace(Regex("[^A-Za-z0-9._-]"), "")
        ?.take(32)
        ?.takeIf { raw -> raw.any { it.isLetterOrDigit() } }
    val file = c.fileName?.trim()?.takeIf { it.endsWith(".apk") && it.length < 120 }
        ?: tag?.let { "FAFU-Campus-Assistant-v" + it + ".apk" }
    fun choice(ch: ReleaseChannel, label: String): DownloadChoice =
        DownloadChoice(
            label,
            if (tag != null && file != null) {
                ch.webRepo + "/releases/download/v" + tag + "/" + file
            } else {
                releasePageUrl(tag, ch.webRepo)
            },
        )
    return listOf(
        choice(CHANNEL_GITEE, "Gitee（主通道）"),
        choice(CHANNEL_GITHUB, "GitHub（备用地址）"),
    )
}

/** v6.7.5：更新来自哪个渠道，写给用户看的那句话（null = 没查到，不显示） */
internal fun updateSourceLabel(channel: String?): String? = when (channel) {
    "Gitee" -> "Gitee 主通道"
    "GitHub" -> "GitHub 备用通道"
    else -> null
}

/** 带 User-Agent 与一次重试的 GET（两个平台的 API 都强制要 UA；国内网络抖动时重试一次很值） */
private fun httpGet(url: String): String? {
    var lastError: Exception? = null
    repeat(2) {
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 12_000
            conn.readTimeout = 12_000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "FAFU-Campus-Assistant/" + BuildConfig.VERSION_NAME)   // SET-4
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                throw ChannelUnavailable("这个渠道还没有发布")
            }
            if (code == 403 || code == 429) {
                // T7：限流专属文案 + 尊重 Retry-After
                val wait = conn.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 5) ?: 2
                conn.disconnect()
                throw ChannelUnavailable("接口限流，请 " + wait + "s 后再试")
            }
            if (code != 200) {
                conn.disconnect()
                throw ChannelUnavailable("HTTP " + code)
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            return text
        } catch (e: ChannelUnavailable) {
            throw e
        } catch (e: Exception) {
            lastError = e
        }
    }
    throw ChannelUnavailable(friendlyError(lastError))
}

/** v6.2：区分失败原因，用户才知道是自己网络的事还是 App 的事 */
private fun friendlyError(e: Exception?): String = when (e) {
    is java.net.UnknownHostException -> "域名解析失败（网络或代理问题）"
    is java.net.SocketTimeoutException -> "连接超时"
    null -> "未知错误"
    else -> e.message ?: "网络异常"
}

/** v6.2：「## 更新内容」区块（发版时写给用户看的那段） */
private val USER_BLOCK_RE = Regex("(?ms)^##[ \\t]*更新内容[ \\t]*\$(.*?)(?=^##[ \\t]|\\z)")

/**
 * v6.2：取发布说明里的「正文日志」，并去掉 markdown 标记。
 *
 * 两件事，都是为了检查更新弹窗能读：
 * 1. 发布日志的开头是一段元信息 —— 版本号、日期、上一版、签名证书 SHA-256、APK 大小与哈希、
 *    Ed25519 签名哈希。这段对用户没有意义（用户原话：只要体现日志就行，版本号/签名别写），
 *    所以从第一个二级标题（「## 一、这一版做了什么」）起截取，前面整段丢掉。
 *    若发布说明本来就没有二级标题（旧版就一句话），则原样保留。
 * 2. API 的 body 是 markdown：标题有 "#"、加粗有 "**"、列表有 "- "、表格用 "|"。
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

/** 备用渠道（GitHub）的仓库地址：只给「浏览器下载」兜底用，也是老版本 App 唯一认的地址 */
internal const val REPO_WEB = "https://github.com/Blank2007/fafu-campus-assistant"

/**
 * v6.5：「浏览器下载」要落到**具体某一版**的发布页，而不是 /releases 那个所有版本的列表页。
 *
 * 用户实测：点了「浏览器下载」打开的是 Releases 列表（一长串历史版本，还得自己找最新那条），
 * 期望的是直接看到这一版的说明与两个资产。
 *
 * - 有版本号 → 该版本的 tag 页 /releases/tag/v<tag>（两个平台的 tag 名都带 v，而 API 回来的
 *   tag_name 已去掉 v，这里补回去）
 * - 没有版本号（检查失败 / 限流 / 已是最新版）→ /releases/latest，平台会跳到最新那版
 *
 * v6.7：多了一个 [webRepo] —— 结果来自 Gitee 就落到 Gitee 的发布页（国内打开快），
 * 传 null 时退回 GitHub（老行为）。webRepo 只接受 https 地址，防止被塞进奇怪的东西。
 *
 * tag 会做与下载地址同级别的白名单净化（防注入、限长）。
 */
fun releasePageUrl(tag: String?, webRepo: String? = null): String {
    val base = webRepo?.trim()?.takeIf { it.startsWith("https://") && it.length < 120 } ?: REPO_WEB
    val t = tag?.trim()
        ?.removePrefix("v")?.removePrefix("V")
        ?.replace(Regex("[^A-Za-z0-9._-]"), "")
        ?.take(32)
        // 净化后可能只剩 ".." 之类（输入是 "../.."），那不是一个版本号，退回 latest
        ?.takeIf { raw -> raw.any { it.isLetterOrDigit() } }
        .orEmpty()
    return if (t.isEmpty()) base + "/releases/latest" else base + "/releases/tag/v" + t
}

/** 版本比较：a > b 返回正数 */
fun compareVersion(a: List<Int>, b: List<Int>): Int =
    (0 until maxOf(a.size, b.size)).fold(0) { acc, i ->
        if (acc != 0) acc else (a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 })
    }
