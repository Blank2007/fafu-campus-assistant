package com.campusglass.schedule

import android.util.Log
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.nio.charset.Charset

/** 教务抓取过程中的可展示错误（message 直接给用户看，不要放技术栈） */
class ZfsoftException(message: String) : Exception(message)

/**
 * 正方教务系统（旧版 V6）原生 HTTP 客户端 —— 零第三方依赖，只用 java.net。
 *
 * 本机实测的四个关键点（改动前请重看）：
 *  1. 两个站点的会话机制不一样，别写死：
 *     - 校本部 jwgl：根路径 302 → http://jwgl.fafu.edu.cn/(会话ID)/default2.aspx，后续请求必须带这段前缀；
 *     - 金山学院 jsxyjwgl：根路径直接 200、**没有**前缀，但会下发 ASP.NET_SessionId cookie。
 *     所以前缀与 cookie 都要动态处理：从跳转地址里抠前缀，cookie 照常收发。
 *     前缀为空时拼地址必须补一个斜杠（曾经的 bug：base + "" + "xskbcx.aspx" 拼成域名粘连的非法 URL）。
 *  2. 全站 GB2312：请求体、URL 参数、响应解码都要 GB2312，用 UTF-8 会一直登录失败。
 *  3. 登录表单 RadioButtonList1 的值是中文「学生」，且必须先过验证码（校验顺序：验证码 → 密码）。
 *  4. 课表页 xskbcx.aspx 必须带 xh（学号）、xm（姓名）与 Referer（xs_main.aspx），否则 302 回登录页。
 */
object ZfsoftClient {

    val CHARSET: Charset = Charset.forName("GB2312")

    private const val TAG = "Zfsoft"

    /**
     * 登录「成功」但紧接着抓页被踢回登录页时的提示。
     *
     * 2026-11-30 真机实测：验证码图放太久（约 10 分钟）再提交，教务会先返回 302（看着像登录成功），
     * 随后每个功能页又 302 回登录页。原来的文案「登录状态已失效，请重新登录」会让人以为账号有问题，
     * 实际只要点「换验证码」拿张新的、立刻提交就好 —— 所以文案里必须给出这条可操作建议。
     */
    /** 正方内部报错时的统一提示 */
    const val ERROR_PAGE = "教务这个页面暂时打不开（服务器内部报错）"

    /**
     * 教务的「先完成教学评价」拦截（v6.8）。
     *
     * 评教没做的账号访问成绩 / 班级课表 / 培养计划 / 等级考试 / 个人信息，都会拿到同一个
     * 214 字节脚本页。这跟「页面结构变了」「登录失效」都不一样，所以单独抛一条消息，
     * 由 [com.campusglass.edu.EduSync] 汇总成一句「先去评教」的提示。
     */
    const val EVAL_REQUIRED = "教务要求先完成教学评价"


    private const val SESSION_LOST =
        "登录状态没保住（验证码有效期很短，隔久了提交就会这样）。点「换验证码」刷新一张，然后马上点同步"

    private const val UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    data class Site(val label: String, val base: String)

    /** 金山学院是用户所在学院；校本部留作备选 */
    val SITES = listOf(
        Site("金山学院", "http://jsxyjwgl.fafu.edu.cn"),
        Site("校本部", "http://jwgl.fafu.edu.cn"),
    )

    val DEFAULT_SITE: Site get() = SITES.first()

    /** 课表页固定参数（正方左菜单里的功能号） */
    private const val GNMKDM = "N121601"

    /**
     * 培养计划的功能号（v6.3）。
     *
     * 注意和课表的 GNMKDM="N121601" 不一样：左菜单里「培养计划」是 N121606，
     * 后端对课表那个编号不校验所以老代码能通，新接口一律按菜单真实编号写。
     */
    const val GN_PLAN = "N121606"

    /** 成绩查询（xscjcx_dq.aspx）与个人信息（xsgrxx.aspx）的功能号，2026-11 实测 */
    const val GN_GRADE = "N121613"
    const val GN_PROFILE = "N121501"

