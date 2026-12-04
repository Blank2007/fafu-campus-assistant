package com.campusglass.schedule

import java.util.UUID

/**
 * 正方教务系统课表 HTML 解析器（本机实测适配旧版 V6 的 xskbcx.aspx，同时兼容新版 /jwglxt）。
 *
 * 解析思路参考以下开源项目（仅借鉴思路，代码按本校正方实测结构调整重写）：
 *   - HF-CYGG/Dawn-Course（多校适配分层、DOM → 节次网格）
 *   - KerryChia/ruc-schedule-extension（表头列映射 → 星期）
 *   - YZune/WakeUpSchedule（正方登录与课表页结构）
 *
 * 本校（福建农林大学金山校区/金山学院，旧版 V6）课表的真实形态，2026-11 真机抓页面确认：
 *   表头 8 列：时间(colspan=2) 星期一 … 星期日；
 *   每个非空格子里按 <br> 分块，每门课固定 4 行：
 *       课程名
 *       周四第1,2节{第7-8周}     ← 上课时间 + 周次（自带星期与节次！）
 *       教师（可能带括号里的全名单）
 *       地点
 *   后面还可能跟 3 行调课信息： 2026年12月13日(08:00-09:30) / 正心207 / (调0190)
 *   同一格可能有多门课，所以「每门课 4 行」不能靠固定步长切，必须靠时间行做锚点。
 *
 * 因为表格用了 rowspan/colspan，单元格列号与星期并不一一对应（第1节行的格子会 rowspan 到第2节），
 * 所以主路径完全不看列号：只要格子里的时间行写着「周四第1,2节」，就直接采信。
 * 列位置推算只作为旧版无时间行 / 新版花括号格式的兜底。
 */
object ZfsoftParser {

    /**
     * 是不是正方的「ERROR - 系统繁忙」错误页。
     *
     * 教务有些页面会 302 到 /zdy.htm?aspxerrorpath=/xxx.aspx，但重定向后的页面正文里
     * 并没有 aspxerrorpath 字样（2026-11-30 实测：补考查询页 xbkkscx.aspx 不论带不带 xm
     * 参数都这样，同一会话其它页全正常），只能靠错误页模板特征认出来。
     * 认不出来的话，解析器只会回一句「页面结构变了」，把教务自己报错这件事盖掉。
     */
    fun isErrorPage(html: String): Boolean =
        html.contains("content_no") && html.contains("ERROR")

    /**
     * 教务的「请先完成教学评价」拦截页（v6.8）。
     *
     * 学校开了本学期评教之后，没评教的账号访问 成绩 / 班级课表 / 培养计划 / 等级考试 / 个人信息
     * 都会被塞回一个 214 字节的脚本页：
     * `alert('请先在“信息查询”/“学生教学评价”栏中完成评价工作后，才能进入系统。')`。
     * HTTP 状态 200、页面里也没有 DataGrid —— 如果按「页面结构变了」处理，用户只能看到一句糊话，
     * 根本猜不到是评教没做，所以必须单独认出来，直接告诉他去评教。
     *
     * 和 [isErrorPage] 不是一回事：错误页是教务自己崩了，这一页是教务在管我们要作业。
     */
    fun isEvaluationPage(html: String): Boolean =
        html.length < 4000 && (html.contains("学生教学评价") || html.contains("完成评价工作"))

    private const val MAX_PERIOD = 24

    /** 周次文本特征：用于判断单元格里哪一行是周次 */
    private val weekRe = Regex(
        """[0-9]{1,2}\s*[-~－—,，、]\s*[0-9]{1,2}\s*周|[0-9]{1,2}\s*周|第\s*[0-9]{1,2}\s*[-~－—,，、]\s*[0-9]{1,2}(?!\s*节)""",
    )

    /** 新版正方的花括号格式 */
    private val braceRe = Regex("""\{([^}]*)\}""")

    /** 第一列节次文本：「第1,2节」「1-2节」「第3节」 */
    private val periodLeadRe = Regex("""([0-9]{1,2})\s*(?:[-~－—,，、]\s*([0-9]{1,2}))?\s*节""")

