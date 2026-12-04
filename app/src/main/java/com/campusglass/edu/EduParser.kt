package com.campusglass.edu

/**
 * 教务数据的 HTML 解析（v5.7 新增）。
 *
 * 对应四个页面（2026-11 用真账号实测结构，改动前请重新抓一份比对）：
 *   - xskscx.aspx       学生考试查询：table#DataGrid1，8 列
 *   - xscjcx_dq.aspx    成绩查询：table#tbXsxx（学期标题 + 学院/专业/行政班）+ table#DataGrid1（14 列）
 *   - tjkbcx.aspx       班级课表：table#Table3 里的「实践课(或无上课时间)信息」+ table#DBGrid（调停补课）
 *   - pyjh.aspx         培养计划（v6.3）：table#DBGrid，16 列
 *   - xsdjkscx.aspx     等级考试（v6.3）：table#DataGrid1，10 列
 *   - xsbkkscx.aspx     补考安排（v6.3）：table#DataGrid1，7 列（无「校区」，与考试表共用解析）
 *
 * 解析原则：
 *  1. 一律**按表头文字定位列**，不写死列号 —— 教务加一列（比如「备注」）不会把整行错位；
 *  2. 解析不出就返回空列表，绝不抛异常：宁可少显示，也不能因为某学期格式变了让整个同步失败；
 *  3. 保留原文（时间、成绩可能不是数字），格式化交给 UI。
 */
object EduParser {

    /** 三个页面解析后的合计结果 */
    data class Result(
        val snapshot: EduSnapshot,
        val warnings: List<String>,
    )

    fun parseAll(
        examHtml: String,
        gradeHtml: String,
        classHtml: String,
        planHtml: String = "",
        levelHtml: String = "",
        retakeHtml: String = "",
    ): Result {
        val warnings = mutableListOf<String>()

        val grades = parseGrades(gradeHtml, warnings)
        val exams = parseExams(examHtml, warnings)
        val extra = parseClassExtra(classHtml, warnings)
        // 培养计划抓失败时 planHtml 为空：不算错误，只少一段数据（老版本教务可能没有这页）
        val plan = if (planHtml.isBlank()) emptyList() else parsePlan(planHtml, warnings)
        // 等级考试 / 补考同理：页面抓失败只少一段，不影响整轮同步
        val levels = if (levelHtml.isBlank()) emptyList() else parseLevels(levelHtml, warnings)
        val retakes = if (retakeHtml.isBlank()) emptyList() else parseRetakes(retakeHtml, warnings)

        val snapshot = EduSnapshot(
            syncedAt = System.currentTimeMillis(),
            termLabel = grades.termLabel,
            college = grades.college,
            profession = grades.profession,
            clazz = grades.clazz,
            exams = exams,
            grades = grades.items,
            practice = extra.practice,
            adjusts = extra.adjusts,
            plan = plan,
            retakes = retakes,
            levels = levels,
        )
        return Result(snapshot, warnings)
    }

    // ───────────────────────── 考试 ─────────────────────────

    fun parseExams(html: String, warnings: MutableList<String>): List<Exam> =
        parseExamTable(
            html = html,
            warnings = warnings,
            missTable = "考试页里没找到成绩表（可能被重定向到登录页），本轮没有更新考试安排",
            missHeader = "考试页结构变了（表头里没有「考试时间」），本轮跳过考试安排",
        )

    /**
     * 补考安排（xsbkkscx.aspx，7 列：选课课号/课程名称/姓名/考试时间/考试地点/座位号/考试形式，v6.3）。
     *
     * 表结构跟期末考试的 8 列几乎一样（只少一列「校区」），所以复用同一套列定位和行解析；
     * 单独一个列表是因为这数据只在补考季才有，界面要单独成节。
     */
    fun parseRetakes(html: String, warnings: MutableList<String>): List<Exam> =
        parseExamTable(
            html = html,
            warnings = warnings,
            missTable = "补考页里没找到考试表（可能被重定向到登录页），本轮没有更新补考安排",
            missHeader = "补考页结构变了（表头里没有「考试时间」），本轮跳过补考安排",
        )