    /**
     * 一次完整的抓取会话。每个会话内部有状态（前缀 / __VIEWSTATE / cookie），
     * 不能跨页面复用，也不能并发调用。
     */
    class Session(val site: Site = DEFAULT_SITE) {

        private var prefix = ""
        private var loginUrl = ""
        private var viewState = ""
        private val cookies = LinkedHashMap<String, String>()

        /**
         * 打开登录页并取回验证码图片字节（PNG/GIF，实测 72×27，显示时请放大）。
         *
         * 两台服务器部署不一样，这里是实测差异，别写死：
         *  - 校本部 jwgl：根路径 302 → /(会话ID)/default2.aspx（表单 action=default2.aspx，带前缀）
         *  - 金山学院 jsxyjwgl：根路径直接 200（表单 action=default.aspx，**没有**会话前缀）
         * 所以登录提交地址与验证码地址都从页面里的 form action / img src 现抓，
         * 没有前缀时按根路径拼，有前缀时按当前页面相对路径解析。
         */
        fun loadLoginPage(): ByteArray {
            cookies.clear()
            prefix = ""
            viewState = ""

            val first = get(site.base + "/")
            var html = first.text()
            var pageUrl = first.finalUrl.ifBlank { site.base + "/" }
            takePrefixFrom(pageUrl)

            if (findViewState(html).isBlank()) {
                // 根路径不是登录表单（跳转页 / 别的入口），再试一次传统地址
                val guess = sitePath("default2.aspx")
                val second = get(guess)
                html = second.text()
                pageUrl = second.finalUrl.ifBlank { guess }
                takePrefixFrom(pageUrl)
            }
            viewState = findViewState(html)
            if (viewState.isBlank()) {
                throw ZfsoftException("没有拿到登录页（可能教务处网站改版或手机网络异常），请稍后重试")
            }

            val action = formAction(html)
            loginUrl = if (action.isBlank()) {
                sitePath("default2.aspx")
            } else {
                absoluteUrl(action, pageUrl)
            }

            val codeSrc = captchaSrc(html)
            val codeUrl = if (codeSrc.isBlank()) {
                sitePath("CheckCode.aspx")
            } else {
                absoluteUrl(codeSrc, pageUrl)
            }
            val code = get(codeUrl, referer = loginUrl)
            if (code.code != 200 || code.bytes.size < 100) {
                throw ZfsoftException("验证码图片没下载下来（网络不稳），请重试")
            }
            return code.bytes
        }

        /** 登录；成功返回教务里的姓名（可能为空串），失败抛 [ZfsoftException] */
        fun login(studentId: String, password: String, code: String): String {
            if (studentId.isBlank()) throw ZfsoftException("请先填学号")
            if (password.isBlank()) throw ZfsoftException("请先填密码")
            if (viewState.isBlank()) throw ZfsoftException("验证码已过期，请点图片刷新后再试")

            val body = form(
                "__VIEWSTATE" to viewState,
                "txtUserName" to studentId.trim(),
                // 金山学院部署里可见的用户名框是 Textbox1（脚本再同步到 txtUserName），两个都带最稳
                "Textbox1" to studentId.trim(),
                "TextBox2" to password,
                "txtSecretCode" to code.trim(),
                "RadioButtonList1" to "学生",
                "Button1" to "",
                "lbLanguage" to "",
                "hidPdrs" to "",
                "hidsc" to "",
            )
            val resp = post(loginUrl, body, referer = loginUrl)
            if (resp.code in 300..399) {
                val loc = resp.location.orEmpty()
                if (loc.isBlank()) throw ZfsoftException("登录响应异常（跳转地址为空）")
                val next = absoluteUrl(loc, cur = loginUrl)
                takePrefixFrom(next)
                return runCatching { fetchName(studentId.trim()) }.getOrDefault("")
            }
            val msg = alertText(resp.text())
            throw ZfsoftException(msg.ifBlank { "登录失败：请核对学号、密码与验证码" })
        }

