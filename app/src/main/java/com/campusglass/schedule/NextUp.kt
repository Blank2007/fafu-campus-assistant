package com.campusglass.schedule

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 「下一节课」的纯计算（v5.9 新增）。
 *
 * 为什么单独抽成 object 而不是塞进 ScheduleStore：ScheduleStore 每个函数都要 Context +
 * SharedPreferences，单测里跑不起来，而这块恰恰是最容易算错的地方（跨天、跨周、正在上课、
 * 学期还没开始、节次表被用户改坏）。这里只吃纯数据，单测可以随便造边界。
 *
 * 时间来源统一用 [java.time.LocalDateTime]，调用方传 `LocalDateTime.now()`；
 * 周次由调用方用 ScheduleStore.weekOf(context, date) 注入，保持本文件不依赖 Android。
 */
object NextUp {

    /** 一节课的绝对时间，dayOffset 0=今天 1=明天 …… */
    data class Upcoming(
        val course: Course,
        val date: LocalDate,
        val start: LocalTime,
        val end: LocalTime,
        val dayOffset: Int,
        val ongoing: Boolean,
    )

    /** 解析 "HH:mm"（也接受 "8:00"，用户手填的节次表不一定是补零格式） */
    fun time(text: String): LocalTime? = try {
        LocalTime.parse(text.trim())
    } catch (e: DateTimeException) {
        null
    }

    private fun periodStart(periodTimes: List<String>, period: Int): LocalTime? {
        if (period < 1 || period > periodTimes.size) return null
        return time(periodTimes[period - 1].substringBefore("-"))
    }

    private fun periodEnd(periodTimes: List<String>, period: Int): LocalTime? {
        if (period < 1 || period > periodTimes.size) return null
        return time(periodTimes[period - 1].substringAfter("-", ""))
    }

    /**
     * 从 [now] 起找最近一节课。
     *
     * @param periodTimes PeriodTable.all(context)，索引 = 节次 - 1，元素形如 "08:00-08:45"
     * @param weekOf 日期 -> 教学周，<=0 表示不在学期内（寒暑假）会被跳过
     * @param lookaheadDays 往后最多看几天，默认 14 天（够覆盖一个「今天没课、下周有课」的周末）
     * @return 正在上的课优先；否则今天之后最近的一节；再否则往后逐天找
     */
    fun next(
        courses: List<Course>,
        now: LocalDateTime,
        periodTimes: List<String>,
        weekOf: (LocalDate) -> Int,
        lookaheadDays: Int = 14,
    ): Upcoming? {
        if (courses.isEmpty() || periodTimes.isEmpty()) return null

        // 先把每门课的起止时间算好，节次越界或节次表解析失败的直接丢掉（不抛异常）
        val timed = courses.mapNotNull { c ->
            val s = c.startPeriod.coerceAtLeast(1)
            val e = c.endPeriod.coerceAtLeast(s)
            val start = periodStart(periodTimes, s) ?: return@mapNotNull null
            val end = periodEnd(periodTimes, e) ?: return@mapNotNull null
            TimedCourse(c, start, end)
        }
        if (timed.isEmpty()) return null

        val today = now.toLocalDate()
        val clock = now.toLocalTime()

        for (offset in 0..lookaheadDays) {
            val date = today.plusDays(offset.toLong())
            val week = weekOf(date)
            if (week <= 0) continue // 不在学期内（开学前/放假中）
            val weekday = date.dayOfWeek.value // 1=周一 … 7=周日
            val sameDay = timed
                .filter { it.course.weekday == weekday && it.course.weeks.contains(week) }
                .sortedBy { it.start }
            if (sameDay.isEmpty()) continue

            if (offset == 0) {
                // 正在上的课最优先：开始时间已过、结束时间还没到
                sameDay.firstOrNull { !it.start.isAfter(clock) && it.end.isAfter(clock) }?.let {
                    return Upcoming(it.course, date, it.start, it.end, 0, ongoing = true)
                }
                sameDay.firstOrNull { it.start.isAfter(clock) }?.let {
                    return Upcoming(it.course, date, it.start, it.end, 0, ongoing = false)
                }
                // 今天的课已经全上完，继续找后面的日子
            } else {
                val first = sameDay.first()
                return Upcoming(first.course, date, first.start, first.end, offset, ongoing = false)
            }
        }
        return null
    }

    private class TimedCourse(val course: Course, val start: LocalTime, val end: LocalTime)

    private val WEEKDAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /** "08:00" 这种补零格式，节次表里本来就是这个格式 */
    fun clock(t: LocalTime): String = "%02d:%02d".format(t.hour, t.minute)

    /** "今天" / "明天" / "周三" */
    fun dayLabel(u: Upcoming): String = when {
        u.ongoing -> "正在上"
        u.dayOffset == 0 -> "今天"
        u.dayOffset == 1 -> "明天"
        u.dayOffset == 2 -> "后天"
        else -> WEEKDAYS[(u.date.dayOfWeek.value - 1 + 7) % 7]
    }

    /** "08:00-09:35" */
    fun timeText(u: Upcoming): String = clock(u.start) + "-" + clock(u.end)

    /**
     * 一句话说明。「正在上」要说清还剩多久，否则用户看不出是刚开始还是已经快下课了。
     */
    fun summary(u: Upcoming, now: LocalDateTime): String = when {
        u.ongoing -> {
            val left = java.time.Duration.between(now.toLocalTime(), u.end).toMinutes().coerceAtLeast(0)
            if (left <= 59) "正在上，" + left.toString() + " 分钟后下课" else "正在上"
        }
        u.dayOffset == 0 -> "今天 " + clock(u.start) + " 开始"
        u.dayOffset == 1 -> "明天 " + clock(u.start)
        else -> u.date.monthValue.toString() + "月" + u.date.dayOfMonth.toString() + "日 " +
            dayLabel(u) + " " + clock(u.start)
    }
}