    /** 考试 / 补考共用：两张表列名几乎一致，只有缺失的列取不到值而已 */
    private fun parseExamTable(
        html: String,
        warnings: MutableList<String>,
        missTable: String,
        missHeader: String,
    ): List<Exam> {
        // 空串 = 这一页根本没抓到（被评教拦住 / 网络失败 / 会话过期），失败原因已经在
        // 同步结果页单独说过了。这里再报一句「页面结构变了」只会让人以为教务改版（v6.5 修）。
        if (html.isBlank()) return emptyList()
        val table = HtmlLite.findTableById(html, "DataGrid1")
        if (table == null) {
            warnings += missTable
            return emptyList()
        }
        val rows = HtmlLite.tableRows(table)
        if (rows.size < 2) return emptyList()

        val header = rows.first()
        val col = header.indexOf("考试时间")
        if (col < 0) {
            // 成绩页也是 id=DataGrid1，但表头没有「考试时间」，说明抓到的不是考试页
            warnings += missHeader
            return emptyList()
        }
        val cCourse = header.indexOfFirst { it.contains("课程名称") }
        val cTime = col
        val cPlace = header.indexOfFirst { it.contains("考试地点") }
        val cForm = header.indexOfFirst { it.contains("考试形式") }
        val cSeat = header.indexOfFirst { it.contains("座位") }
        val cCampus = header.indexOfFirst { it.contains("校区") }
        val cNo = header.indexOfFirst { it.contains("选课课号") || it.contains("课程号") }

        val out = mutableListOf<Exam>()
        rows.drop(1).forEach { cells ->
            fun at(i: Int): String = if (i in cells.indices) cells[i] else ""
            val timeText = at(cTime)
            val course = at(cCourse)
            if (course.isBlank() && timeText.isBlank()) return@forEach
            val (date, start, end) = parseExamTime(timeText)
            out += Exam(
                course = course,
                timeText = timeText,
                date = date,
                startTime = start,
                endTime = end,
                place = at(cPlace),
                form = at(cForm),
                seat = at(cSeat),
                campus = at(cCampus),
                courseNo = at(cNo),
            )
        }
        return out.distinctBy { it.courseNo to it.timeText to it.course }
    }

    /** 「2026年12月13日(08:00-09:30)」→ (yyyy-MM-dd, 08:00, 09:30) */
    private val examTimeRe = Regex(
        """([0-9]{4})\s*年\s*([0-9]{1,2})\s*月\s*([0-9]{1,2})\s*日""",
    )
    private val examClockRe = Regex("""([0-9]{1,2}:[0-9]{2})\s*[-~—]\s*([0-9]{1,2}:[0-9]{2})""")

    private fun parseExamTime(text: String): Triple<String, String, String> {
        val d = examTimeRe.find(text)
        val date = if (d != null) {
            val m = d.groupValues[2].toIntOrNull() ?: 0
            val day = d.groupValues[3].toIntOrNull() ?: 0
            if (m in 1..12 && day in 1..31) {
                "%04d-%02d-%02d".format(d.groupValues[1].toIntOrNull() ?: 0, m, day)
            } else ""
        } else ""
        val c = examClockRe.find(text)
        val start = c?.groupValues?.get(1)?.let { padClock(it) }.orEmpty()
        val end = c?.groupValues?.get(2)?.let { padClock(it) }.orEmpty()
        return Triple(date, start, end)
    }

    private fun padClock(s: String): String = s.split(":").let {
        if (it.size == 2) "%02d:%02d".format(it[0].toIntOrNull() ?: 0, it[1].toIntOrNull() ?: 0) else s
    }

    // ─────────────────────── 等级考试 ───────────────────────