        /** 抓课表页 HTML（GB2312 解码后返回） */
        fun fetchScheduleHtml(studentId: String, name: String): String {
            val sid = percentEncode(studentId.trim())
            val url = sitePath(
                "xskbcx.aspx?xh=" + sid + "&xm=" + percentEncode(name) + "&gnmkdm=" + GNMKDM,
            )
            val referer = sitePath("xs_main.aspx?xh=" + sid)
            val resp = get(url, referer = referer)
            if (resp.code in 300..399) throw ZfsoftException(SESSION_LOST)
            val html = resp.text()
            if (html.contains("txtSecretCode") && html.contains("验证码")) {
                throw ZfsoftException(SESSION_LOST)
            }
            if (html.isBlank()) throw ZfsoftException("课表页返回了空内容，请重试")
            return html
        }

        /**
         * 抓任意「左菜单功能页」（考试查询 / 成绩查询 / 班级课表都走这里）。
         *
         * [path] 是页面文件名（如 "xskscx.aspx"），[gn] 是菜单功能号（如 "N121603"）。
         * 登录态失效时教务会 302 回登录页，这里统一抛 [ZfsoftException]，由调用方决定是
         * 整轮同步失败还是只丢这一页。
         */
        fun fetchModuleHtml(
            studentId: String,
            name: String,
            path: String,
            gn: String,
            /**
             * 是否带 `xm=姓名` 参数。补考查询页（xbkkscx.aspx）实测不管带不带 xm 都会 302 到
             * /zdy.htm?aspxerrorpath=/xbkkscx.aspx 的「ERROR - 系统繁忙」页（2026-11-30，
             * 同一会话其它页都正常），所以那一页按可选页处理：不带 xm、失败不打扰用户。
             */
            includeName: Boolean = true,
        ): String {
            val sid = percentEncode(studentId.trim())
            val query = if (includeName) {
                path + "?xh=" + sid + "&xm=" + percentEncode(name) + "&gnmkdm=" + gn
            } else {
                path + "?xh=" + sid + "&gnmkdm=" + gn
            }
            val url = sitePath(query)
            val referer = sitePath("xs_main.aspx?xh=" + sid)
            val resp = get(url, referer = referer)
            if (resp.code in 300..399) throw ZfsoftException(SESSION_LOST)
            val html = resp.text()
            if (html.contains("txtSecretCode") && html.contains("验证码")) {
                throw ZfsoftException(SESSION_LOST)
            }
            if (ZfsoftParser.isErrorPage(html)) throw ZfsoftException(ERROR_PAGE)
            if (ZfsoftParser.isEvaluationPage(html)) throw ZfsoftException(EVAL_REQUIRED)
            if (html.isBlank()) throw ZfsoftException("页面返回了空内容")
            // 排障用（Release 不打印）：某页解析不出东西时，先看这一页到底抓回了什么长度
            if (Log.isLoggable(TAG, Log.DEBUG)) {
                Log.d(TAG, path + " len=" + html.length + " grid=" + html.contains("DataGrid") +
                    " dbgrid=" + html.contains("DBGrid"))
                if (!html.contains("DataGrid") && !html.contains("DBGrid")) {
                    Log.d(TAG, path + " head=" + html.take(500).replace('\n', ' '))
                }
            }
            return html
        }

        /** 培养计划页 HTML（v6.3）：默认只显示第 1 学期，要 POST 一次把学期改成「全部」才拿得全 */
        fun fetchPlanHtml(studentId: String, name: String): String =
            fetchQueryHtml(studentId, name, "pyjh.aspx", GN_PLAN) { html ->
                mapOf(
                    "nj" to selectedOption(html, "nj"),
                    "xymc" to selectedOption(html, "xymc"),
                    "zymc" to selectedOption(html, "zymc"),
                    "xq" to "全部",
                    "kcxz" to "全部",
                    // 每页 300 条：整个专业的培养方案一般 20~80 条，一次拿完就不用翻页
                    "dpDBGrid:txtChoosePage" to "1",
                    "dpDBGrid:txtPageSize" to "300",
                    "Button1" to "",
                )
            }

