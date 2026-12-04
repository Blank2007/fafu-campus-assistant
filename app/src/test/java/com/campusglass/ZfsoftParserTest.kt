package com.campusglass

import com.campusglass.schedule.ZfsoftParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v5.7：正方教务课表 HTML 解析器的纯逻辑单测（无 Android 依赖，HTML 为手写样本） */
class ZfsoftParserTest {

    private val header = "<tr>" + "<td>节次</td><td>星期一</td><td>星期二</td><td>星期三</td><td>星期四</td><td>星期五</td><td>星期六</td><td>星期日</td>" + "</tr>"

    // ---------------- 旧版正方 xskbcx.aspx：4 行组 ----------------

    @Test
    fun parse_oldFormat_fourLineGroup() {
        val html = "<table id=\"Table1\">" + header +
            "<tr><td>第1,2节</td>" +
            "<td>高等数学<br>张三<br>1-16周<br>教1-101</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(1, res.courses.size)
        val c = res.courses.first()
        assertEquals("高等数学", c.name)
        assertEquals("张三", c.teacher)
        assertEquals("教1-101", c.location)
        assertEquals(1, c.weekday)
        assertEquals(1, c.startPeriod)
        assertEquals(2, c.endPeriod)
        assertEquals((1..16).toSet(), c.weeks)
        assertEquals(1, res.courseNames)
        assertTrue(res.warnings.isEmpty())
    }

    @Test
    fun parse_oldFormat_threeLineGroup() {
        val html = "<table>" + header +
            "<tr><td>第3,4节</td>" +
            "<td>大学英语<br>2-15周<br>外语楼201</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(1, res.courses.size)
        val c = res.courses.first()
        assertEquals("大学英语", c.name)
        assertEquals("外语楼201", c.location)
        assertEquals(1, c.weekday)
        assertEquals(3, c.startPeriod)
        assertEquals(4, c.endPeriod)
        assertEquals((2..15).toSet(), c.weeks)
    }

    // ---------------- 新版正方 /jwglxt：花括号格式 ----------------

    @Test
    fun parse_newFormat_braceAndExplicitPeriods() {
        val html = "<table>" + header +
            "<tr><td>第3,4节</td>" +
            "<td>大学物理<br>李四<br>{1-16周|周一第3-4节|教2-201}</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(1, res.courses.size)
        val c = res.courses.first()
        assertEquals("大学物理", c.name)
        assertEquals("李四", c.teacher)
        assertEquals("教2-201", c.location)
        assertEquals(1, c.weekday)
        assertEquals(3, c.startPeriod)
        assertEquals(4, c.endPeriod)
        assertEquals((1..16).toSet(), c.weeks)
    }

    @Test
    fun parse_newFormat_multipleCoursesInOneCell() {
        val html = "<table>" + header +
            "<tr><td>第1,2节</td>" +
            "<td>课程A<br>王五<br>{1-8周|周一第1-2节|A101}<br>课程B<br>赵六<br>{9-16周|周一第1-2节|B202}</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(2, res.courses.size)
        assertEquals(2, res.courseNames)
        assertEquals(setOf("课程A", "课程B"), res.courses.map { it.name }.toSet())
    }

    // ---------------- 异常输入 ----------------

    @Test
    fun parse_blankHtml_returnsWarning() {
        val res = ZfsoftParser.parse("   ")
        assertTrue(res.courses.isEmpty())
        assertTrue(res.warnings.isNotEmpty())
    }

    @Test
    fun parse_noTable_returnsWarning() {
        val res = ZfsoftParser.parse("<html><body>欢迎使用正方教务管理系统</body></html>")
        assertTrue(res.courses.isEmpty())
        assertTrue(res.warnings.first().contains("没有找到课表表格"))
    }

    @Test
    fun parse_headerWithoutWeekday_returnsWarning() {
        val res = ZfsoftParser.parse("<table><tr><td>a</td><td>b</td></tr></table>")
        assertTrue(res.courses.isEmpty())
        assertTrue(res.warnings.isNotEmpty())
    }