    /**
     * 等级考试成绩（xsdjkscx.aspx，10 列，v6.3）：
     * 学年 / 学期 / 等级考试名称 / 准考证号 / 考试日期 / 成绩 / 听力成绩 / 阅读成绩 / 写作成绩 / 综合成绩。
     *
     * 本账号这张表是空的（还没考四六级），所以「只有表头」必须当成正常空态、不报警告；
     * 只有表头结构对不上才提示。四六级各分项成绩只在大表里有，别把「成绩」和「综合成绩」混成一个字段。
     */
    fun parseLevels(html: String, warnings: MutableList<String>): List<LevelExam> {
        // 空串 = 这一页根本没抓到（被评教拦住 / 网络失败 / 会话过期），失败原因已经在
        // 同步结果页单独说过了。这里再报一句「页面结构变了」只会让人以为教务改版（v6.5 修）。
        if (html.isBlank()) return emptyList()
        val table = HtmlLite.findTableById(html, "DataGrid1")
        if (table == null) {
            warnings += "等级考试页里没找到成绩表（可能被重定向到登录页），本轮没有更新等级考试"
            return emptyList()
        }
        val rows = HtmlLite.tableRows(table)
        if (rows.size < 2) return emptyList()   // 只有表头 = 还没考过，正常

        val head = rows.first()
        fun col(vararg keys: String): Int = head.indexOfFirst { h -> keys.any { h.contains(it) } }
        val cName = col("等级考试名称")
        if (cName < 0) {
            warnings += "等级考试页结构变了（表头里没有「等级考试名称」），本轮跳过等级考试"
            return emptyList()
        }
        val cYear = col("学年")
        val cTerm = col("学期")
        val cTicket = col("准考证")
        val cDate = col("考试日期")
        val cScore = head.indexOfFirst { it.trim() == "成绩" }
        val cListen = col("听力成绩")
        val cRead = col("阅读成绩")
        val cWrite = col("写作成绩")
        val cTotal = col("综合成绩")

        return rows.drop(1).mapNotNull { cells ->
            fun at(i: Int): String = if (i >= 0 && i in cells.indices) cells[i].trim() else ""
            val name = at(cName)
            if (name.isBlank()) return@mapNotNull null
            LevelExam(
                year = at(cYear),
                term = at(cTerm),
                name = name,
                ticket = at(cTicket),
                dateText = at(cDate),
                score = at(cScore),
                listen = at(cListen),
                read = at(cRead),
                write = at(cWrite),
                total = at(cTotal),
            )
        }.distinctBy { it.name to it.dateText to it.score }
    }

    // ───────────────────────── 成绩 ─────────────────────────

    data class GradeSheet(
        val termLabel: String,
        val college: String,
        val profession: String,
        val clazz: String,
        val items: List<Grade>,
    )

    fun parseGrades(html: String, warnings: MutableList<String>): GradeSheet {
        // 空串 = 这一页根本没抓到（被评教拦住 / 网络失败 / 会话过期），失败原因已经在
        // 同步结果页单独说过了。这里再报一句「页面结构变了」只会让人以为教务改版（v6.5 修）。
        if (html.isBlank()) return GradeSheet("", "", "", "", emptyList())
        val header = HtmlLite.findTableById(html, "tbXsxx")
        val info = parseStudentInfo(if (header != null) HtmlLite.text(header) else HtmlLite.text(html))

        val table = HtmlLite.findTableById(html, "DataGrid1")
        if (table == null) {
            warnings += "成绩页里没找到成绩表（可能被重定向到登录页），本轮没有更新成绩"
            return GradeSheet(info.term, info.college, info.profession, info.clazz, emptyList())
        }
        val rows = HtmlLite.tableRows(table)
        if (rows.size < 2) {
            return GradeSheet(info.term, info.college, info.profession, info.clazz, emptyList())
        }

        val head = rows.first()
        fun col(vararg keys: String): Int = head.indexOfFirst { h -> keys.any { h.contains(it) } }
        val cYear = col("学年")
        val cTerm = col("学期")
        val cCode = col("课程代码", "课程号")
        val cName = col("课程名称")
        val cNature = col("课程性质")
        val cCredit = col("学分")
        val cScore = head.indexOfFirst { it.trim() == "成绩" }
        val cMakeup = col("补考成绩")
        val cRetake = col("重修")
        val cCollege = col("开课学院")
        val cGpa = col("绩点")
        val cNote = col("备注")

        if (cName < 0 || cCredit < 0) {
            warnings += "成绩表表头无法识别（没有「课程名称」或「学分」列），本轮跳过成绩"
            return GradeSheet(info.term, info.college, info.profession, info.clazz, emptyList())
        }

        val items = rows.drop(1).mapNotNull { cells ->
            fun at(i: Int): String = if (i >= 0 && i in cells.indices) cells[i] else ""
            val name = at(cName)
            if (name.isBlank()) return@mapNotNull null
            Grade(
                year = at(cYear),
                term = at(cTerm),
                code = at(cCode),
                name = name,
                nature = at(cNature),
                credit = at(cCredit).toDoubleOrNull() ?: 0.0,
                score = at(cScore),
                gpa = at(cGpa).toDoubleOrNull(),
                makeupScore = at(cMakeup),
                retake = at(cRetake),
                college = at(cCollege),
                note = at(cNote),
            )
        }
        return GradeSheet(info.term, info.college, info.profession, info.clazz, items)
    }

    private data class StudentInfo(
        val term: String,
        val college: String,
        val profession: String,
        val clazz: String,
    )

    private val termRe = Regex("""[0-9]{4}\s*-\s*[0-9]{4}\s*学年\s*第\s*[0-9]\s*学期""")