        /**
         * 历年成绩页 HTML（v6.8）。
         *
         * 成绩页默认只列当前学期，页面上有「学年 / 学期」两个下拉 + 查询按钮（name=btnCx）。
         * 把两个下拉都设成「全部」再 POST，一次就能拿到入学以来所有学期的成绩 ——
         * 比按学期循环 POST 省 5~6 次往返，也避免某一学期请求失败打断整轮。
         */
        fun fetchAllGradesHtml(studentId: String, name: String): String =
            fetchQueryHtml(studentId, name, "xscjcx_dq.aspx", GN_GRADE) {
                mapOf(
                    "ddlxn" to "全部",
                    "ddlxq" to "全部",
                    // 按钮的 value 在页面上就是「 查  询 」（两边带空格），照抄原文最稳
                    "btnCx" to " 查  询 ",
                )
            }

        /** 个人信息页 HTML（v6.8）：只读 GET，解析端再按白名单取字段 */
        fun fetchProfileHtml(studentId: String, name: String): String =
            fetchModuleHtml(studentId, name, "xsgrxx.aspx", GN_PROFILE)

        /**
         * 抓「要先按条件查一次才出数据」的功能页（培养计划、空教室查询都是这种）。
         *
         * 流程：GET 页面拿 __VIEWSTATE → POST 回同一地址（带 [fields] 给的条件）→ 返回结果页 HTML。
         * [fields] 拿到 GET 回来的 HTML，所以可以读页面里的当前选中值再决定提交什么。
         */
        fun fetchQueryHtml(
            studentId: String,
            name: String,
            path: String,
            gn: String,
            fields: (html: String) -> Map<String, String>,
        ): String {
            val sid = percentEncode(studentId.trim())
            val url = sitePath(path + "?xh=" + sid + "&xm=" + percentEncode(name) + "&gnmkdm=" + gn)
            val referer = sitePath("xs_main.aspx?xh=" + sid)

            val first = get(url, referer = referer)
            if (first.code in 300..399) throw ZfsoftException(SESSION_LOST)
            val firstHtml = first.text()
            if (firstHtml.contains("txtSecretCode") && firstHtml.contains("验证码")) {
                throw ZfsoftException(SESSION_LOST)
            }
            if (firstHtml.isBlank()) throw ZfsoftException("查询页返回了空内容，请重试")
            if (ZfsoftParser.isErrorPage(firstHtml)) throw ZfsoftException(ERROR_PAGE)
            if (ZfsoftParser.isEvaluationPage(firstHtml)) throw ZfsoftException(EVAL_REQUIRED)
            val vs = findViewState(firstHtml)
            if (vs.isBlank()) {
                // 排障用（Release 不打印）：没拿到令牌时把这一页的超前 600 字打出来，
                // 一眼能看出是不是被踢回登录页 / 中了错误页 / 被限流。
                if (Log.isLoggable(TAG, Log.DEBUG)) {
                    Log.d(TAG, "query " + path + " noViewState len=" + firstHtml.length +
                        " head=" + firstHtml.take(600).replace('\n', ' '))
                }
                throw ZfsoftException("查询页没拿到表单令牌，请重试")
            }

            val pairs = listOf(
                "__EVENTTARGET" to "",
                "__EVENTARGUMENT" to "",
                "__VIEWSTATE" to vs,
            ) + fields(firstHtml).toList()
            val resp = post(url, form(*pairs.toTypedArray()), referer = url)
            if (resp.code in 300..399) throw ZfsoftException(SESSION_LOST)
            val html = resp.text()
            if (html.contains("txtSecretCode") && html.contains("验证码")) {
                throw ZfsoftException(SESSION_LOST)
            }
            if (html.isBlank()) throw ZfsoftException("查询页返回了空内容，请重试")
            if (ZfsoftParser.isErrorPage(html)) throw ZfsoftException(ERROR_PAGE)
            if (ZfsoftParser.isEvaluationPage(html)) throw ZfsoftException(EVAL_REQUIRED)
            return html
        }

