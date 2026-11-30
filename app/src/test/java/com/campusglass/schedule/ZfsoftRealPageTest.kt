package com.campusglass.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

/**
 * 真实页面回归：2026-11-30 从金山学院正方（xskbcx.aspx?gnmkdm=N121602，2026-2027 学年第 1 学期）
 * 抓下来的「学生个人课表」原样存成 fixture（学号/姓名已脱敏）。
 *
 * 这条测试守的是什么：同学反馈过「课表抓取不完整」，逐格核对后确认解析器把页面上的
 * 41 个上课时段**全部**解析出来了（页面主网格共 40 个课程块，其中一格里有 5 门课、
 * 一格里有 3 门课，全部保留），不是解析丢课。以后再有人说「少课」，先跑这条测试：
 * 它绿就说明解析层没漏，问题在页面本身（实践课/军训这类没有周次节次的课不在这张网格里）
 * 或展示层。顺带锁住几个易碎点：花括号里的单双周、同一格多门课、教师长名单、
 * 「网络课程（在线教学）」这种地点、以及课表页附表（调停补课/实践课）不能被误当成课程。
 */
class ZfsoftRealPageTest {

    private val html: String by lazy {
        javaClass.getResourceAsStream("/zf-schedule-2026-11.html")!!.readBytes()
            .toString(Charset.forName("UTF-8"))
    }

    private val result by lazy { ZfsoftParser.parse(html) }

    @Test
    fun realPage_parsesEveryCourseBlock() {
        assertEquals("课时段总数应与页面一致（人工逐格核对过）", 41, result.courses.size)
        assertEquals("不同课程名数量", 8, result.courseNames)
        assertTrue("真实页面不该产生告警", result.warnings.isEmpty())
    }

    @Test
    fun realPage_keepsAllBlocksInsideOneCell() {
        // 周四 1-2 节这一格里塞了三个不同周次/地点的「人工智能通识基础」，一条都不能丢
        val thu = result.courses.filter { it.weekday == 4 && it.startPeriod == 1 && it.endPeriod == 2 }
        assertEquals(3, thu.size)
        assertEquals(setOf("3-4", "7-8", "11-13"), thu.map { ScheduleStore.compactWeeks(it.weeks) }.toSet())
        assertEquals(listOf("正心414", "正心416", "正心416"), thu.map { it.location }.sorted())
    }

    @Test
    fun realPage_readsMultiPeriodAndWideWeekRange() {
        // 周六 3,4,5 节连上三节；体育 3-19 周
        assertTrue(
            result.courses.any {
                it.name == "电子科学与技术专业导论" && it.weekday == 6 &&
                    it.startPeriod == 3 && it.endPeriod == 5 && it.weeks == setOf(7)
            },
        )
        assertTrue(
            result.courses.any { it.name == "体育1（羽毛球）" && it.weeks == (3..19).toSet() },
        )
    }

    @Test
    fun realPage_stripsOddEvenSuffix() {
        // 这张页面上所有带单双周标记的块都是单周（形如「{第15-15周|单周}」「{第7-7周单周}」），
        // 说明解析器要把「|单周」这段从花括号里切掉，否则周次会解析成空集合、整条课被丢掉。
        assertTrue(
            result.courses.any {
                it.name == "思想道德与法治" && it.weekday == 4 &&
                    it.startPeriod == 6 && it.endPeriod == 7 && it.weeks == setOf(15)
            },
        )
        assertTrue(
            result.courses.any { it.name == "形势与政策" && it.weekday == 7 && it.weeks == setOf(16) },
        )
    }

    @Test
    fun realPage_ignoresAppendixTables() {
        // 课表页下面还有「调停补课信息」DBGrid、「实践课」DataGrid1、「未安排课程」Datagrid2，
        // 里面的 「周6第6节连续3节{第3-3周}/厚德A101/吴金华」 不是每周都上的课，不能混进课表
        assertFalse(result.courses.any { it.name.startsWith("补") || it.name.startsWith("调") })
        assertFalse("实践课在这一页的附表里，不该被当成有周次节次的课", result.courses.any { it.name == "军事训练" })
        // 附表的行全都是「老师 + 时间」，解析出来会带空名字，早被 finish() 过滤
        assertTrue(result.courses.all { it.name.isNotBlank() && it.weeks.isNotEmpty() })
    }

    // ---------------- 2026-12 同学反馈「缺少体育课」回归 ----------------

    private val peHtml: String by lazy {
        javaClass.getResourceAsStream("/zf-schedule-classmate.html")!!.readBytes()
            .toString(Charset.forName("UTF-8"))
    }

    @Test
    fun classmatePage_keepsPeWithoutTimeLine() {
        // 体育这一格没有「周X第a,b节」上课时间行，只有「{第3-19周|2节/周}」，
        // 星期/节次只能从格子所在的列和 rowspan 推出来。旧版会静默丢掉。脱敏后的同学页面。
        val res = ZfsoftParser.parse(peHtml)
        assertEquals("同学页面解析出的课时段数（含体育，判定放宽后不能多出假课）", 42, res.courses.size)
        val pe = res.courses.filter { it.name.contains("体育") }
        assertEquals("体育课必须被解析出来", 1, pe.size)
        val c = pe.first()
        assertEquals("星期二", 2, c.weekday)
        assertEquals(6, c.startPeriod)
        assertEquals("rowspan=2 表示连上两节", 7, c.endPeriod)
        assertEquals("朱有源", c.teacher)
        assertEquals("砺志田径场", c.location)
        assertEquals((3..19).toSet(), c.weeks)
        assertTrue("不该有告警：${res.warnings}", res.warnings.isEmpty())
    }
}
