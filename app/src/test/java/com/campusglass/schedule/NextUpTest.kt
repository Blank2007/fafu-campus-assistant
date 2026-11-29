package com.campusglass.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NextUpTest {

    // 六节课的假节次表，别改：下面的时间断言都按它算
    private val p6 = listOf(
        "08:00-08:45",
        "08:50-09:35",
        "09:55-10:40",
        "10:45-11:30",
        "11:35-12:20",
        "14:00-14:45",
    )

    private fun course(
        name: String,
        weekday: Int,
        startPeriod: Int,
        endPeriod: Int = startPeriod,
        weeks: Set<Int> = setOf(12),
    ) = Course(
        id = name,
        name = name,
        weekday = weekday,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        weeks = weeks,
    )

    private val week12: (LocalDate) -> Int = { 12 }

    // 2026-11-30 是周一
    private val mon = LocalDate.of(2026, 11, 30)
    private fun at(hour: Int, minute: Int = 0) = LocalDateTime.of(mon, LocalTime.of(hour, minute))

    @Test
    fun ongoing_class_wins_over_later_one() {
        val courses = listOf(
            course("高数", weekday = 1, startPeriod = 1, endPeriod = 2),
            course("英语", weekday = 1, startPeriod = 3),
        )
        val u = NextUp.next(courses, at(9), p6, week12)!!
        assertEquals("高数", u.course.name)
        assertTrue(u.ongoing)
        assertEquals(0, u.dayOffset)
        assertEquals(LocalTime.of(9, 35), u.end)
        assertEquals("正在上，35 分钟后下课", NextUp.summary(u, at(9)))
        assertEquals("正在上", NextUp.dayLabel(u))
    }

    @Test
    fun ongoing_with_more_than_an_hour_left_has_no_minute_countdown() {
        val u = NextUp.next(listOf(course("大物", weekday = 1, startPeriod = 1, endPeriod = 3)), at(8, 5), p6, week12)!!
        assertTrue(u.ongoing)
        assertEquals(LocalTime.of(10, 40), u.end)
        assertEquals("正在上", NextUp.summary(u, at(8, 5)))
    }

    @Test
    fun next_class_today_after_the_current_one() {
        val courses = listOf(
            course("高数", weekday = 1, startPeriod = 1, endPeriod = 2),
            course("英语", weekday = 1, startPeriod = 3),
        )
        val u = NextUp.next(courses, at(9, 40), p6, week12)!!
        assertEquals("英语", u.course.name)
        assertFalse(u.ongoing)
        assertEquals(LocalTime.of(9, 55), u.start)
        assertEquals("今天", NextUp.dayLabel(u))
        assertEquals("今天 09:55 开始", NextUp.summary(u, at(9, 40)))
    }

    @Test
    fun class_finished_for_today_rolls_to_tomorrow() {
        val courses = listOf(
            course("高数", weekday = 1, startPeriod = 1, endPeriod = 2),
            course("制图", weekday = 2, startPeriod = 1, endPeriod = 2),
        )
        val u = NextUp.next(courses, at(12, 30), p6, week12)!!
        assertEquals("制图", u.course.name)
        assertEquals(1, u.dayOffset)
        assertEquals("明天", NextUp.dayLabel(u))
        assertEquals("明天 08:00", NextUp.summary(u, at(12, 30)))
    }

    @Test
    fun weekend_with_no_class_looks_ahead_to_next_week() {
        // 只有下周一（12-07）有课，从本周六开始找
        val sat = LocalDateTime.of(2026, 12, 5, 10, 0)
        val u = NextUp.next(listOf(course("高数", weekday = 1, startPeriod = 1, endPeriod = 2)), sat, p6, week12)!!
        assertEquals(LocalDate.of(2026, 12, 7), u.date)
        assertEquals(2, u.dayOffset)
        assertEquals("后天", NextUp.dayLabel(u))
        assertEquals("12月7日 后天 08:00", NextUp.summary(u, sat))
    }

    @Test
    fun class_whose_weeks_do_not_include_this_week_is_skipped() {
        val courses = listOf(
            course("单周课", weekday = 1, startPeriod = 1, endPeriod = 2, weeks = setOf(11)),
            course("英语", weekday = 1, startPeriod = 3),
        )
        val u = NextUp.next(courses, at(7), p6, week12)!!
        assertEquals("英语", u.course.name)
        assertEquals(0, u.dayOffset)
    }

    @Test
    fun week_zero_means_holiday_so_there_is_no_next_class() {
        val courses = listOf(course("高数", weekday = 1, startPeriod = 1))
        assertNull(NextUp.next(courses, at(7), p6, weekOf = { 0 }))
    }

    @Test
    fun empty_course_list_returns_null() {
        assertNull(NextUp.next(emptyList(), at(7), p6, week12))
    }

    @Test
    fun empty_period_table_returns_null() {
        assertNull(NextUp.next(listOf(course("高数", weekday = 1, startPeriod = 1)), at(7), emptyList(), week12))
    }

    @Test
    fun broken_period_time_is_skipped_instead_of_crashing() {
        val broken = listOf("xx-yy", "08:50-09:35")
        assertNull(NextUp.next(listOf(course("高数", weekday = 1, startPeriod = 1)), at(7), broken, week12))
        // 第二节还能用，说明只丢掉坏的那一节
        val u = NextUp.next(listOf(course("高数", weekday = 1, startPeriod = 2)), at(7), broken, week12)!!
        assertEquals(LocalTime.of(8, 50), u.start)
    }

    @Test
    fun period_out_of_range_is_ignored() {
        val courses = listOf(
            course("越界课", weekday = 1, startPeriod = 99),
            course("英语", weekday = 1, startPeriod = 1, endPeriod = 2),
        )
        val u = NextUp.next(courses, at(7), p6, week12)!!
        assertEquals("英语", u.course.name)
    }

    @Test
    fun end_period_smaller_than_start_is_clamped() {
        val u = NextUp.next(listOf(course("高数", weekday = 1, startPeriod = 2, endPeriod = 1)), at(7), p6, week12)!!
        assertEquals(LocalTime.of(8, 50), u.start)
        assertEquals(LocalTime.of(9, 35), u.end)
        assertEquals("08:50-09:35", NextUp.timeText(u))
    }

    @Test
    fun lookahead_window_is_respected() {
        // 周一下午 10:00 起找：本周一已经上完了，最近的一节是下周一（第 7 天）
        val courses = listOf(course("高数", weekday = 1, startPeriod = 1))
        val far = LocalDateTime.of(2026, 11, 2, 10, 0)
        assertNull(NextUp.next(courses, far, p6, week12, lookaheadDays = 3))
        // 放宽窗口就能找到
        assertEquals(7, NextUp.next(courses, far, p6, week12, lookaheadDays = 40)!!.dayOffset)
    }

    @Test
    fun clock_and_time_text_are_zero_padded() {
        assertEquals("08:05", NextUp.clock(LocalTime.of(8, 5)))
        assertEquals("14:00", NextUp.clock(LocalTime.of(14, 0)))
        val u = NextUp.next(listOf(course("高数", weekday = 1, startPeriod = 1, endPeriod = 2)), at(7), p6, week12)!!
        assertEquals("08:00-09:35", NextUp.timeText(u))
    }
}
