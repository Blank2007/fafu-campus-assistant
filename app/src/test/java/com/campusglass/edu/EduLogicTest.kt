package com.campusglass.edu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 教务解析 + 格式化单测（v5.7）。
 *
 * fixture 全部脱敏：学号 20260001、姓名张三、成绩虚构，结构照着正方教务 5.x 的真实表格抄，
 * 只保留解析器依赖的那几个 id / 表头文案（DataGrid1 / tbXsxx / Table3 / DBGrid）。
 */
class EduLogicTest {

    // ───────────────────── 考试页 (xskscx.aspx) ─────────────────────

    private val examPage = """
        <html><body>
        <table class="datelist" id="DataGrid1" width="100%" cellspacing="0">
        <tr class="datelisthead"><td>选课课号</td><td>课程名称</td><td>姓名</td><td>考试时间</td><td>考试地点</td><td>考试形式</td><td>座位号</td><td>校区</td></tr>
        <tr><td>2026-2027-1-001</td><td>高等数学A</td><td>张三</td><td>2026年12月13日(08:00-09:30)</td><td>正心207</td><td>闭卷</td><td>12</td><td>南平</td></tr>
        <tr><td>2026-2027-1-002</td><td>大学物理</td><td>张三</td><td>2026年11月20日(14:00-16:00)</td><td>厚德A101</td><td>开卷</td><td>5</td><td>南平</td></tr>
        <tr><td>2026-2027-1-001</td><td>高等数学A</td><td>张三</td><td>2026年12月13日(08:00-09:30)</td><td>正心207</td><td>闭卷</td><td>12</td><td>南平</td></tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun parseExams_reads_every_column_and_dedupes() {
        val warnings = mutableListOf<String>()
        val exams = EduParser.parseExams(examPage, warnings)
        assertTrue(warnings.isEmpty())
        // 第三行与第一行重复，应被 distinctBy 去掉
        assertEquals(2, exams.size)

        val m = exams.first()
        assertEquals("高等数学A", m.course)
        assertEquals("2026年12月13日(08:00-09:30)", m.timeText)
        assertEquals("2026-12-13", m.date)
        assertEquals("08:00", m.startTime)
        assertEquals("09:30", m.endTime)
        assertEquals("正心207", m.place)
        assertEquals("闭卷", m.form)
        assertEquals("12", m.seat)
        assertEquals("南平", m.campus)
        assertEquals("2026-2027-1-001", m.courseNo)
    }

    @Test
    fun parseExams_sorts_upcoming_before_past() {
        val exams = EduParser.parseExams(examPage, mutableListOf())
        val now = System.currentTimeMillis()
        val snap = EduSnapshot(exams = exams)
        val upcoming = snap.upcomingExams(now)
        val past = snap.pastExams(now)
        // 两场都是 2026 年 12 月/11 月，相对"现在"要么都在过去要么都在未来，合计必须等于总数
        assertEquals(exams.size, upcoming.size + past.size)
        // 排序键单调
        upcoming.zipWithNext().forEach { (a, b) -> assertTrue(a.sortKey <= b.sortKey) }
        past.zipWithNext().forEach { (a, b) -> assertTrue(a.sortKey >= b.sortKey) }
    }

    @Test
    fun parseExams_on_grade_table_warns_and_returns_empty() {
        // 成绩页也是 id=DataGrid1，但表头没有「考试时间」——不能当考试数据用
        val warnings = mutableListOf<String>()
        val exams = EduParser.parseExams(gradePage, warnings)
        assertTrue(exams.isEmpty())
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("考试时间"))
    }

    // ───────────────────── 成绩页 (xscjcx_dq.aspx) ─────────────────────

    private val gradePage = """
        <html><body>
        <table id="tbXsxx" class="formlist">
        <tr><td>2026-2027学年第1学期学习成绩</td></tr>
        <tr><td>学号：20260001</td><td>姓名：张三</td><td>学院：人工智能与自动化学院</td></tr>
        <tr><td>专业：电子科学与技术</td><td>行政班：26级电子科学与技术3班</td></tr>
        </table>
        <table id="DataGrid1" class="datelist">
        <tr><td>学年</td><td>学期</td><td>课程代码</td><td>课程名称</td><td>课程性质</td><td>课程归属</td><td>学分</td><td>成绩</td><td>补考成绩</td><td>是否重修</td><td>开课学院</td><td>绩点</td><td>备注</td><td>补考备注</td></tr>
        <tr><td>2026-2027</td><td>1</td><td>A1001</td><td>高等数学A</td><td>必修</td><td>学科基础</td><td>4</td><td>88</td><td></td><td>否</td><td>理学院</td><td>3.5</td><td></td><td></td></tr>
        <tr><td>2026-2027</td><td>1</td><td>A1002</td><td>大学物理</td><td>必修</td><td>学科基础</td><td>3</td><td>75</td><td></td><td>否</td><td>理学院</td><td>2.5</td><td></td><td></td></tr>
        <tr><td>2026-2027</td><td>1</td><td>A1003</td><td>体育</td><td>必修</td><td>通识</td><td>1</td><td>优秀</td><td></td><td>否</td><td>体育部</td><td></td><td></td><td></td></tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun parseGrades_reads_student_info_and_rows() {
        val warnings = mutableListOf<String>()
        val sheet = EduParser.parseGrades(gradePage, warnings)
        assertTrue(warnings.isEmpty())

        assertEquals("2026-2027学年第1学期", sheet.termLabel)
        // 这三条靠 </td> 换行才能各就各位，是 HtmlLite.text 的回归点
        assertEquals("人工智能与自动化学院", sheet.college)
        assertEquals("电子科学与技术", sheet.profession)
        assertEquals("26级电子科学与技术3班", sheet.clazz)

        assertEquals(3, sheet.items.size)
        val g = sheet.items.first()
        assertEquals("2026-2027", g.year)
        assertEquals("1", g.term)
        assertEquals("A1001", g.code)
        assertEquals("高等数学A", g.name)
        assertEquals("必修", g.nature)
        assertEquals(4.0, g.credit, 1e-9)
        assertEquals("88", g.score)
        assertEquals(3.5, g.gpa!!, 1e-9)
        assertEquals("理学院", g.college)
        assertTrue(g.counted)
    }

