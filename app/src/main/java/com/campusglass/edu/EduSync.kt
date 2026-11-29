package com.campusglass.edu

import com.campusglass.schedule.Course
import com.campusglass.schedule.ZfsoftClient
import com.campusglass.schedule.ZfsoftException
import com.campusglass.schedule.ZfsoftParser

/**
 * 教务数据同步（v5.9 新增）。
 *
 * 流程：账号密码 + 验证码登录一次 → 串行抓四个页面 → 解析 → 合成一份 [EduSnapshot]。
 *
 * v5.9.4：多抓一页「学生个人课表」，同步顺带把课表写进课表模块
 * （用户要求：教务信息导入时连课表一起导入，不要再手动倒分享码）。
 * 之所以要"手动刷新"而不是后台自动跑：教务用浏览器会话 cookie，
 * App 里保活会话等于把密码常驻内存/网络，收益远不抵风险。
 */
object EduSync {

    /** 左菜单里三个入口的 (页面, 功能号)，2026-11 实测 */
    private const val PAGE_EXAM = "xskscx.aspx"
    private const val GN_EXAM = "N121603"
    private const val PAGE_GRADE = "xscjcx_dq.aspx"
    private const val GN_GRADE = "N121613"
    private const val PAGE_CLASS = "tjkbcx.aspx"
    private const val GN_CLASS = "N123101"

    /** 学生个人课表。功能号取左侧菜单真实值 N121602（ZfsoftClient 里的 N121601 是历史值） */
    private const val PAGE_SCHEDULE = "xskbcx.aspx"
    private const val GN_SCHEDULE = "N121602"

    data class Outcome(
        val result: EduParser.Result,
        /** 失败页面的提示（至少一页失败时非空） */
        val failedPages: List<String>,
        /** 个人课表解析结果；页面失败或解析不出时为空，此时不动用户的课表 */
        val courses: List<Course> = emptyList(),
        /** 课表相关的提示（解析告警 / 一节课都没解析出来），null 表示正常 */
        val scheduleNote: String? = null,
    ) {
        val ok: Boolean get() = failedPages.isEmpty()
    }

    /**
     * 抓取并解析。调用前必须已经 [ZfsoftClient.Session.login] 成功。
     *
     * 单页失败不影响其它页：教务各功能页的权限/结构偶尔会单独出问题，
     * 让"考试抓到了、成绩没抓到"这种情况也能落库，比整轮作废对用户有用。
     */
    fun sync(session: ZfsoftClient.Session, studentId: String, name: String): Outcome {
        val failed = mutableListOf<String>()

        fun grab(page: String, gn: String, label: String): String =
            try {
                session.fetchModuleHtml(studentId, name, page, gn)
            } catch (e: ZfsoftException) {
                failed += label + "：" + (e.message ?: "抓取失败")
                ""
            }

        val examHtml = grab(PAGE_EXAM, GN_EXAM, "考试安排")
        val gradeHtml = grab(PAGE_GRADE, GN_GRADE, "成绩")
        val classHtml = grab(PAGE_CLASS, GN_CLASS, "班级课表")
        val scheduleHtml = grab(PAGE_SCHEDULE, GN_SCHEDULE, "课表")

        val result = EduParser.parseAll(examHtml, gradeHtml, classHtml)

        // 课表解析：解析器遇到结构变了会返回 warnings，这里透传给界面
        val parsed = if (scheduleHtml.isBlank()) {
            ZfsoftParser.ParseResult(emptyList(), emptyList())
        } else {
            ZfsoftParser.parse(scheduleHtml)
        }
        val note = when {
            parsed.courses.isNotEmpty() -> null
            scheduleHtml.isBlank() -> null                     // 页面本身抓失败，failed 里已有提示
            else -> parsed.warnings.firstOrNull() ?: "课表里没解析出课程，课表保持原样"
        }
        return Outcome(result, failed, parsed.courses, note)
    }
}
