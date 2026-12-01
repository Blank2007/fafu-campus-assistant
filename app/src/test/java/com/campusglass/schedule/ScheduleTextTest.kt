package com.campusglass.schedule

import org.junit.Assert.assertEquals
import org.junit.Test

/** v6.6：课表格子排版的纯函数单测（字号迁移、行高派生、每格行数）。 */
class ScheduleTextTest {

    @Test
    fun normalizeSp_roundsToHalfStepAndClamps() {
        assertEquals(9.5f, ScheduleText.normalizeSp(9.26f), 1e-6f)
        assertEquals(10f, ScheduleText.normalizeSp(10.2f), 1e-6f)
        // 越界夹到 8~16
        assertEquals(8f, ScheduleText.normalizeSp(5f), 1e-6f)
        assertEquals(16f, ScheduleText.normalizeSp(20f), 1e-6f)
    }

    @Test
    fun rowHeightDp_derivesFromFontAndClamps() {
        // 10sp → 70dp：和旧「中」档 78dp 相比更紧凑，正好配小一号的字
        assertEquals(70, ScheduleText.rowHeightDp(10f))
        // 13sp → 91dp
        assertEquals(91, ScheduleText.rowHeightDp(13f))
        // 8sp → 56 → 夹到下限 60
        assertEquals(60, ScheduleText.rowHeightDp(8f))
        // 16sp → 112 → 夹到上限 110
        assertEquals(110, ScheduleText.rowHeightDp(16f))
    }

    @Test
    fun lineHeightDp_followsFont() {
        assertEquals(12, ScheduleText.lineHeightDp(10f))
        assertEquals(10, ScheduleText.lineHeightDp(8f))
        assertEquals(20, ScheduleText.lineHeightDp(16f))
    }

    @Test
    fun nameMaxLines_leavesRoomForTwoSubLines() {
        // 单节课：10sp 时行高 70dp，格子 66dp；留出地点/教师两行后课名还能排 2 行
        assertEquals(2, ScheduleText.nameMaxLines(66, 10f, withSub = true))
        // 只放课名时同样的格子能排 4 行
        assertEquals(4, ScheduleText.nameMaxLines(66, 10f, withSub = false))
    }

    @Test
    fun nameMaxLines_atLeastOneLineEvenInTinyCell() {
        assertEquals(1, ScheduleText.nameMaxLines(20, 16f, withSub = true))
        assertEquals(1, ScheduleText.nameMaxLines(0, 16f, withSub = true))
    }

    @Test
    fun nameMaxLines_cappedForTallSpans() {
        // 连排 4 节 16sp：格子 436dp，也不该排成十几行
        assertEquals(8, ScheduleText.nameMaxLines(436, 16f, withSub = false))
    }

    @Test
    fun subAndTimeFontAreSmallerThanMain() {
        assertEquals(9.2f, ScheduleText.subSp(10f), 1e-6f)
        assertEquals(8f, ScheduleText.timeSp(10f), 1e-6f)
        // 字号拉满时左侧时间字不再无限变大
        assertEquals(11f, ScheduleText.timeSp(16f), 1e-6f)
        // 字号最小时也别小过 7sp
        assertEquals(7f, ScheduleText.timeSp(8f), 1e-6f)
    }
    @Test
    fun subMaxLines_growsWithCellHeight() {
        // 单节课 10sp：格子 66dp 只够课名 2 行 + 地点 1 行 + 教师 1 行
        assertEquals(1, ScheduleText.subMaxLines(66, 10f, withSub = true))
        // 连排两节 / 三节：格子够高，地点能放 2 行
        assertEquals(2, ScheduleText.subMaxLines(136, 10f, withSub = true))
        assertEquals(2, ScheduleText.subMaxLines(206, 10f, withSub = true))
        // 只显示课名时不给副行留位置
        assertEquals(1, ScheduleText.subMaxLines(206, 10f, withSub = false))
    }
}
