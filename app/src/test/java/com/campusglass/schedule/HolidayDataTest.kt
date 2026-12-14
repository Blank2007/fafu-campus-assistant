package com.campusglass.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 首页校历卡折叠视图（v6.9）的纯逻辑测试。
 *
 * 界面层只负责把返回值画出来，所以这里把「进行中 + 最近 3 条」的挑选规则钉死，
 * 以后改 HolidayData 时不会悄悄把首页折叠态弄坏。
 */
class HolidayDataTest {

    private fun names(list: List<HolidayData.CalendarEvent>) = list.map { it.name }

    @Test
    fun collapsed_midSemester_onlyUpcomingThree() {
        val today = LocalDate.of(2026, 10, 15)
        val got = HolidayData.collapsedEvents(today)
        // 10/15 时校历里还没结束、但尚未开始的最早三条
        assertEquals(listOf("新生军训", "南平校区运动会", "元旦放假"), names(got))
        assertTrue(got.none { it.contains(today) })
    }

    @Test
    fun collapsed_duringHoliday_keepsOngoingFirst() {
        // 2027-02-06 同时落在「寒假」区间内，并且当天是「春节」
        val today = LocalDate.of(2027, 2, 6)
        val got = HolidayData.collapsedEvents(today)
        assertEquals(listOf("寒假", "春节", "元宵节"), names(got))
        assertTrue(got[0].contains(today))
    }

    @Test
    fun collapsed_afterLastEvent_isEmpty() {
        // 全表最后一条是 2027-02-20 元宵节，之后就没有事件了 —— 首页要显示兜底文案
        assertEquals(emptyList<String>(), names(HolidayData.collapsedEvents(LocalDate.of(2027, 3, 1))))
        // 数据覆盖的最后一天（2/20 元宵节当天）还没有结束，仍要显示；
        // 寒假 1/21-2/20 也把 2/20 包在内，所以进行中的有两条。
        assertEquals(listOf("寒假", "元宵节"), names(HolidayData.collapsedEvents(HolidayData.dataEnd)))
    }

    @Test
    fun collapsed_limitIsRespected() {
        val today = LocalDate.of(2026, 8, 1) // 学期还没开始
        assertEquals(3, HolidayData.collapsedEvents(today).size)
        assertEquals(5, HolidayData.collapsedEvents(today, limit = 5).size)
        // 非法上限不该炸，只是没有 upcoming
        assertEquals(emptyList<String>(), names(HolidayData.collapsedEvents(today, limit = -1)))
    }

    @Test
    fun collapsed_isChronologicalAmongUpcoming() {
        val got = HolidayData.collapsedEvents(LocalDate.of(2026, 12, 14))
        assertEquals(got.sortedBy { it.start }, got)
        assertEquals(listOf("元旦放假", "寒假", "春节"), names(got))
    }
}