    private fun parseStudentInfo(pageText: String): StudentInfo {
        fun grab(key: String): String =
            Regex("""$key\s*[：:]\s*([^\n\r]+)""").find(pageText)?.groupValues?.get(1)
                ?.trim()?.replace(Regex("""\s+"""), " ").orEmpty()
        val term = termRe.find(pageText)?.value?.replace(Regex("""\s+"""), "") ?: ""
        return StudentInfo(
            term = term,
            college = grab("学院"),
            profession = grab("专业"),
            clazz = grab("行政班"),
        )
    }

    // ───────────────────────── 历年成绩 / 个人信息 / 课表附表（v6.8） ─────────────────────────

    /**
     * 历年成绩：成绩页 POST「学年=全部 / 学期=全部」的返回页。
     *
     * 表结构跟本学期一模一样（同一个 DataGrid1、同一套表头），所以复用 [parseGrades] 再按学期分组，
     * 不另写一份列定位 —— 两份正则早晚会走偏。
     */
    fun parseHistory(html: String): List<TermGrades> {
        if (html.isBlank()) return emptyList()
        val sheet = parseGrades(html, mutableListOf())
        return sheet.items
            .groupBy { it.year.trim() to it.term.trim() }
            .map { (key, list) -> TermGrades(key.first, key.second, list) }
            .sortedBy { it.year + it.term }
    }

    /**
     * 个人信息页（xsgrxx.aspx）：只取入学日期 / 宿舍号 / 学制。
     *
     * 这页是「学籍档案」级别的页面（手机号、家庭住址、父母单位都在上面），
     * 抓取字段必须白名单化：新增字段要单独想清楚要不要存，不能整页存下来。
     */
    fun parseProfile(html: String): StudentProfile {
        if (html.isBlank()) return StudentProfile()
        val text = HtmlLite.text(html)
        fun grab(key: String): String =
            Regex("""$key\s*[：:]\s*([^\r\n]+)""").find(text)?.groupValues?.get(1)
                ?.trim()?.replace(Regex("""\s+"""), " ").orEmpty()
        return StudentProfile(
            enterDate = grab("入学日期"),
            dorm = grab("宿舍号"),
            studyYears = grab("学制"),
            // 成绩页被评教拦住时，学院/专业/行政班就靠这三行兜底（页面里写的是「专业名称：」）
            college = grab("学院"),
            profession = grab("专业名称"),
            clazz = grab("行政班"),
        )
    }

    /** 个人课表页里附带的两个小表：未安排上课时间的课程、实习课信息 */
    data class ScheduleExtra(
        val unscheduled: List<PracticeCourse> = emptyList(),
        val intern: List<PracticeCourse> = emptyList(),
    )

    fun parseScheduleExtra(html: String): ScheduleExtra {
        if (html.isBlank()) return ScheduleExtra()
        return ScheduleExtra(
            unscheduled = parseNoTimeTable(html, "Datagrid2"),
            intern = parseNoTimeTable(html, "DBGridYxkc"),
        )
    }

    /**
     * 「没有固定节次的课」表，两个 id 结构近似但列名不同：
     * - Datagrid2（未安排上课时间的课程）：学年 | 学期 | 课程名称 | 教师姓名 | 学分
     * - DBGridYxkc（实习课信息）：学年 | 学期 | 课程名称 | 实习时间 | 模块代号 | 先修模块 | 实习编号
     *
     * 统一装进 [PracticeCourse]：学分/周次为空就是没有，界面上不显示空块。
     */
    private fun parseNoTimeTable(html: String, id: String): List<PracticeCourse> {
        val table = HtmlLite.findTableById(html, id) ?: return emptyList()
        val rows = HtmlLite.tableRows(table)
        if (rows.size < 2) return emptyList()
        val head = rows.first()
        fun col(vararg keys: String): Int = head.indexOfFirst { h -> keys.any { h.contains(it) } }
        val cYear = col("学年")
        val cTerm = col("学期")
        val cName = col("课程名称")
        val cTeacher = col("教师")
        val cCredit = col("学分")
        val cWeeks = col("实习时间", "起止周")
        if (cName < 0) return emptyList()
        return rows.drop(1).mapNotNull { cells ->
            fun at(i: Int): String = if (i >= 0 && i in cells.indices) cells[i].trim() else ""
            val name = at(cName)
            if (name.isBlank()) return@mapNotNull null
            val year = at(cYear)
            val term = at(cTerm)
            val termLabel = when {
                year.isBlank() && term.isBlank() -> ""
                term.isBlank() -> year + " 学年"
                else -> year + " 学年 第 " + term + " 学期"
            }
            PracticeCourse(
                name = name,
                teacher = at(cTeacher),
                credit = at(cCredit),
                weeks = at(cWeeks),
                time = termLabel,
                place = "",
            )
        }
    }