        /** 从 `<select name=xxx>` 里取当前选中项的值；没有 selected 就取第一个 option */
        private fun selectedOption(html: String, name: String): String {
            val block = Regex(
                """(?is)<select[^>]*\bname\s*=\s*["']?""" + Regex.escape(name) + """["']?[^>]*>(.*?)</select>""",
            ).find(html)?.groupValues?.get(1) ?: return ""
            val options = Regex("""(?is)<option[^>]*>""").findAll(block).map { it.value }.toList()
            if (options.isEmpty()) return ""
            fun valueOf(tag: String): String =
                Regex("""\bvalue\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                    .find(tag)?.groupValues?.get(1).orEmpty()
            val selectedRe = Regex("""\bselected\b""", RegexOption.IGNORE_CASE)
            val picked = options.firstOrNull { selectedRe.containsMatchIn(it) }
            return valueOf(picked ?: options.first())
        }

        // ---------------- 内部实现 ----------------

        /**
         * 拼站点内的相对路径。
         *
         * 坑（v5.8 修）：校本部走 `/(会话ID)/` 前缀，金山学院**没有前缀**（根路径直接 200）。
         * 以前一律写 site.base + prefix + "xskbcx.aspx"，prefix 为空时会拼成
         * `http://jsxyjwgl.fafu.edu.cnxskbcx.aspx`（少了斜杠，域名变成一个不存在的主机），
         * 登录成功之后抓课表必然失败。所有同站路径都必须过这里。
         */
        private fun sitePath(relative: String): String =
            if (prefix.isEmpty()) site.base + "/" + relative else site.base + prefix + relative

        private class Resp(val code: Int, val bytes: ByteArray, val finalUrl: String, val location: String?) {
            fun text(): String = String(bytes, CHARSET)
        }

        private fun fetchName(studentId: String): String {
            val url = sitePath("xs_main.aspx?xh=" + percentEncode(studentId))
            val html = get(url, referer = sitePath("xs_main.aspx")).text()
            val raw = Regex("""id="xhxm"[^>]*>\s*([^<]+?)\s*<""").find(html)?.groupValues?.get(1).orEmpty()
            return raw.replace("同学", "").trim()
        }

        private fun request(url: String, method: String, body: ByteArray?, referer: String?): Resp {
            val conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection)
            try {
                conn.requestMethod = method
                conn.connectTimeout = 10_000
                conn.readTimeout = 20_000
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.setRequestProperty("User-Agent", UA)
                conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,image/*,*/*;q=0.8")
                conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
                if (referer != null) conn.setRequestProperty("Referer", referer)
                if (cookies.isNotEmpty()) {
                    conn.setRequestProperty(
                        "Cookie",
                        cookies.entries.joinToString("; ") { it.key + "=" + it.value },
                    )
                }
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    conn.setFixedLengthStreamingMode(body.size)
                    conn.outputStream.use { it.write(body) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
                collectCookies(conn)
                val location = conn.getHeaderField("Location")
                // 诊断日志：只在 debug 包 / 显式开日志的机器上输出（Log.isLoggable 默认只放行 INFO+）
                if (Log.isLoggable(TAG, Log.DEBUG)) {
                    val cookieNames = cookies.entries.joinToString(",") { it.key + "@" + it.value.length }
                    Log.d(TAG, "$method $url -> $code loc=${location.orEmpty()} cookies=[$cookieNames] prefix='$prefix'")
                }
                return Resp(code, bytes, url, location)
            } finally {
                conn.disconnect()
            }
        }

        private fun collectCookies(conn: HttpURLConnection) {
            val fields = conn.headerFields ?: return
            fields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value ?: emptyList() }
                .forEach { line ->
                    val pair = line.substringBefore(';')
                    val name = pair.substringBefore('=', "").trim()
                    val value = pair.substringAfter('=', "").trim()
                    if (name.isNotEmpty()) cookies[name] = value
                }
        }

        private fun get(url: String, referer: String? = null, maxHops: Int = 6): Resp {
            var cur = url
            var ref = referer
            var last = request(cur, "GET", null, ref)
            for (hop in 0 until maxHops) {
                val loc = last.location
                if (last.code !in 300..399 || loc.isNullOrBlank()) return last
                cur = absoluteUrl(loc, cur)
                ref = cur
                takePrefixFrom(cur)
                last = request(cur, "GET", null, ref)
            }
            return last
        }

        private fun post(url: String, body: ByteArray, referer: String?): Resp =
            request(url, "POST", body, referer)

        /** 从 URL 里抠出 /(会话ID)/ 前缀（含前后斜杠，拼地址时直接接在站点域名后面） */
        private fun takePrefixFrom(url: String) {
            val m = Regex("""https?://[^/]+(/\([^)]*\)/)""").find(url) ?: return
            prefix = m.groupValues[1]
        }

        private fun findViewState(html: String): String {
            Regex("""<input[^>]*name="__VIEWSTATE"[^>]*value="([^"]*)"""")
                .find(html)?.groupValues?.get(1)?.let { return it }
            return Regex("""<input[^>]*value="([^"]*)"[^>]*name="__VIEWSTATE"""")
                .find(html)?.groupValues?.get(1)
                ?: ""
        }

        /** 页面里登录表单的 action（相对地址原样返回） */
        private fun formAction(html: String): String =
            Regex("""<form[^>]*\baction\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.trim().orEmpty()

        /** 页面里验证码图片的 src（相对地址原样返回） */
        private fun captchaSrc(html: String): String {
            val img = Regex("""<img[^>]*\bid\s*=\s*["']icode["'][^>]*>""", RegexOption.IGNORE_CASE)
                .find(html)?.value
            if (img != null) {
                Regex("""\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(img)?.groupValues?.get(1)?.trim()?.let { if (it.isNotBlank()) return it }
            }
            return Regex("""\bsrc\s*=\s*["']([^"']*CheckCode[^"']*)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.get(1)?.trim().orEmpty()
        }

        private fun alertText(html: String): String =
            Regex("""alert\(\s*['"]([^'"]*)['"]\s*\)""").find(html)?.groupValues?.get(1).orEmpty()
    }

    /** 相对/绝对地址 → 绝对地址（按标准 URL 规则以 cur 为基准，保留 (会话ID)/ 目录前缀） */
    fun absoluteUrl(loc: String, cur: String): String {
        if (loc.startsWith("http://") || loc.startsWith("https://")) return loc
        return runCatching { URL(URL(cur), loc).toString() }.getOrDefault(loc)
    }

    /** GB2312 百分号编码（表单与 URL 参数通用） */
    fun percentEncode(s: String): String {
        val sb = StringBuilder()
        for (b in s.toByteArray(CHARSET)) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-' || ch == '_' || ch == '.' || ch == '~') {
                sb.append(ch)
            } else {
                sb.append('%')
                sb.append("0123456789ABCDEF"[c shr 4])
                sb.append("0123456789ABCDEF"[c and 0x0F])
            }
        }
        return sb.toString()
    }

    private fun form(vararg pairs: Pair<String, String>): ByteArray {
        val sb = StringBuilder()
        pairs.forEachIndexed { i, pair ->
            if (i > 0) sb.append('&')
            sb.append(percentEncode(pair.first)).append('=').append(percentEncode(pair.second))
        }
        return sb.toString().toByteArray(CHARSET)
    }
}