    @Test
    fun parse_emptyTimetable_reportsNoCourses() {
        val html = "<table>" + header +
            "<tr><td>第1,2节</td><td></td><td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertTrue(res.courses.isEmpty())
        assertTrue(res.warnings.isNotEmpty())
    }

    // ---------------- 周次解析 ----------------

    @Test
    fun parseWeeks_range() {
        assertEquals((1..16).toSet(), ZfsoftParser.parseWeeks("1-16周"))
    }

    @Test
    fun parseWeeks_oddOnly() {
        assertEquals((1..16).filter { it % 2 == 1 }.toSet(), ZfsoftParser.parseWeeks("1-16周(单)"))
    }

    @Test
    fun parseWeeks_evenOnly() {
        assertEquals((2..16).filter { it % 2 == 0 }.toSet(), ZfsoftParser.parseWeeks("2-16周(双)"))
    }

    @Test
    fun parseWeeks_list() {
        assertEquals(setOf(3, 5, 7), ZfsoftParser.parseWeeks("3,5,7周"))
    }

    @Test
    fun parseWeeks_blank() {
        assertTrue(ZfsoftParser.parseWeeks("").isEmpty())
    }

    @Test
    fun parseWeeks_capsAtMaxWeek() {
        assertTrue(ZfsoftParser.parseWeeks("1-9999周").max() <= 60)
    }

    // ---------------- 教务自己的错误页（v6.3） ----------------

    /**
     * 2026-11-30 真机抓到的那一页（补考查询页 302 过来的），只保留模板特征。
     * 注意正文里没有 aspxerrorpath 字样，这正是当初误判成「页面结构变了」的原因。
     */
    @Test
    fun isErrorPage_detectsZfsoftBusyPage() {
        val html = "<HTML><HEAD><title>ERROR - 系统繁忙</title></HEAD>" +
            "<body><div id=\"main\"><div id=\"content_no\"><font color=\"red\">" +
            "<p class=t14>错误原因：系统繁忙！</p></div></div></body></HTML>"
        assertTrue(ZfsoftParser.isErrorPage(html))
    }

    @Test
    fun isErrorPage_falseForNormalPages() {
        assertTrue(!ZfsoftParser.isErrorPage(header))
        assertTrue(!ZfsoftParser.isErrorPage(""))
    }

    // ---------------- v6.4：同学反馈「课表抓取不完整」核对出来的去重键问题 ----------------

    @Test
    fun parse_keepsSameSlotCoursesWithDifferentLocation() {
        // 同一门课、同一星期同一节次同一周次，但教室不同（教务里同一门课分教学班排在同一时间格）。
        // 旧去重键不含教师/地点 → 会被合并成一条，等于少抓一门。
        val html = "<table>" + header +
            "<tr><td>第1,2节</td>" +
            "<td>大学英语<br>周一第1,2节{第1-16周}<br>王五<br>教1-101</td>" +
            "<td>大学英语<br>周一第1,2节{第1-16周}<br>赵六<br>教1-102</td>" +
            "<td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(2, res.courses.size)
        assertEquals(setOf("教1-101", "教1-102"), res.courses.map { it.location }.toSet())
        assertEquals(1, res.courseNames)
    }

    @Test
    fun parse_doesNotTruncateLongCourseName() {
        // 新版选课系统里的课名可能超过 30 个字（带方向、带模块说明），旧代码 take(30) 会截断。
        val longName = "面向对象程序设计（人工智能实验班方向）课程设计与综合实践模块实验课"
        assertTrue("样本本身要超过 30 字才能测出截断", longName.length > 30)
        val html = "<table>" + header +
            "<tr><td>第1,2节</td>" +
            "<td>" + longName + "<br>周一第1,2节{第1-16周}<br>刘七<br>信工楼301</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(longName, res.courses.first().name)
    }

    // ---------------- v6.4：课程判定不能写太死 ----------------