    // ───────────────────────── 班级课表：实践课 + 调课 ─────────────────────────

    data class ClassExtra(
        val practice: List<PracticeCourse>,
        val adjusts: List<AdjustRecord>,
    )

    fun parseClassExtra(html: String, warnings: MutableList<String>): ClassExtra {
        // 空串 = 这一页根本没抓到（被评教拦住 / 网络失败 / 会话过期），失败原因已经在
        // 同步结果页单独说过了。这里再报一句「页面结构变了」只会让人以为教务改版（v6.5 修）。
        if (html.isBlank()) return ClassExtra(emptyList(), emptyList())
        val practice = parsePractice(html)
        val adjusts = parseAdjusts(html)
        if (practice.isEmpty() && adjusts.isEmpty() && html.contains("实践课")) {
            // 页面在、但没有实践课/调课信息是正常情况（本账号很多学期都是空的）
        } else if (!html.contains("实践课") && !html.contains("调课")) {
            warnings += "班级课表页结构变了（没找到「实践课」或「调课」区块），本轮跳过"
        }
        return ClassExtra(practice, adjusts)
    }

    private fun parsePractice(html: String): List<PracticeCourse> {
        // 「实践课」表在外层 table#Table3 里，表头直接是「课程名称 | 教师 | 学分 | 起止周 | 上课时间 | 上课地点」
        val table = HtmlLite.findTableById(html, "Table3") ?: return emptyList()
        val rows = HtmlLite.tableRows(table)
        val headIdx = rows.indexOfFirst { cells ->
            cells.any { it.contains("课程名称") } && cells.any { it.contains("学分") }
        }
        if (headIdx < 0) return emptyList()
        val head = rows[headIdx]
        fun col(key: String): Int = head.indexOfFirst { it.contains(key) }
        val cName = col("课程名称")
        val cTeacher = col("教师")
        val cCredit = col("学分")
        val cWeeks = col("起止周")
        val cTime = col("上课时间")
        val cPlace = col("上课地点")

        return rows.drop(headIdx + 1).mapNotNull { cells ->
            fun at(i: Int): String = if (i >= 0 && i in cells.indices) cells[i] else ""
            val name = at(cName)
            if (name.isBlank() || name.contains("调") || name.contains("停") || name.contains("信息")) return@mapNotNull null
            PracticeCourse(
                name = name,
                teacher = at(cTeacher),
                credit = at(cCredit),
                weeks = at(cWeeks),
                time = at(cTime),
                place = at(cPlace),
            )
        }.distinctBy { it.name to it.weeks }
    }

    // ───────────────────────── 培养计划 ─────────────────────────

    /**
     * 培养计划（pyjh.aspx）：table#DBGrid，16 列
     * = 课程代码/课程名称/学分/周学时/考核方式/课程性质/课程类别/建议修读学期/课程信息/
     *   辅修标识/专业方向/组代码/模块代码/通过情况/起始结束周/是否短学期
     *
     * 这一页有两张「教学计划」表：第一张是本专业的（table#DBGrid），第二张是「第二专业教学计划」
     * （没有 DBGrid 这个 id）。只取第一张，避免把第二专业的课混进本专业的培养方案。
     */
    fun parsePlan(html: String, warnings: MutableList<String>): List<PlanCourse> {
        // 空串 = 这一页根本没抓到（被评教拦住 / 网络失败 / 会话过期），失败原因已经在
        // 同步结果页单独说过了。这里再报一句「页面结构变了」只会让人以为教务改版（v6.5 修）。
        if (html.isBlank()) return emptyList()
        val table = HtmlLite.findTableById(html, "DBGrid")
        if (table == null) {
            warnings += "培养计划页里没找到课程表（页面结构可能变了），本轮没有更新培养计划"
            return emptyList()
        }
        val rows = HtmlLite.tableRows(table)
        if (rows.size < 2) return emptyList()

        val head = rows.first()
        fun col(vararg keys: String): Int {
            for (k in keys) {
                val i = head.indexOfFirst { it.contains(k) }
                if (i >= 0) return i
            }
            return -1
        }
        val cCode = col("课程代码")
        val cName = col("课程名称")
        val cCredit = col("学分")
        val cHours = col("周学时")
        val cAssess = col("考核方式")
        val cNature = col("课程性质")
        val cCategory = col("课程类别")
        val cTerm = col("建议修读学期")
        val cWeeks = col("起始结束周", "起止周")
        if (cName < 0 || cTerm < 0) {
            warnings += "培养计划页结构变了（表头里没有「课程名称」或「建议修读学期」），本轮跳过培养计划"
            return emptyList()
        }

        return rows.drop(1).mapNotNull { cells ->
            fun at(i: Int): String = if (i >= 0 && i in cells.indices) cells[i] else ""
            val name = at(cName)
            // 表格底部的「合计/小计」行没有课程名，跳过
            if (name.isBlank() || name.contains("合计") || name.contains("小计")) return@mapNotNull null
            val creditText = at(cCredit)
            PlanCourse(
                code = at(cCode),
                name = name,
                credit = creditText.toDoubleOrNull() ?: 0.0,
                hours = at(cHours),
                assess = at(cAssess),
                nature = at(cNature),
                category = at(cCategory),
                term = Regex("""\d+""").find(at(cTerm))?.value?.toIntOrNull() ?: 0,
                weeks = at(cWeeks),
            )
        }.distinctBy { it.code to it.name }
    }