    @Test
    fun snapshot_weighted_gpa_skips_courses_without_gpa() {
        val sheet = EduParser.parseGrades(gradePage, mutableListOf())
        val snap = EduSnapshot(grades = sheet.items)
        // (3.5*4 + 2.5*3) / (4+3)，「优秀」那条没有绩点，不计入
        assertEquals((3.5 * 4 + 2.5 * 3) / 7.0, snap.weightedGpa!!, 1e-9)
        assertEquals(8.0, snap.totalCredits, 1e-9)

        assertNull(EduSnapshot().weightedGpa)
        assertTrue(EduSnapshot().isEmpty)
        assertTrue(EduSnapshot(grades = sheet.items).isEmpty.not())
    }

    @Test
    fun parseGrades_warns_when_table_head_unrecognised() {
        val html = """
            <html><body><table id="DataGrid1"><tr><td>随便</td><td>两列</td></tr>
            <tr><td>a</td><td>b</td></tr></table></body></html>
        """.trimIndent()
        val warnings = mutableListOf<String>()
        val sheet = EduParser.parseGrades(html, warnings)
        assertTrue(sheet.items.isEmpty())
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("表头"))
    }

    // ───────────────────── 班级课表 (tjkbcx.aspx) ─────────────────────

    private val classPage = """
        <html><body>
        <table id="Table3" class="datelist" border="0" cellspacing="0" cellpadding="2">
        <tr><td colspan="6">实践课(或无上课时间)信息：</td></tr>
        <tr class="datelisthead"><td>课程名称</td><td>教师</td><td>学分</td><td>起止周</td><td>上课时间</td><td>上课地点</td></tr>
        <tr><td>心理健康素质拓展</td><td>潘艺萍</td><td>1.0</td><td>17-17</td><td></td><td></td></tr>
        <tr><td>军事训练</td><td>吴婧妍</td><td>1.0</td><td>09-10</td><td></td><td></td></tr>
        </table>
        <table id="DBGrid" class="datelist">
        <tr class="datelisthead"><td>编号</td><td>课程名称</td><td>原上课时间地点</td><td>现上课时间地点</td><td>申请时间</td></tr>
        <tr><td>补0106</td><td>电子科学与技术专业导论</td><td>王五 周6第6节/厚德A101</td><td>王五 周6第7节/厚德A102</td><td>2026-09-16-16-53</td></tr>
        <tr><td>补0148</td><td>大学英语1</td><td>李四 周3第3节/明德B201</td><td>李四 周3第4节/明德B203</td><td>2026-09-20-10-08</td></tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun parseClassExtra_reads_practice_and_adjust() {
        val warnings = mutableListOf<String>()
        val extra = EduParser.parseClassExtra(classPage, warnings)
        assertTrue(warnings.isEmpty())

        assertEquals(2, extra.practice.size)
        val p = extra.practice.first()
        assertEquals("心理健康素质拓展", p.name)
        assertEquals("潘艺萍", p.teacher)
        assertEquals("1.0", p.credit)
        assertEquals("17-17", p.weeks)

        assertEquals(2, extra.adjusts.size)
        val a = extra.adjusts.first()
        assertEquals("补0106", a.no)
        assertEquals("电子科学与技术专业导论", a.course)
        assertEquals("王五 周6第6节/厚德A101", a.original)
        assertEquals("王五 周6第7节/厚德A102", a.current)
        assertEquals("2026-09-16-16-53", a.appliedAt)
    }

    @Test
    fun parseClassExtra_empty_blocks_are_normal() {
        // 表在、但没有任何实践课/调课行，是很多学期的常态，不该报 warning
        val html = """<html><body><table id="Table3"><tr><td>实践课(或无上课时间)信息：</td></tr></table></body></html>"""
        val warnings = mutableListOf<String>()
        val extra = EduParser.parseClassExtra(html, warnings)
        assertTrue(extra.practice.isEmpty())
        assertTrue(extra.adjusts.isEmpty())
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun parseClassExtra_warns_when_page_structure_changed() {
        val warnings = mutableListOf<String>()
        val extra = EduParser.parseClassExtra("<html><body>登录已失效</body></html>", warnings)
        assertTrue(extra.practice.isEmpty())
        assertEquals(1, warnings.size)
    }

    // ───────────────────── 培养计划 (pyjh.aspx) ─────────────────────

    private val planPage = """
        <html><body>
        <table id="DBGrid" class="datelist" border="0" cellspacing="0" cellpadding="2">
        <tr class="datelisthead">
            <td>课程代码</td><td>课程名称</td><td>学分</td><td>周学时</td><td>考核方式</td>
            <td>课程性质</td><td>课程类别</td><td>建议修读学期</td><td>课程信息</td><td>辅修标识</td>
            <td>专业方向</td><td>组代码</td><td>模块代码</td><td>通过情况</td><td>起始结束周</td><td>是否短学期</td>
        </tr>
        <tr>
            <td>0203110</td><td>电子科学与技术专业导论</td><td>0.5</td><td>2.0-0.0</td><td></td>
            <td>专业基础课</td><td></td><td>1</td><td>查看介绍</td><td></td>
            <td>无方向</td><td></td><td></td><td></td><td>01-20</td><td></td>
        </tr>
        <tr>
            <td>0203120</td><td>高等数学A1</td><td>5.0</td><td>4.0-2.0</td><td>考试</td>
            <td>学科基础课</td><td></td><td>2</td><td>查看介绍</td><td></td>
            <td>无方向</td><td></td><td></td><td></td><td>01-16</td><td></td>
        </tr>
        <tr>
            <td></td><td>合计</td><td>5.5</td><td></td><td></td><td></td><td></td><td></td><td></td>
            <td></td><td></td><td></td><td></td><td></td><td></td><td></td>
        </tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun parsePlan_reads_courses_by_header_and_skips_total_row() {
        val warnings = mutableListOf<String>()
        val plan = EduParser.parsePlan(planPage, warnings)
        assertTrue(warnings.isEmpty())
        assertEquals(2, plan.size)          // 「合计」行没有课程名，必须被跳过

        val p = plan.first()
        assertEquals("0203110", p.code)
        assertEquals("电子科学与技术专业导论", p.name)
        assertEquals(0.5, p.credit, 1e-9)
        assertEquals("2.0-0.0", p.hours)
        assertEquals("专业基础课", p.nature)
        assertEquals("", p.category)
        assertEquals(1, p.term)
        assertEquals("01-20", p.weeks)

        val q = plan[1]
        assertEquals("考试", q.assess)
        assertEquals(2, q.term)
    }

    @Test
    fun parsePlan_groups_by_term_and_sums_credits() {
        val plan = EduParser.parsePlan(planPage, mutableListOf())
        val snap = EduSnapshot(syncedAt = 0L, plan = plan)
        val groups = snap.planByTerm()
        assertEquals(2, groups.size)
        assertEquals(1, groups[0].first)
        assertEquals(2, groups[1].first)
        assertEquals(5.5, snap.planCredits, 1e-9)
    }

    @Test
    fun parsePlan_warns_when_table_missing() {
        val warnings = mutableListOf<String>()
        val plan = EduParser.parsePlan("<html><body>登录已失效</body></html>", warnings)
        assertTrue(plan.isEmpty())
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("培养计划"))
    }

    @Test
    fun parseAll_without_plan_html_keeps_other_sections() {
        // 老版本教务没有培养计划页时，同步不该整轮失败：只少一段
        val r = EduParser.parseAll(examPage, gradePage, classPage, "")
        assertTrue(r.snapshot.plan.isEmpty())
        assertTrue(r.snapshot.exams.isNotEmpty())
    }

    // ───────────────────── 展示格式化 ─────────────────────

    @Test
    fun htmlText_breaks_on_table_cells() {
        // 回归：只把 <br>/</p> 当换行时，「学院：」「专业：」会跨格吞掉后面所有字段
        val t = HtmlLite.text("<td>学院：人工智能与自动化学院</td><td>专业：电子科学与技术</td>")
        assertEquals("学院：人工智能与自动化学院\n专业：电子科学与技术", t)
    }

    @Test
    fun findTableById_is_attribute_order_and_quote_agnostic() {
        assertEquals("A", HtmlLite.findTableById("""<table cellpadding="3" class='x' ID="DataGrid1">A</table>""", "DataGrid1"))
        assertNull(HtmlLite.findTableById("""<table id="Other">A</table>""", "DataGrid1"))
        assertNull(HtmlLite.findTableById("", "DataGrid1"))
    }

    @Test
    fun examWhen_uses_parsed_date_and_clock() {
        val e = Exam(
            course = "高等数学A", timeText = "2026年12月13日(08:00-09:30)",
            date = "2026-12-13", startTime = "08:00", endTime = "09:30",
            place = "正心207", form = "闭卷", seat = "12", campus = "南平", courseNo = "X",
        )
        val d = LocalDate.parse("2026-12-13")
        val week = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[d.dayOfWeek.value - 1]
        assertEquals("12月13日 $week 08:00-09:30", EduFormat.examWhen(e))
    }

    @Test
    fun daysLeft_buckets() {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        fun keyIn(days: Long): Long = Instant.now().atZone(zone).toLocalDate().plusDays(days)
            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals("今天", EduFormat.daysLeft(keyIn(0), now))
        assertEquals("明天", EduFormat.daysLeft(keyIn(1), now))
        assertEquals("后天", EduFormat.daysLeft(keyIn(2), now))
        assertEquals("5 天后", EduFormat.daysLeft(keyIn(5), now))
        assertEquals("", EduFormat.daysLeft(keyIn(-3), now))
        assertEquals("", EduFormat.daysLeft(Long.MAX_VALUE, now))
    }

    @Test
    fun ago_buckets() {
        val now = 1_700_000_000_000L
        assertEquals("还没同步过", EduFormat.ago(0L, now))
        assertEquals("刚刚同步", EduFormat.ago(now - 5_000, now))
        assertEquals("3 分钟前同步", EduFormat.ago(now - 3 * 60_000, now))
        assertEquals("2 小时前同步", EduFormat.ago(now - 2 * 3_600_000, now))
        assertEquals("5 天前同步", EduFormat.ago(now - 5 * 86_400_000L, now))
    }

    @Test
    fun weeks_merges_single_week_and_strips_leading_zero() {
        // 教务原文是「起止周」，单周也写成 17-17，且带前导零（09-10）
        assertEquals("17", EduFormat.weeks("17-17"))
        assertEquals("9-10", EduFormat.weeks("09-10"))
        assertEquals("1-16", EduFormat.weeks("1-16"))
        assertEquals("3", EduFormat.weeks("3"))
        assertEquals("3", EduFormat.weeks("03"))
        assertEquals("", EduFormat.weeks("   "))
        // 不是纯数字区间的原文原样返回，不要瞎猜
        assertEquals("第1-16周(单)", EduFormat.weeks("第1-16周(单)"))
    }

    @Test
    fun format_helpers() {
        assertEquals("3.5", EduFormat.credit(3.5))
        assertEquals("", EduFormat.credit(0.0))
        assertEquals("3.07", EduFormat.gpa(3.0714))
        assertEquals("", EduFormat.gpa(null))
        assertNotNull(EduFormat.syncTime(1_700_000_000_000L))
    }

    // ─────────────────── 等级考试 / 补考 (v6.3) ───────────────────

    private val levelPage = """
        <html><body>
        <table class="datelist" id="DataGrid1" width="100%">
        <tr class="datelisthead"><td>学年</td><td>学期</td><td>等级考试名称</td><td>准考证号</td><td>考试日期</td><td>成绩</td><td>听力成绩</td><td>阅读成绩</td><td>写作成绩</td><td>综合成绩</td></tr>
        <tr><td>2026-2027</td><td>1</td><td>全国大学英语四级考试</td><td>350101261100101</td><td>2026年12月12日</td><td>512</td><td>150</td><td>180</td><td>82</td><td>100</td></tr>
        <tr><td>2026-2027</td><td>1</td><td>全国计算机等级考试二级</td><td>350101261100102</td><td>2026年9月26日</td><td>合格</td><td></td><td></td><td></td><td></td></tr>
        </table>
        </body></html>
    """.trimIndent()

    /** 本账号实测就是「只有表头、没有数据行」，这种不能报警告 */
    private val levelEmptyPage = """
        <html><body>
        <table class="datelist" id="DataGrid1" width="100%">
        <tr class="datelisthead"><td>学年</td><td>学期</td><td>等级考试名称</td><td>准考证号</td><td>考试日期</td><td>成绩</td><td>听力成绩</td><td>阅读成绩</td><td>写作成绩</td><td>综合成绩</td></tr>
        </table>
        </body></html>
    """.trimIndent()

    /** 补考表只有 7 列（没有「校区」），其余列名与考试表一致 */
    private val retakePage = """
        <html><body>
        <table class="datelist" id="DataGrid1" width="100%">
        <tr class="datelisthead"><td height="26">选课课号</td><td>课程名称</td><td>姓名</td><td>考试时间</td><td>考试地点</td><td>座位号</td><td>考试形式</td></tr>
        <tr><td>2026-2027-1-001</td><td>高等数学A1</td><td>张三</td><td>2026年12月20日(14:00-16:00)</td><td>厚德B106</td><td>31</td><td>闭卷</td></tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun parseLevels_reads_all_columns() {
        val warnings = mutableListOf<String>()
        val levels = EduParser.parseLevels(levelPage, warnings)
        assertEquals(0, warnings.size)
        assertEquals(2, levels.size)

        val cet4 = levels[0]
        assertEquals("2026-2027", cet4.year)
        assertEquals("1", cet4.term)
        assertEquals("全国大学英语四级考试", cet4.name)
        assertEquals("350101261100101", cet4.ticket)
        assertEquals("2026年12月12日", cet4.dateText)
        assertEquals("512", cet4.score)
        // 「成绩」和「综合成绩」是两列，不能混
        assertEquals("150", cet4.listen)
        assertEquals("180", cet4.read)
        assertEquals("82", cet4.write)
        assertEquals("100", cet4.total)
        // 证书类考试没有分项，字段要留空而不是粘到前一列
        assertEquals("合格", levels[1].score)
        assertEquals("", levels[1].listen)
        assertEquals("", levels[1].total)
    }

    @Test
    fun parseLevels_empty_table_is_not_a_warning() {
        val warnings = mutableListOf<String>()
        assertTrue(EduParser.parseLevels(levelEmptyPage, warnings).isEmpty())
        assertEquals(0, warnings.size)
    }

    @Test
    fun parseLevels_warns_when_header_unrecognized() {
        val warnings = mutableListOf<String>()
        val levels = EduParser.parseLevels(gradePage, warnings)
        assertTrue(levels.isEmpty())
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("等级考试"))
    }

    @Test
    fun parseRetakes_reads_rows_without_campus_column() {
        val warnings = mutableListOf<String>()
        val retakes = EduParser.parseRetakes(retakePage, warnings)
        assertEquals(0, warnings.size)
        assertEquals(1, retakes.size)
        val r = retakes.first()
        assertEquals("高等数学A1", r.course)
        assertEquals("2026-12-20", r.date)
        assertEquals("14:00", r.startTime)
        assertEquals("16:00", r.endTime)
        assertEquals("厚德B106", r.place)
        assertEquals("31", r.seat)
        assertEquals("闭卷", r.form)
        // 补考表没有校区列，取不到就是空串
        assertEquals("", r.campus)
    }

    @Test
    fun parseAll_wires_levels_and_retakes() {
        val result = EduParser.parseAll(
            examPage, gradePage, classPage, "", levelPage, retakePage,
        )
        assertEquals(2, result.snapshot.levels.size)
        assertEquals(1, result.snapshot.retakes.size)
        // 等级考试 + 补考不影响原有的考试/成绩解析
        assertEquals(2, EduParser.parseExams(examPage, mutableListOf()).size)
        assertFalse(result.snapshot.isEmpty)
    }

    @Test
    fun snapshot_with_only_levels_is_not_empty() {
        // 只有等级考试成绩也算有数据：首页/学业页不该提示「还没同步」
        val snap = EduSnapshot(levels = listOf(LevelExam("2026-2027", "1", "四级", "1", "", "512", "", "", "", "")))
        assertFalse(snap.isEmpty)
        assertEquals("2026-2027 1 · 准考证 1", snap.levels.first().sub)
    }
}