    @Test
    fun parse_mixedCellKeepsCourseWithoutTimeLine() {
        // 同一格里既有带时间行的课，也有只写周次的课：两门都要出来（旧版整格有时间行就跳过，会丢一门）
        val html = "<table id=\"Table1\">" + header +
            "<tr><td>第1节</td>" +
            "<td>高等数学<br>周一第1节{第1-16周}<br>张三<br>教1-101<br><br>体育2<br>{第17-17周}<br>李四<br>操场</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(res.courses.joinToString(), 2, res.courses.size)
        val math = res.courses.first { it.name == "高等数学" }
        assertEquals("张三", math.teacher)
        assertEquals((1..16).toSet(), math.weeks)
        val pe = res.courses.first { it.name == "体育2" }
        assertEquals("李四", pe.teacher)
        assertEquals("操场", pe.location)
        assertEquals(1, pe.weekday)
        assertEquals(setOf(17), pe.weeks)
    }

    @Test
    fun parse_courseNameNeedNotBeFirstLine() {
        // 格子第一行是调课编号之类的残留，课名在它后面
        val html = "<table id=\"Table1\">" + header +
            "<tr><td>第1节</td>" +
            "<td>（调0190）<br>体育1<br>{第3-19周}<br>朱有源<br>砺志田径场</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(1, res.courses.size)
        val c = res.courses.first()
        assertEquals("体育1", c.name)
        assertEquals("朱有源", c.teacher)
        assertEquals("砺志田径场", c.location)
        assertEquals((3..19).toSet(), c.weeks)
    }

    @Test
    fun parse_weekLineWithoutZhouChar() {
        // 有的导出连「周」字都省了，只写「第3-19」
        val html = "<table id=\"Table1\">" + header +
            "<tr><td>第1节</td>" +
            "<td>体育1<br>第3-19<br>朱有源<br>砺志田径场</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(1, res.courses.size)
        assertEquals((3..19).toSet(), res.courses.first().weeks)
    }

    @Test
    fun parse_periodsFromRowIndexWhenTableHasNoPeriodText() {
        // 表格里完全没有「第N节」文字时，按「表头后第 n 行 = 第 n 节」推（宁可推出来也别整页丢掉）
        val html = "<table id=\"Table1\">" + header +
            "<tr><td></td><td>微观经济学<br>{第1-16周}<br>王五<br>教2-201</td>" +
            "<td></td><td></td><td></td><td></td><td></td><td></td></tr>" +
            "<tr><td></td><td></td><td>概率论<br>{第2-8周}<br>赵六<br>教2-202</td>" +
            "<td></td><td></td><td></td><td></td><td></td></tr>" +
            "</table>"
        val res = ZfsoftParser.parse(html)
        assertEquals(2, res.courses.size)
        val econ = res.courses.first { it.name == "微观经济学" }
        assertEquals(1, econ.weekday)
        assertEquals(1, econ.startPeriod)
        val prob = res.courses.first { it.name == "概率论" }
        assertEquals(2, prob.weekday)
        assertEquals(2, prob.startPeriod)
    }

    @Test
    fun isEvaluationPage_detectsZfsoftReviewPage() {
        // 教务给未评教账号的拦截页（2026-12-05 实测，214 字节）
        val html = "<script language='javascript'>" +
            "alert('请先在“信息查询”/“学生教学评价”栏中完成评价工作后，才能进入系统。');" +
            "window.opener=null;history.go(-1);</script>"
        assertTrue(ZfsoftParser.isEvaluationPage(html))
    }

    @Test
    fun isEvaluationPage_falseForRealPages() {
        // 真正的成绩页里也可能出现「学生教学评价」四个字（左菜单里有这个入口），
        // 所以判据必须带长度上限，否则正常的课表页会被误判成评教拦截。
        val normal = "<html><body>学生教学评价" + "x".repeat(5000) + "</body></html>"
        assertFalse(ZfsoftParser.isEvaluationPage(normal))
        assertFalse(ZfsoftParser.isEvaluationPage(""))
    }
}