    private fun parseAdjusts(html: String): List<AdjustRecord> {
        val table = HtmlLite.findTableById(html, "DBGrid") ?: return emptyList()
        val rows = HtmlLite.tableRows(table)
        if (rows.size < 2) return emptyList()
        val head = rows.first()
        val cNo = head.indexOfFirst { it.contains("编号") }
        val cCourse = head.indexOfFirst { it.contains("课程名称") }
        val cOriginal = head.indexOfFirst { it.contains("原") }
        val cCurrent = head.indexOfFirst { it.contains("现") }
        val cApplied = head.indexOfFirst { it.contains("申请时间") }
        if (cCourse < 0) return emptyList()

        return rows.drop(1).mapNotNull { cells ->
            fun at(i: Int): String = if (i >= 0 && i in cells.indices) cells[i] else ""
            val course = at(cCourse)
            if (course.isBlank()) return@mapNotNull null
            AdjustRecord(
                no = at(cNo),
                course = course,
                original = at(cOriginal),
                current = at(cCurrent),
                appliedAt = at(cApplied),
            )
        }
    }
}

/** 极简 HTML 表格工具（够用即可，不引第三方解析库） */
internal object HtmlLite {

    private val rowRe = Regex("(?is)<tr[^>]*>(.*?)</tr>")
    private val cellRe = Regex("(?is)<t[dh][^>]*>(.*?)</t[dh]>")
    private val brRe = Regex("""(?is)<br\s*/?>""")
    // 表格里格与格之间只有 </td>，不补换行的话 parseStudentInfo 的「学院：」「专业：」正则会跨格吞掉后面所有字段
    private val blockEndRe = Regex("(?is)</(p|div|tr|td|th|li)>")
    private val tagRe = Regex("(?is)<[^>]+>")
    private val entityNumRe = Regex("""&#(\d+);""")

    /** 按 id 找表格（含 id 属性，属性顺序不限；找不到返回 null） */
    fun findTableById(html: String, id: String): String? {
        if (html.isBlank()) return null
        val re = Regex(
            """(?is)<table[^>]*\bid\s*=\s*["']?""" + Regex.escape(id) + """["']?[^>]*>(.*?)</table>""",
        )
        return re.find(html)?.groupValues?.get(1)
    }

    /** 表格 HTML → 行 × 单元格纯文本（保留空单元格，列号才对得上） */
    fun tableRows(tableHtml: String): List<List<String>> =
        rowRe.findAll(tableHtml).map { m ->
            cellRe.findAll(m.groupValues[1]).map { text(it.groupValues[1]) }.toList()
        }.filter { it.isNotEmpty() }.toList()

    /** HTML → 纯文本：<br>/</p> 变换行，去标签，解实体，逐行 trim */
    fun text(html: String): String {
        val withBreaks = blockEndRe.replace(brRe.replace(html, "\n"), "\n")
        var t = tagRe.replace(withBreaks, "")
        t = entityNumRe.replace(t) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code == null) m.value else String(Character.toChars(code))
        }
        return t
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace('\u00a0', ' ')
            .lines().joinToString("\n") { it.trim() }.trim()
    }
}