    /** 上课时间行：「周四第1,2节」「周六第3,4,5节」（本校旧版每门课的第 2 行） */
    private val timeLineRe = Regex("""周([一二三四五六日天])\s*第\s*([0-9,，、\-~－—\s]{1,20}?)节""")

    /** 带属性的单元格：group1 = 属性串，group2 = 内容（用来读 rowspan/colspan） */
    private val cellFullRe = Regex("(?is)<t[dh]([^>]*)>(.*?)</t[dh]>")

    /** 整张表 */
    private val tableRe = Regex("(?is)<table[^>]*>(.*?)</table>")

    /** 调课信息的日期行：「2026年12月13日(08:00-09:30)」 */
    private val examDateRe = Regex("""^[0-9]{4}\s*年""")

    private val weekdayOfChar = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '日' to 7, '天' to 7,
    )

    private val rowRe = Regex("(?is)<tr[^>]*>(.*?)</tr>")
    private val cellRe = Regex("(?is)<t[dh][^>]*>(.*?)</t[dh]>")
    private val brRe = Regex("""(?is)<br\s*/?>""")
    private val tagRe = Regex("(?is)<[^>]+>")
    private val entityRe = Regex("""&#(\d+);""")

    /** 解析结果：课程列表 + 面向用户的提示（不是异常，解析能继续） */
    data class ParseResult(val courses: List<Course>, val warnings: List<String>) {
        /** 不同课程名数量（用于给用户展示「N 个时段 / M 门课」） */
        val courseNames: Int get() = courses.map { it.name }.distinct().size
    }

    fun parse(html: String): ParseResult {
        val warnings = mutableListOf<String>()
        if (html.isBlank()) return ParseResult(emptyList(), listOf("页面内容为空，可能没有加载完成"))

        val rows = rowRe.findAll(html).map { it.groupValues[1] }.toList()
        if (rows.isEmpty()) {
            return ParseResult(emptyList(), listOf("页面里没有找到课表表格（无 <tr>），请确认停在「学生个人课表」页面"))
        }

        // 主路径：格子里自带「周X第a,b节{周次}」，比按列号猜可靠得多
        val cells = rows.flatMap { row -> cellRe.findAll(row).map { rowText(it.groupValues[1]) } }
        val anchored = cells.flatMap { parseAnchored(it) }

        // 补充路径（v6.4）：有些课格子里**没有**「周X第a,b节」这一行，只写周次，比如体育：
        //     体育1（乒乓球） / {第3-19周|2节/周} / 朱有源 / 砺志田径场
        // 星期和节次只能从格子所在的列/行推出来。旧版只在主路径整页解析为空时才走按列推算，
        // 结果这种课在有其它正常课的页面里被静默丢掉（2026-12 同学反馈「缺少体育课信息」就是这个）。
        val byPosition = gridCourses(html)

        val merged = finish(anchored + byPosition)
        if (merged.isNotEmpty()) return ParseResult(merged, warnings)

        // 兜底路径：按表头列位置推算星期 + 按行序推算节次（老逻辑，保留给结构和本校不同的正方版本）
        return parseByGrid(rows, warnings)
    }

    /**
     * 按格子位置补抓「没有上课时间行」的课。
     *
     * 做法：把含「星期一」表头的那张表按 rowspan/colspan 展开成网格，列 → 星期、行 → 节次，
     * 然后对每个格子里的「没有上课时间行」的段落做位置解析（有时间的段落主路径已处理，不能重复算）。
     * 只认表头表，避免把课表页下面的「调停补课 / 实践课」附表当成课程。
     *
     * 判定刻意保守在「表头能认出星期」这一条上，其余全部走宽松路线：节次没有就按行号推、
     * 格子文字行序不认识就按「带周次的行」定位课名。判定写死会让整门课静默消失，比多报更糟。
     */
    private fun gridCourses(html: String): List<Course> {
        val tables = tableRe.findAll(html).map { it.groupValues[1] }.toList()
        val sources = if (tables.isEmpty()) listOf(html) else tables
        val out = mutableListOf<Course>()
        sources.forEach { tableHtml ->
            val rows = rowRe.findAll(tableHtml).map { it.groupValues[1] }.toList()
            if (rows.isEmpty()) return@forEach
            val occupied = HashMap<Long, String>()
            // 起点格子的 rowspan：一门课跨几节课，末尾节次要靠它算出来（体育格只写「2节/周」）
            val rowSpans = HashMap<Long, Int>()
            var maxCol = 0
            rows.forEachIndexed { r, rowHtml ->
                var c = 0
                cellFullRe.findAll(rowHtml).forEach { m ->
                    while (occupied.containsKey(r * 1000L + c)) c++
                    val rs = attrInt(m.groupValues[1], "rowspan")
                    val cs = attrInt(m.groupValues[1], "colspan")
                    rowSpans[r * 1000L + c] = rs
                    val text = rowText(m.groupValues[2])
                    for (dr in 0 until rs) {
                        for (dc in 0 until cs) occupied[(r + dr) * 1000L + (c + dc)] = text
                    }
                    c += cs
                    if (c > maxCol) maxCol = c
                }
            }
            val headerRow = rows.indices.firstOrNull { r ->
                (0..maxCol).any { c -> weekdayOfText(occupied[r * 1000L + c].orEmpty()) > 0 }
            } ?: return@forEach
            val weekdayAt = mutableMapOf<Int, Int>()
            for (c in 0..maxCol) {
                val w = weekdayOfText(occupied[headerRow * 1000L + c].orEmpty())
                if (w > 0) weekdayAt[c] = w
            }
            if (weekdayAt.isEmpty()) return@forEach
            val firstWeekdayCol = weekdayAt.keys.min()

            // 有的课表把节次写在行里（「第1节」），有的压根不写、只能按行号推。
            // 先看整表有没有节次文字，没有就退化成「表头后第 n 行 = 第 n 节」。
            val hasPeriodText = (headerRow + 1 until rows.size).any { r ->
                (0 until firstWeekdayCol).any { c ->
                    periodLeadRe.containsMatchIn(occupied[r * 1000L + c].orEmpty())
                }
            }

            for (r in headerRow + 1 until rows.size) {
                var sp = 0
                var ep = 0
                for (c in 0 until firstWeekdayCol) {
                    periodLeadRe.find(occupied[r * 1000L + c].orEmpty())?.let { m ->
                        val a = m.groupValues[1].toIntOrNull() ?: 0
                        val b = m.groupValues[2].toIntOrNull() ?: a
                        if (a in 1 until MAX_PERIOD && b >= a && b <= MAX_PERIOD) {
                            sp = a
                            ep = b
                        }
                    }
                }
                if (sp <= 0) {
                    if (!hasPeriodText) sp = (r - headerRow).coerceIn(1, MAX_PERIOD - 1).also { ep = it }
                    if (sp <= 0) continue
                }
                weekdayAt.forEach { (c, w) ->
                    // 只处理起点格子，被上面跨行盖住的位置跳过（否则一门课会被算成两条）
                    val span = rowSpans[r * 1000L + c] ?: return@forEach
                    val text = occupied[r * 1000L + c].orEmpty()
                    if (text.isBlank()) return@forEach
                    // 跨 n 行 = 连上 n 节（体育格没有时间行，只能这样推末尾节次）
                    val cellEnd = if (span > 1) (sp + span - 1).coerceAtMost(MAX_PERIOD - 1) else ep
                    // 只给「没有上课时间行」的段落做位置解析：有时间的段落主路径已经出过结果，
                    // 同一格里两种混排时也不会重复（v6.4：以前是整格有时间就跳过，混排格会丢课）
                    looseBlocks(text).forEach { block ->
                        out += parsePositionCell(block, w, sp, cellEnd)
                    }
                }
            }
        }
        return out
    }

    /**
     * 把一个格子切成「不含上课时间行」的段落。
     *
     * 一格塞多门课很常见（本校周四 1-2 节那格就有 3 门）。带「周X第a,b节」的行本身是课程的锚点，
     * 主路径靠它出结果；这些行之外的连续文字（课名/周次/教师/地点）就落在段落里，
     * 由位置解析补出来。这样同一格里「有时间行的课」和「没有时间行的课」混排也不会漏。
     */
    private fun looseBlocks(text: String): List<String> {
        val blocks = mutableListOf<String>()
        val cur = mutableListOf<String>()
        text.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
            if (timeLineRe.containsMatchIn(line)) {
                if (cur.isNotEmpty()) {
                    blocks += cur.joinToString("\n")
                    cur.clear()
                }
            } else {
                cur += line
            }
        }
        if (cur.isNotEmpty()) blocks += cur.joinToString("\n")
        // 段落里必须有周次才有意义，否则只是上一门课的教师/地点残留
        return blocks.filter { weekRe.containsMatchIn(it) }
    }

    /**
     * 一段没有上课时间行的文字 → 一门课（星期/节次由格子位置给出）。
     *
     * 判定尽量宽松（v6.4）：不假设「第一行一定是课名」——先找带周次的那行，它前面第一个
     * 有意义的行才是课名；只有「课名 + 周次」两行也认；教师/地点谁前谁后都能认。
     * 之所以要放宽：各校 / 各学期正方导出的格子行序并不统一，写死「课名在第 1 行、教师在第 3 行」
     * 一旦碰到体育这种「课名 / 周次 / 教师 / 地点」就整门课消失。
     */
    private fun parsePositionCell(text: String, weekday: Int, sp: Int, ep: Int): List<Course> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val weekIdx = lines.indices.firstOrNull { weekRe.containsMatchIn(lines[it]) } ?: return emptyList()
        val weekLine = lines[weekIdx]
        val weeks = parseWeeks(weekLine)
        if (weeks.isEmpty()) return emptyList()
        val braceLocation = braceRe.find(weekLine)?.groupValues?.get(1)
            ?.split("|")?.getOrNull(2)?.trim().orEmpty()
        val after = (weekIdx + 1 until lines.size).map { lines[it] }
            .filter { !isMetaLine(it) && it != weekLine }
        // 行序有两种：老版「课名 / 教师 / 周次 / 地点」，新版（体育常见）「课名 / 周次 / 教师 / 地点」。
        // 判据只有一条：周次行后面还剩几行。剩 2 行及以上说明教师、地点都在周次之后，课名就紧挨在周次前面；
        // 只剩 1 行说明教师写在周次前面（老格式），课名是这段的第一行。
        // 这样写是因为「第一行一定是课名」在混排格子里会错——上一门课的教师/地点行会排在前面。
        val teacher: String
        val location: String
        val name: String
        if (after.size >= 2) {
            name = lines.take(weekIdx).lastOrNull { !isMetaLine(it) } ?: return emptyList()
            teacher = after[0]
            location = after[1]
        } else {
            name = lines.take(weekIdx).firstOrNull { !isMetaLine(it) } ?: return emptyList()
            val before = lines.take(weekIdx).filter { it != name && !isMetaLine(it) }
            teacher = before.firstOrNull().orEmpty()
            location = after.firstOrNull() ?: braceLocation
        }
        return listOf(newCourse(name, teacher, location, weekday, sp, ep, weeks))
    }

    /** rowspan/colspan 取整数，缺省 1，并夹到合理范围（防止教务写出 9999 把网格撑爆） */
    private fun attrInt(attrs: String, name: String): Int {
        val raw = Regex("(?i)\\b" + name + "\\s*=\\s*[\"']?(\\d+)")
            .find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1
        return raw.coerceIn(1, if (name == "rowspan") 40 else 16)
    }

    /** 表头文字 → 星期（1..7），认「星期一」和「周一」两种写法 */
    private fun weekdayOfText(cell: String): Int {
        val t = cell.replace(Regex("\\s+"), "")
        return when {
            t.contains("星期一") || t.contains("周一") -> 1
            t.contains("星期二") || t.contains("周二") -> 2
            t.contains("星期三") || t.contains("周三") -> 3
            t.contains("星期四") || t.contains("周四") -> 4
            t.contains("星期五") || t.contains("周五") -> 5
            t.contains("星期六") || t.contains("周六") -> 6
            t.contains("星期日") || t.contains("星期天") || t.contains("周日") -> 7
            else -> 0
        }
    }

    /** 主路径：从一个单元格文本里，按「上课时间行」为锚点切出一门门课 */
    private fun parseAnchored(text: String): List<Course> {
        if (text.isBlank()) return emptyList()
        val lines = text.lines().map { it.trim() }
        val out = mutableListOf<Course>()
        lines.forEachIndexed { i, line ->
            val tm = timeLineRe.find(line) ?: return@forEachIndexed
            val weekday = weekdayOfChar[tm.groupValues[1].firstOrNull()] ?: return@forEachIndexed
            val periods = Regex("[0-9]{1,2}").findAll(tm.groupValues[2])
                .mapNotNull { it.value.toIntOrNull() }
                .filter { it in 1..MAX_PERIOD }
                .toList()
            if (periods.isEmpty()) return@forEachIndexed
            val inner = braceRe.find(line)?.groupValues?.get(1).orEmpty()
            // 新版正方把「周X第a,b节」塞进花括号里（{第1-16周|周一第3,4节|教室}），上一行是教师不是课程名，
            // 那种结构交给兜底路径处理，这里只认旧版「周X第a,b节{周次}」的行内写法。
            if (inner.split("|").let { it.size >= 2 && it[1].contains("节") }) return@forEachIndexed
            val weeks = parseWeeks(inner.ifBlank { line })
            if (weeks.isEmpty()) return@forEachIndexed
            val name = lines.getOrNull(i - 1).orEmpty()
            if (name.isBlank() || timeLineRe.containsMatchIn(name)) return@forEachIndexed
            out += newCourse(
                name = name,
                teacher = lines.getOrNull(i + 1)?.takeUnless { isMetaLine(it) }.orEmpty(),
                location = lines.getOrNull(i + 2)?.takeUnless { isMetaLine(it) }.orEmpty(),
                weekday = weekday,
                sp = periods.min(),
                ep = periods.max(),
                weeks = weeks,
            )
        }
        return out
    }

    /** 调课信息、空行之类不该被当成教师/地点的行 */
    private fun isMetaLine(raw: String): Boolean {
        val t = raw.trim()
        if (t.isEmpty()) return true
        if (t.startsWith("(") || t.startsWith("（")) return true
        if (examDateRe.containsMatchIn(t)) return true
        if (timeLineRe.containsMatchIn(t)) return true
        return t.none { it.isLetterOrDigit() }
    }

    /** 兜底：老的表头列映射 + 行序推节次 */
    private fun parseByGrid(rows: List<String>, warnings: MutableList<String>): ParseResult {
        val headerIdx = rows.indexOfFirst {
            val t = rowText(it)
            t.contains("星期一") || t.contains("周一")
        }
        if (headerIdx < 0) {
            return ParseResult(emptyList(), listOf("没有找到含「星期一」的表头行，可能停在了登录页或首页"))
        }

        val headerCells = cellRe.findAll(rows[headerIdx]).map { rowText(it.groupValues[1]) }.toList()
        val colWeekday = headerCells.map { cell ->
            when {
                cell.contains("星期一") || cell.contains("周一") -> 1
                cell.contains("星期二") || cell.contains("周二") -> 2
                cell.contains("星期三") || cell.contains("周三") -> 3
                cell.contains("星期四") || cell.contains("周四") -> 4
                cell.contains("星期五") || cell.contains("周五") -> 5
                cell.contains("星期六") || cell.contains("周六") -> 6
                cell.contains("星期日") || cell.contains("星期天") || cell.contains("周日") -> 7
                else -> 0
            }
        }
        if (colWeekday.none { it > 0 }) {
            return ParseResult(emptyList(), listOf("表头里没认出星期列（应为「星期一…星期日」）"))
        }

        val dataRows = rows.drop(headerIdx + 1).filter { cellRe.containsMatchIn(it) }
        if (dataRows.isEmpty()) return ParseResult(emptyList(), listOf("表头下面没有数据行"))

        val fromFirstCol = dataRows.map { row ->
            val firstText = cellRe.findAll(row).firstOrNull()?.let { rowText(it.groupValues[1]) }.orEmpty()
            periodLeadRe.find(firstText)?.let { m ->
                val a = m.groupValues[1].toIntOrNull() ?: 0
                val b = m.groupValues[2].toIntOrNull() ?: a
                if (a in 1 until MAX_PERIOD && b >= a && b <= MAX_PERIOD) a to b else null
            }
        }
        val useFirstCol = fromFirstCol.count { it != null } * 2 >= dataRows.size
        val pairs = !useFirstCol && dataRows.size < 10

        val courses = mutableListOf<Course>()
        dataRows.forEachIndexed { ri, row ->
            val range = fromFirstCol[ri] ?: if (pairs) {
                (ri * 2 + 1) to (ri * 2 + 2)
            } else {
                (ri + 1) to (ri + 1)
            }
            cellRe.findAll(row).forEachIndexed { ci, cellMatch ->
                val weekday = colWeekday.getOrNull(ci) ?: 0
                if (weekday <= 0) return@forEachIndexed
                val text = rowText(cellMatch.groupValues[1])
                if (text.isNotBlank()) courses += parseCell(text, weekday, range.first, range.second)
            }
        }

        val valid = finish(courses)
        if (valid.isEmpty()) warnings += "表格解析为空，可能是课表还没生成（新选课需要教务先排课）"
        return ParseResult(valid, warnings)
    }

    /**
     * 去重、截断、丢掉明显无效的条目。
     *
     * 去重键必须带上教师和地点（v6.4 修）：同学反馈过「课表抓取不完整」，核对时发现旧键只到
     * 「课名+星期+节次+周次」，同名同节次同周次但**不同教室/不同老师**的两条课（教务排课里
     * 确实会有，比如同一门课分两个教学班落在同一时间格）会被当成重复合并成一条，等于悄悄
     * 少抓一门。加上教师和地点之后只有真正完全一样的条目才会合并。
     */
    private fun finish(courses: List<Course>): List<Course> = courses
        .filter { it.name.isNotBlank() && it.weeks.isNotEmpty() && it.weekday in 1..7 }
        .map { it.copy(name = it.name.take(60)) }
        .distinctBy {
            listOf(
                it.name, it.weekday, it.startPeriod, it.endPeriod,
                it.weeks.toString(), it.teacher, it.location,
            )
        }

    /** 单元格文本 → 课程列表（新版花括号格式 / 旧版 4 行组） */
    private fun parseCell(text: String, weekday: Int, pStart: Int, pEnd: Int): List<Course> {
        val out = mutableListOf<Course>()

        val braces = braceRe.findAll(text).toList()
        if (braces.isNotEmpty()) {
            braces.forEachIndexed { idx, brace ->
                val headFrom = if (idx == 0) 0 else braces[idx - 1].range.last + 1
                val head = text.substring(headFrom, brace.range.first)
                    .lines().map { it.trim() }.filter { it.isNotEmpty() }
                val parts = brace.groupValues[1].split("|").map { it.trim() }
                val weeks = parseWeeks(parts.firstOrNull().orEmpty())
                var sp = pStart
                var ep = pEnd
                Regex("""周([一二三四五六日天])\s*第?\s*([0-9]{1,2})\s*[-~－—]?\s*([0-9]{1,2})?""")
                    .find(parts.getOrNull(1).orEmpty())?.let { m ->
                        val a = m.groupValues[2].toIntOrNull()
                        val b = m.groupValues[3].toIntOrNull()
                        if (a != null) { sp = a; ep = b ?: a }
                    }
                if (weeks.isNotEmpty()) {
                    out += newCourse(head.firstOrNull().orEmpty(), head.getOrNull(1).orEmpty(),
                        parts.getOrNull(2).orEmpty(), weekday, sp, ep, weeks)
                }
            }
            return out
        }

        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        var i = 0
        while (i < lines.size) {
            val remain = lines.size - i
            var name = ""
            var teacher = ""
            var week = ""
            var location = ""
            when {
                remain >= 4 && weekRe.containsMatchIn(lines[i + 2]) -> {
                    name = lines[i]; teacher = lines[i + 1]; week = lines[i + 2]; location = lines[i + 3]; i += 4
                }
                remain >= 3 && weekRe.containsMatchIn(lines[i + 1]) -> {
                    name = lines[i]; week = lines[i + 1]; location = lines[i + 2]; i += 3
                }
                remain >= 3 && weekRe.containsMatchIn(lines[i + 2]) -> {
                    name = lines[i]; teacher = lines[i + 1]; week = lines[i + 2]; i += 3
                }
                else -> {
                    name = lines[i]
                    week = lines.firstOrNull { weekRe.containsMatchIn(it) }.orEmpty()
                    location = lines.lastOrNull { it != name && it != week }.orEmpty()
                    i = lines.size
                }
            }
            val weeks = parseWeeks(week)
            if (name.isNotBlank() && weeks.isNotEmpty()) {
                out += newCourse(name, teacher, location, weekday, pStart, pEnd, weeks)
            }
        }
        return out
    }

    private fun newCourse(
        name: String, teacher: String, location: String,
        weekday: Int, sp: Int, ep: Int, weeks: Set<Int>,
    ): Course = Course(
        id = UUID.randomUUID().toString(),
        name = name.trim(),
        teacher = teacher.trim(),
        location = location.trim(),
        weekday = weekday,
        startPeriod = sp.coerceIn(1, MAX_PERIOD),
        endPeriod = ep.coerceIn(sp.coerceIn(1, MAX_PERIOD), MAX_PERIOD),
        weeks = weeks,
    )

    /** 周次文本解析：1-16周 / 1-8周(单) / 2-15周|双周 / 3,5,7周 / 第1-16周 */
    fun parseWeeks(raw: String): Set<Int> {
        if (raw.isBlank()) return emptySet()
        val single = raw.contains("单")
        val even = raw.contains("双")
        val base = raw.substringBefore("周").ifBlank { raw }
        val weeks = mutableSetOf<Int>()
        Regex("""[0-9]{1,2}\s*[-~－—]\s*[0-9]{1,2}""").findAll(base).forEach { m ->
            val r = m.value.split(Regex("""\s*[-~－—]\s*"""))
            val a = r.getOrNull(0)?.toIntOrNull() ?: 0
            val b = r.getOrNull(1)?.toIntOrNull() ?: 0
            if (a > 0 && b >= a) weeks += a..b
        }
        val rest = base.replace(Regex("""[0-9]{1,2}\s*[-~－—]\s*[0-9]{1,2}"""), " ")
        Regex("""[0-9]{1,2}""").findAll(rest).forEach { m ->
            val n = m.value.toIntOrNull() ?: 0
            if (n > 0) weeks += n
        }
        return weeks.filter { w ->
            when {
                single -> w % 2 == 1
                even -> w % 2 == 0
                else -> true
            }
        }.filter { it <= ScheduleStore.MAX_WEEK }.toSet()
    }

    /** HTML → 纯文本：<br> 与 </p> 变换行，去标签，解实体 */
    private fun rowText(html: String): String {
        val withBreaks = brRe.replace(html, "\n").replace(Regex("(?is)</p>"), "\n")
        var text = tagRe.replace(withBreaks, "")
        text = entityRe.replace(text) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code == null) m.value else String(Character.toChars(code))
        }
        return text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace('\u00a0', ' ')
            .lines().joinToString("\n") { it.trim() }.trim()
    }
}
