package com.campusglass.edu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自建考试（v6.6.1）：只测不依赖 Context 的部分。
 *
 * 合并去重逻辑在 [ExamFeed] 里要读 SharedPreferences，属于 Instrumented 范畴，
 * 这里只保证「自建考试转成 [Exam] 后，日期时间能被现有排序/倒计时正确识别」。
 */
class CustomExamTest {

    private fun exam(date: String, start: String, end: String) = CustomExam(
        id = 7L,
        course = "大学英语四级",
        date = date,
        start = start,
        end = end,
        place = "正心 201",
        note = "带准考证",
    )

    @Test
    fun toExam_keepsDateTimeAndMarksCustom() {
        val e = exam("2026-12-19", "09:00", "11:20").toExam()
        assertEquals("大学英语四级", e.course)
        assertEquals("2026-12-19", e.date)
        assertEquals("09:00", e.startTime)
        assertEquals("11:20", e.endTime)
        assertEquals("2026-12-19 09:00-11:20", e.timeText)
        assertEquals("正心 201", e.place)
        assertTrue(e.isCustom)
        assertTrue(e.sortKey != Long.MAX_VALUE)
    }

    @Test
    fun toExam_withoutTime_keepsDateOnly() {
        val e = exam("2026-12-19", "", "").toExam()
        assertEquals("2026-12-19", e.timeText)
        assertEquals("", e.startTime)
    }

    @Test
    fun syncedExam_isNotCustom() {
        val e = Exam(
            course = "高等数学A1",
            timeText = "2027年1月7日(10:15-12:15)",
            date = "2027-01-07",
            startTime = "10:15",
            endTime = "12:15",
            place = "厚德B106",
            form = "闭卷",
            seat = "29",
            campus = "南平",
            courseNo = "ADMIN-1",
        )
        assertFalse(e.isCustom)
    }

    @Test
    fun toExam_keepsNote() {
        // 备注要显示到考试卡片上；toExam 漏掉它的话，自建考试的备注在列表里会凭空消失
        assertEquals("带准考证", exam("2026-12-19", "09:00", "11:20").toExam().note)
    }

    @Test
    fun customExam_courseNoStartsWithPrefix() {
        val e = exam("2026-12-19", "09:00", "11:20").toExam()
        assertTrue(e.courseNo.startsWith(CustomExam.COURSE_NO_PREFIX))
        assertEquals("7", e.courseNo.removePrefix(CustomExam.COURSE_NO_PREFIX))
    }

    @Test
    fun differentExams_haveDifferentCourseNo() {
        val a = exam("2026-12-19", "09:00", "11:20").toExam()
        val b = exam("2026-12-19", "09:00", "11:20").copy(id = 8L).toExam()
        assertNotEquals(a.courseNo, b.courseNo)
    }
}
