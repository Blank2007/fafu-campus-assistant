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

    /** 等级考试成绩；补考安排（v6.3，两页都是 GET 即出数据） */
    private const val PAGE_LEVEL = "xsdjkscx.aspx"
    private const val GN_LEVEL = "N121605"
    private const val PAGE_RETAKE = "xbkkscx.aspx"
    private const val GN_RETAKE = "N121614"

    data class Outcome(
        val result: EduParser.Result,
        /** 失败页面的提示（至少一页失败时非空） */
        val failedPages: List<String>,
        /** 个人课表解析结果；页面失败或解析不出时为空，此时不动用户的课表 */
        val courses: List<Course> = emptyList(),
        /** 课表相关的提示（解析告警 / 一节课都没解析出来），null 表示正常 */
        val scheduleNote: String? = null,
        /**
         * 本轮是否被教务的「先完成教学评价」拦住了（v6.8）。
         *
         * 被拦时成绩 / 班级课表 / 培养计划 / 等级考试 / 个人信息都会抓到同一个拦截页，
         * 这时候逐页报「抓取失败」只会让结果页堆五条糊话，改成一句「先去评教」更有用。
         */
        val evalRequired: Boolean = false,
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
        var evalRequired = false

        fun grab(page: String, gn: String, label: String): String =
            try {
                session.fetchModuleHtml(studentId, name, page, gn)
            } catch (e: ZfsoftException) {
                // 评教拦截不算「这页坏了」：单列一个标记，界面上换一句话说
                if (e.message == ZfsoftClient.EVAL_REQUIRED) evalRequired = true
                else failed += label + "：" + (e.message ?: "抓取失败")
                ""
            }

        // 补考页是可选页：教务在没开补考/页面自身异常时会直接 302 到
        // /zdy.htm?aspxerrorpath=/xbkkscx.aspx 的服务器错误页（实测 2026-11-30，同会话其它页都正常）。
        // 所以这一页不带 xm 抓（带了就报错），失败也不记进 failedPages —— 不拿教务自己的毛病打扰用户。
        fun grabOptional(page: String, gn: String): String =
            try {
                session.fetchModuleHtml(studentId, name, page, gn, includeName = false)
            } catch (e: ZfsoftException) {
                if (e.message == ZfsoftClient.EVAL_REQUIRED) evalRequired = true
                ""
            }

        // 培养计划要走 POST（默认只显示第 1 学期），跟其它页的 GET 不一样
        fun grabPlan(): String =
            try {
                session.fetchPlanHtml(studentId, name)
            } catch (e: ZfsoftException) {
                if (e.message == ZfsoftClient.EVAL_REQUIRED) evalRequired = true
                else failed += "培养计划：" + (e.message ?: "抓取失败")
                ""
            }

        val examHtml = grab(PAGE_EXAM, GN_EXAM, "考试安排")
        val gradeHtml = grab(PAGE_GRADE, GN_GRADE, "成绩")
        val classHtml = grab(PAGE_CLASS, GN_CLASS, "班级课表")
        val planHtml = grabPlan()
        val levelHtml = grab(PAGE_LEVEL, GN_LEVEL, "等级考试")
        val retakeHtml = grabOptional(PAGE_RETAKE, GN_RETAKE)
        val scheduleHtml = grab(PAGE_SCHEDULE, GN_SCHEDULE, "课表")

        // v6.8：历年成绩 + 个人信息都是「顺带多抓一页」，失败就当没有，不进 failedPages ——
        // 这两块是加分项，不该让整轮同步显示成「有页面失败」。
        val allGradeHtml = try {
            session.fetchAllGradesHtml(studentId, name)
        } catch (e: ZfsoftException) {
            if (e.message == ZfsoftClient.EVAL_REQUIRED) evalRequired = true
            ""
        }
        val profileHtml = try {
            session.fetchProfileHtml(studentId, name)
        } catch (e: ZfsoftException) {
            if (e.message == ZfsoftClient.EVAL_REQUIRED) evalRequired = true
            ""
        }

        val result = EduParser.parseAll(
            examHtml, gradeHtml, classHtml, planHtml, levelHtml, retakeHtml,
        )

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
        // 历年成绩：拿到「全部」页就用它（含本学期），没拿到就退回本学期那一页，
        // 至少保证「学分进度」不会因为一次 POST 失败就整块变成 0。
        val history = EduParser.parseHistory(if (allGradeHtml.isBlank()) gradeHtml else allGradeHtml)
        val scheduleExtra = EduParser.parseScheduleExtra(scheduleHtml)
        // 学院 / 专业 / 行政班：成绩页表头是第一来源，被评教拦住时退回个人信息页（v6.8.1）
        val profile = EduParser.parseProfile(profileHtml)
        val snapshot = result.snapshot.copy(
            history = history,
            profile = profile,
            // 姓名只用于学业页打招呼（v6.8.2）：登录时从首页 id="xhxm" 读到，读不到就是空串
            studentName = name.trim(),
            college = result.snapshot.college.ifBlank { profile.college },
            profession = result.snapshot.profession.ifBlank { profile.profession },
            clazz = result.snapshot.clazz.ifBlank { profile.clazz },
            unscheduled = scheduleExtra.unscheduled,
            intern = scheduleExtra.intern,
        )
        return Outcome(
            result = EduParser.Result(snapshot, result.warnings),
            failedPages = failed,
            courses = parsed.courses,
            scheduleNote = note,
            evalRequired = evalRequired,
        )
    }
}
