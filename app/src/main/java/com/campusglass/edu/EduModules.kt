package com.campusglass.edu

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Grading
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 学业页的模块清单（v7.0 新增）。
 *
 * 学业页原来是把教务所有板块平铺成一排切换条（课表/考试/成绩/实践课/调停课/培养计划），
 * 加上这一版新做的学分进度、往年成绩、个人信息就到了九个 —— 1080px 宽根本排不下，
 * 而且大部分用户只关心课表和考试。
 *
 * 所以这里把「模块」抽成一层：用户能在设置里勾选常驻模块（最多 [EduModulePrefs.MAX_PINNED] 个），
 * 勾选的排在切换条里，其余全部收进最后一格「更多」。
 *
 * 注意：这些 id 就是 ui.edu.EduNav 里 SEG_* 的旧值（0..5），
 * 因为小部件深链的 pendingSegment 会带着旧值进来，改了 id 就跳错分段。
 */
object EduModule {
    const val SCHEDULE = 0
    const val EXAM = 1
    const val GRADE = 2
    const val PRACTICE = 3
    const val ADJUST = 4
    const val PLAN = 5
    const val CREDIT = 6
    const val HISTORY = 7
    const val PROFILE = 8

    data class Info(
        val id: Int,
        val label: String,
        val short: String,
        val desc: String,
        val icon: ImageVector,
    )

    /** 设置页里的顺序：常用的在前 */
    val ALL: List<Info> = listOf(
        Info(SCHEDULE, "课表", "课表", "本周课表，左右切周", Icons.Filled.CalendarMonth),
        Info(EXAM, "考试", "考试", "考试安排，可以自己加一条", Icons.Filled.School),
        Info(GRADE, "成绩", "成绩", "本学期成绩与绩点", Icons.AutoMirrored.Filled.Grading),
        Info(CREDIT, "学分进度", "学分", "培养计划完成度、还差哪几门、挂科预警", Icons.Filled.PieChart),
        Info(HISTORY, "往年成绩", "往年", "历学年成绩，按学期分开看", Icons.Filled.History),
        Info(PRACTICE, "实践课", "实践", "实践、军训、实习这类没有固定节次的课", Icons.Filled.AutoStories),
        Info(ADJUST, "调停课", "调停", "教务发布的调停补课通知", Icons.Filled.SwapHoriz),
        Info(PLAN, "培养计划", "培养", "本专业要修的全部课程", Icons.AutoMirrored.Filled.MenuBook),
        Info(PROFILE, "个人信息", "信息", "学院、专业、行政班、入学日期", Icons.Filled.Person),
    )

    fun info(id: Int): Info = ALL.firstOrNull { it.id == id } ?: ALL.first()
}

/**
 * 学业页模块的显示偏好。
 *
 * 不用 DataStore：这里只有一个逗号串，SharedPreferences 足够，而且
 * [version] 让首页/学业页通过 remember(version) 感知变化（EduStore 用的是同一套做法）。
 */
object EduModulePrefs {
    private const val PREFS = "edu_modules"
    private const val KEY = "visible"

    /** 默认只要课表和考试，其余收进更多 */
    val DEFAULT: List<Int> = listOf(EduModule.SCHEDULE, EduModule.EXAM)

    /** 切换条最多几格（再多标签就要被截断了） */
    const val MAX_PINNED = 4

    val version = mutableIntStateOf(0)

    /**
     * 把一串模块 id 收拾干净：丢掉不认识的 id、去重、截到 [MAX_PINNED]；
     * 全被划掉（或存档坏了）时回到 [DEFAULT]，避免切换条里只剩「更多」。
     */
    internal fun sanitize(ids: List<Int>): List<Int> {
        val kept = ids
            .filter { id -> EduModule.ALL.any { it.id == id } }
            .distinct()
            .take(MAX_PINNED)
        return if (kept.isEmpty()) DEFAULT else kept
    }

    fun load(context: Context): List<Int> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return DEFAULT
        return sanitize(raw.split(",").mapNotNull { it.trim().toIntOrNull() })
    }

    fun save(context: Context, ids: List<Int>) {
        val kept = sanitize(ids)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, kept.joinToString(","))
            .apply()
        version.intValue++
    }
}
