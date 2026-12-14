package com.campusglass.edu

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 教务数据快照（v5.7 新增）：一次登录把所有「能顺手带走」的数据抓下来存本地。
 *
 * 为什么是快照而不是实时查：教务用的是 ASP.NET_SessionId 会话 cookie，
 * App 里没有（也不该有）后台常驻会话，只能手动刷新。所以本地永远显示"上次同步的结果"，
 * 并由 UI 明确标出同步时间 —— 数据旧了是用户的知情选择，不是悄悄骗人。
 */

/** 考试安排（xskscx.aspx，8 列） */
data class Exam(
    val course: String,
    /** 原文时间，如「2026年12月13日(08:00-09:30)」 */
    val timeText: String,
    /** 解析出的日期 yyyy-MM-dd，解析失败为空串 */
    val date: String,
    val startTime: String,
    val endTime: String,
    val place: String,
    val form: String,
    val seat: String,
    val campus: String,
    val courseNo: String,
    /**
     * 本机备注：教务接口不提供这一列，只有自己知道「带学生证」「考场改到 B302」这类事，
     * 所以备注只存在本机、不参与同步覆盖。
     *
     * 来源分两种：[CustomExam.note]（自建考试，跟考试条目一起存）和
     * [ExamNoteStore]（教务考试，按 course|date|startTime 单独存一份）。
     */
    val note: String = "",
) {
    /** 用 [date]+[startTime] 拼出的排序键，解析失败排最后 */
    val sortKey: Long get() = runCatching {
        val d = java.time.LocalDate.parse(date)
        val t = java.time.LocalTime.parse(if (startTime.isBlank()) "23:59" else startTime)
        java.time.LocalDateTime.of(d, t).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrDefault(Long.MAX_VALUE)
}

/**
 * 等级考试（xsdjkscx.aspx，10 列，v6.3）。
 *
 * 四六级、计算机等级这类全国考试的成绩。跟 [Exam] 不是一回事：
 * [Exam] 是教务处排的期末考试（还没考），这里是已经考完出分的证书成绩。
 */
data class LevelExam(
    val year: String,
    val term: String,
    /** 等级考试名称，如「全国大学英语四级考试」 */
    val name: String,
    /** 准考证号 */
    val ticket: String,
    /** 考试日期，原文可能只有年月日或空 */
    val dateText: String,
    val score: String,
    val listen: String,
    val read: String,
    val write: String,
    val total: String,
) {
    /** 副标题：学年学期 · 准考证号 · 考试日期 */
    val sub: String
        get() = listOf(
            listOf(year, term).filter { it.isNotBlank() }.joinToString(" "),
            if (ticket.isNotBlank()) "准考证 " + ticket else "",
            dateText,
        ).filter { it.isNotBlank() }.joinToString(" · ")
}

/** 成绩（xscjcx_dq.aspx，14 列） */
data class Grade(
    val year: String,
    val term: String,
    val code: String,
    val name: String,
    /** 课程性质：必修/选修/限选… */
    val nature: String,
    val credit: Double,
    /** 成绩原文，可能是「优秀」「缓考」等非数字 */
    val score: String,
    val gpa: Double?,
    val makeupScore: String,
    val retake: String,
    val college: String,
    val note: String,
) {
    val scoreValue: Double? get() = score.trim().toDoubleOrNull()
    /** 是否计入绩点（有成绩且有学分） */
    val counted: Boolean get() = credit > 0 && gpa != null

    /**
     * 是否通过（v6.8）。
     *
     * 三条判据按可靠度排：先认等级制文字（优秀/良好/中等/及格/合格/通过），再认百分制 60 分，
     * 最后认绩点 1.0 —— 教务把「优秀」这类等级制成绩的绩点留空，只看绩点会漏算；
     * 而只看分数又会把等级制的课当成没成绩。
     */
    val passed: Boolean
        get() {
            val s = score.trim()
            if (s in PASS_WORDS) return true
            if (s in FAIL_WORDS) return false
            scoreValue?.let { return it >= 60.0 }
            gpa?.let { return it >= 1.0 }
            return false
        }

    /** 是否挂科（只看正考成绩，补考另有一列） */
    val failed: Boolean
        get() {
            val s = score.trim()
            if (s in FAIL_WORDS) return true
            scoreValue?.let { return it < 60.0 }
            gpa?.let { return it < 1.0 }
            return false
        }

    private companion object {
        val PASS_WORDS = setOf("优秀", "良好", "中等", "及格", "合格", "通过", "中")
        val FAIL_WORDS = setOf("不及格", "不合格", "未通过")
    }
}

/** 实践课 / 无上课时间的课程（tjkbcx.aspx 的「实践课(或无上课时间)信息」表） */
data class PracticeCourse(
    val name: String,
    val teacher: String,
    val credit: String,
    val weeks: String,
    val time: String,
    val place: String,
)

/** 调停补课信息（tjkbcx.aspx 的「调、停（补）课信息」表） */
data class AdjustRecord(
    val no: String,
    val course: String,
    val original: String,
    val current: String,
    val appliedAt: String,
)

/**
 * 培养计划里的一门课（pyjh.aspx 的 DBGrid，16 列）。
 *
 * 这是「本专业要修哪些课」的大纲，不是「我这学期上了什么」——两者别混：
 * 成绩单是已发生的事，培养计划是培养方案里规定的课。教务默认只显示第 1 学期的，
 * 同步时用 POST 把「建议修读学期」改成「全部」才能一次拿到整个专业（v6.3）。
 */
data class PlanCourse(
    val code: String,
    val name: String,
    val credit: Double,
    /** 周学时，原文形如「4.0-2.0」（理论-实验） */
    val hours: String,
    /** 考核方式：考试 / 考查 / 空 */
    val assess: String,
    /** 课程性质：公共必修课 / 学科基础课 / 专业基础课 … */
    val nature: String,
    /** 课程类别，多数行是空的 */
    val category: String,
    /** 建议修读学期（1-9），解析不出为 0 */
    val term: Int,
    /** 起始结束周，原文形如「01-20」 */
    val weeks: String,
)

/**
 * 一个学期的成绩（v6.8）。
 *
 * 历年成绩页用 POST 把「学年 / 学期」都改成「全部」，一次返回所有学期，
 * 再按 (学年, 学期) 分组。本学期的单科明细另有 [EduSnapshot.grades]，这里是汇总用。
 */
data class TermGrades(
    val year: String,
    val term: String,
    val grades: List<Grade>,
) {
    val label: String
        get() = when {
            year.isBlank() && term.isBlank() -> "没标学期"
            term.isBlank() -> year + " 学年"
            else -> year + " 学年 第 " + term + " 学期"
        }

    /** 本学期学分合计（只算通过且有学分的） */
    val credits: Double get() = grades.filter { it.passed }.sumOf { it.credit }

    /** 本学期加权绩点 */
    val weightedGpa: Double?
        get() {
            val counted = grades.filter { it.counted }
            val c = counted.sumOf { it.credit }
            if (c <= 0.0) return null
            return counted.sumOf { (it.gpa ?: 0.0) * it.credit } / c
        }
}

/**
 * 个人信息里「够用又不敏感」的几项（v6.8）。
 *
 * 只取入学日期 / 宿舍号 / 学制：手机号、家庭电话、籍贯、父母单位这些一律不抓不存，
 * 用户要的是「我哪年入学、住哪」，不是把学籍档案搬到手机上。
 */
data class StudentProfile(
    val enterDate: String = "",
    val dorm: String = "",
    val studyYears: String = "",
    /**
     * 学院 / 专业 / 行政班（v6.8.1）。
     *
     * 这三项平时由成绩页表头给出，但成绩页是评教拦截的重灾区：一旦被拦，
     * 「个人信息」整块就只剩入学日期，界面还得写「还没同步到学院班级」。
     * 个人信息页（xsgrxx.aspx）自己就有这三行，所以顺手取一份当兜底。
     */
    val college: String = "",
    val profession: String = "",
    val clazz: String = "",
) {
    val isEmpty: Boolean
        get() = enterDate.isBlank() && dorm.isBlank() && studyYears.isBlank() &&
            college.isBlank() && profession.isBlank() && clazz.isBlank()
}

/**
 * 毕业学分进度 / 学业预警（v6.8）。
 *
 * 全部在本地算：培养计划（要修哪些课、各多少学分）+ 已出分成绩（过没过）。
 * 教务没有「学分进度」这个页面，所以口径要说清：学分按成绩单累计，缺口只列培养计划里的
 * **必修课** —— 选修课本来就有选择余地，列成缺口会吓人。
 */
data class CreditProgress(
    /** 培养计划总学分 */
    val planCredits: Double,
    /** 已通过学分（成绩单里通过且有学分的课，含计划外的选修） */
    val earnedCredits: Double,
    /** 培养计划里的课程门数 */
    val planCourses: Int,
    /** 其中已通过的门数（按课程名匹配） */
    val passedCourses: Int,
    /** 还没通过的必修课，按建议修读学期升序 */
    val remainingRequired: List<PlanCourse>,
    /** 挂科记录 */
    val failed: List<Grade>,
    /** 每学期加权绩点，学期升序 */
    val gpaByTerm: List<Pair<String, Double?>>,
) {
    /** 学分完成度 0..1 */
    val ratio: Float
        get() = if (planCredits <= 0.0) 0f else (earnedCredits / planCredits).toFloat().coerceIn(0f, 1f)

    val isEmpty: Boolean get() = planCredits <= 0.0 && earnedCredits <= 0.0 && planCourses == 0
}

/** 一次同步的完整结果 */
data class EduSnapshot(
    val syncedAt: Long = 0L,
    /** 成绩页里的学期标题，如「2026-2027学年第1学期」 */
    val termLabel: String = "",
    val college: String = "",
    val profession: String = "",
    val clazz: String = "",
    /**
     * 登录时从教务首页 id="xhxm"（形如「吕少伟同学」）读到的姓名（v6.8.2）。
     * 只用来在学业页顶部打招呼，别处不显示；没有就空串，界面退化成不带名字的问候。
     */
    val studentName: String = "",
    val exams: List<Exam> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val practice: List<PracticeCourse> = emptyList(),
    val adjusts: List<AdjustRecord> = emptyList(),
    /** 培养计划（v6.3）：整个专业的课程大纲，与「已修」无关 */
    val plan: List<PlanCourse> = emptyList(),
    /** 补考安排（v6.3，xsbkkscx.aspx）：结构与考试一样，只是列表单独放，界面并进「考试」段 */
    val retakes: List<Exam> = emptyList(),
    /** 等级考试成绩（v6.3，xsdjkscx.aspx） */
    val levels: List<LevelExam> = emptyList(),
    /** 历学年成绩（v6.8）：成绩页 POST「学年=全部 / 学期=全部」一次拉全，按学期分组 */
    val history: List<TermGrades> = emptyList(),
    /** 个人课表页「未安排上课时间的课程」（v6.8）：实践、军训这类没有固定节次的课 */
    val unscheduled: List<PracticeCourse> = emptyList(),
    /** 个人课表页「实习课信息」（v6.8），多数账号为空 */
    val intern: List<PracticeCourse> = emptyList(),
    /** 个人信息里够用又不敏感的三项（v6.8，xsgrxx.aspx） */
    val profile: StudentProfile = StudentProfile(),
) {
    val isEmpty: Boolean
        get() = exams.isEmpty() && grades.isEmpty() && practice.isEmpty() &&
            adjusts.isEmpty() && plan.isEmpty() && retakes.isEmpty() && levels.isEmpty() &&
            history.isEmpty() && unscheduled.isEmpty() && intern.isEmpty()

    /** 培养计划按建议修读学期分组，学期升序，学期 0（解析不出）排最后 */
    fun planByTerm(): List<Pair<Int, List<PlanCourse>>> =
        plan.groupBy { it.term }.toList()
            .sortedWith(compareBy({ if (it.first <= 0) Int.MAX_VALUE else it.first }, { it.first }))
            .map { (term, list) -> term to list }

    /** 培养计划总学分（只算有学分的课） */
    val planCredits: Double get() = plan.filter { it.credit > 0 }.sumOf { it.credit }

    /** 加权平均绩点（按学分加权，只算有绩点的课程） */
    val weightedGpa: Double?
        get() {
            val counted = grades.filter { it.counted }
            val credits = counted.sumOf { it.credit }
            if (credits <= 0.0) return null
            return counted.sumOf { (it.gpa ?: 0.0) * it.credit } / credits
        }

    /** 已修学分：出过分就算（含「优秀/良好」这类等级制），缓考缺考不算 */
    val totalCredits: Double
        get() = grades.filter {
            it.credit > 0 && (it.gpa != null || it.score.trim().isNotBlank() && it.score.trim() !in NO_CREDIT)
        }.sumOf { it.credit }

    /** 所有成绩：本学期 + 历学年，按「学年|学期|课程名」去重（重修记录只留一条） */
    val allGrades: List<Grade>
        get() = (grades + history.flatMap { it.grades })
            .distinctBy { (it.year + "|" + it.term + "|" + it.name).trim() }

    /**
     * 已通过学分（v6.8）：跨全部学期累计。
     *
     * 跟 [totalCredits] 的区别：那个只看本学期、且要求出过分；这个看所有学期、且要求真过了，
     * 挂科的课不算学分 —— 学分进度用它。
     */
    val earnedCredits: Double
        get() = allGrades.filter { it.passed && it.credit > 0 }.sumOf { it.credit }

    /** 按学期分组的成绩：有历年数据用历年，只有本学期数据就只这一组 */
    fun termGroups(): List<TermGrades> {
        if (history.isNotEmpty()) return history.sortedBy { it.year + it.term }
        return grades.groupBy { it.year to it.term }
            .map { (k, v) -> TermGrades(k.first, k.second, v) }
            .sortedBy { it.year + it.term }
    }

    /** 学分进度 / 学业预警，全部本地算（培养计划 + 全部成绩） */
    fun creditProgress(): CreditProgress {
        val all = allGrades
        val passedNames = all.filter { it.passed }.map { it.name.trim() }.toSet()
        return CreditProgress(
            planCredits = planCredits,
            earnedCredits = all.filter { it.passed && it.credit > 0 }.sumOf { it.credit },
            planCourses = plan.size,
            passedCourses = plan.count { it.name.trim() in passedNames },
            remainingRequired = plan
                .filter { it.nature.contains("必修") && it.name.trim() !in passedNames }
                .sortedWith(compareBy({ if (it.term <= 0) Int.MAX_VALUE else it.term }, { it.name })),
            failed = all.filter { it.failed },
            gpaByTerm = termGroups().map { it.label to it.weightedGpa },
        )
    }

    private companion object {
        val NO_CREDIT = setOf("缓考", "缺考", "免修", "未出分")
    }

    /** 还没到的考试，按时间升序 */
    fun upcomingExams(now: Long = System.currentTimeMillis()): List<Exam> =
        exams.filter { it.sortKey != Long.MAX_VALUE && it.sortKey >= now }.sortedBy { it.sortKey }

    fun pastExams(now: Long = System.currentTimeMillis()): List<Exam> =
        exams.filter { it.sortKey == Long.MAX_VALUE || it.sortKey < now }.sortedByDescending { it.sortKey }
}

/**
 * 快照持久化：SharedPreferences + org.json（跟 ScheduleStore 一致的风格，不引序列化库）。
 * 只存教务公开给学生的本人数据，不含密码 —— 密码在 ZfCredentials 里用 Keystore 加密。
 */
object EduStore {

    private const val PREFS = "edu_snapshot"
    private const val KEY = "snapshot_v1"

    /**
     * 快照变更版本号（v5.9）：每次 [save] / [clear] 自增。
     *
     * 为什么要这个：Compose 的 `remember { load(context) }` 只在 key 变化时重算，
     * 页面一直挂在组合里（比如首页被学业页盖住、或同步发生在另一个页面）就不会重新读盘，
     * 于是同步成功、首页卡片却还显示「还没同步过」。UI 观察这个版本号即可强制重新 load。
     */
    val version = androidx.compose.runtime.mutableIntStateOf(0)

    fun load(context: Context): EduSnapshot? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return null
        return runCatching { decode(raw) }.getOrNull()
    }

    fun save(context: Context, snapshot: EduSnapshot) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, encode(snapshot))
            .apply()
        version.intValue++
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        version.intValue++
    }

    // ---------------- 编解码 ----------------

    // internal：单测要验证快照存取不丢字段（v6.8.2 加姓名时漏过 key 就会静默丢）
    internal fun encode(s: EduSnapshot): String {
        val o = JSONObject()
        o.put("syncedAt", s.syncedAt)
        o.put("termLabel", s.termLabel)
        o.put("college", s.college)
        o.put("profession", s.profession)
        o.put("clazz", s.clazz)
        o.put("studentName", s.studentName)
        o.put("exams", JSONArray().apply {
            s.exams.forEach { e ->
                put(JSONArray().apply {
                    put(e.course); put(e.timeText); put(e.date); put(e.startTime); put(e.endTime)
                    put(e.place); put(e.form); put(e.seat); put(e.campus); put(e.courseNo)
                })
            }
        })
        // 成绩序列化成 12 项数组，本学期与历学年共用（格式必须一致，decode 端只有一份解析）
        fun gradeArr(g: Grade): JSONArray = JSONArray().apply {
            put(g.year); put(g.term); put(g.code); put(g.name); put(g.nature)
            put(g.credit); put(g.score); put(g.gpa?.toString().orEmpty())
            put(g.makeupScore); put(g.retake); put(g.college); put(g.note)
        }
        fun practiceArr(p: PracticeCourse): JSONArray = JSONArray().apply {
            put(p.name); put(p.teacher); put(p.credit); put(p.weeks); put(p.time); put(p.place)
        }
        o.put("grades", JSONArray().apply { s.grades.forEach { put(gradeArr(it)) } })
        o.put("practice", JSONArray().apply {
            s.practice.forEach { p ->
                put(JSONArray().apply { put(p.name); put(p.teacher); put(p.credit); put(p.weeks); put(p.time); put(p.place) })
            }
        })
        o.put("adjusts", JSONArray().apply {
            s.adjusts.forEach { a ->
                put(JSONArray().apply { put(a.no); put(a.course); put(a.original); put(a.current); put(a.appliedAt) })
            }
        })
        o.put("plan", JSONArray().apply {
            s.plan.forEach { p ->
                put(JSONArray().apply {
                    put(p.code); put(p.name); put(p.credit); put(p.hours); put(p.assess)
                    put(p.nature); put(p.category); put(p.term); put(p.weeks)
                })
            }
        })
        o.put("retakes", JSONArray().apply {
            s.retakes.forEach { e ->
                put(JSONArray().apply {
                    put(e.course); put(e.timeText); put(e.date); put(e.startTime); put(e.endTime)
                    put(e.place); put(e.form); put(e.seat); put(e.campus); put(e.courseNo)
                })
            }
        })
        o.put("levels", JSONArray().apply {
            s.levels.forEach { l ->
                put(JSONArray().apply {
                    put(l.year); put(l.term); put(l.name); put(l.ticket); put(l.dateText)
                    put(l.score); put(l.listen); put(l.read); put(l.write); put(l.total)
                })
            }
        })
        o.put("history", JSONArray().apply {
            s.history.forEach { t ->
                put(JSONObject().apply {
                    put("year", t.year)
                    put("term", t.term)
                    put("grades", JSONArray().apply { t.grades.forEach { put(gradeArr(it)) } })
                })
            }
        })
        o.put("unscheduled", JSONArray().apply { s.unscheduled.forEach { put(practiceArr(it)) } })
        o.put("intern", JSONArray().apply { s.intern.forEach { put(practiceArr(it)) } })
        o.put("profile", JSONObject().apply {
            put("enterDate", s.profile.enterDate)
            put("dorm", s.profile.dorm)
            put("studyYears", s.profile.studyYears)
            put("college", s.profile.college)
            put("profession", s.profile.profession)
            put("clazz", s.profile.clazz)
        })
        return o.toString()
    }

    internal fun decode(raw: String): EduSnapshot {
        val o = JSONObject(raw)
        fun arr(key: String): JSONArray = o.optJSONArray(key) ?: JSONArray()
        fun str(a: JSONArray, i: Int): String = a.optString(i, "")
        fun dbl(a: JSONArray, i: Int): Double = a.optString(i, "").toDoubleOrNull() ?: 0.0

        val exams = (0 until arr("exams").length()).map { i ->
            val a = arr("exams").getJSONArray(i)
            Exam(
                course = str(a, 0), timeText = str(a, 1), date = str(a, 2),
                startTime = str(a, 3), endTime = str(a, 4), place = str(a, 5),
                form = str(a, 6), seat = str(a, 7), campus = str(a, 8), courseNo = str(a, 9),
            )
        }
        fun gradeOf(a: JSONArray): Grade = Grade(
            year = str(a, 0), term = str(a, 1), code = str(a, 2), name = str(a, 3),
            nature = str(a, 4), credit = dbl(a, 5), score = str(a, 6),
            gpa = str(a, 7).toDoubleOrNull(), makeupScore = str(a, 8),
            retake = str(a, 9), college = str(a, 10), note = str(a, 11),
        )

        fun practiceOf(a: JSONArray): PracticeCourse = PracticeCourse(
            name = str(a, 0), teacher = str(a, 1), credit = str(a, 2),
            weeks = str(a, 3), time = str(a, 4), place = str(a, 5),
        )

        val grades = (0 until arr("grades").length()).map { gradeOf(arr("grades").getJSONArray(it)) }
        val practice = (0 until arr("practice").length()).map { i ->
            val a = arr("practice").getJSONArray(i)
            PracticeCourse(
                name = str(a, 0), teacher = str(a, 1), credit = str(a, 2),
                weeks = str(a, 3), time = str(a, 4), place = str(a, 5),
            )
        }
        val adjusts = (0 until arr("adjusts").length()).map { i ->
            val a = arr("adjusts").getJSONArray(i)
            AdjustRecord(
                no = str(a, 0), course = str(a, 1), original = str(a, 2),
                current = str(a, 3), appliedAt = str(a, 4),
            )
        }
        val plan = (0 until arr("plan").length()).map { i ->
            val a = arr("plan").getJSONArray(i)
            PlanCourse(
                code = str(a, 0), name = str(a, 1),
                credit = dbl(a, 2), hours = str(a, 3), assess = str(a, 4),
                nature = str(a, 5), category = str(a, 6),
                term = str(a, 7).toIntOrNull() ?: 0, weeks = str(a, 8),
            )
        }
        val retakes = (0 until arr("retakes").length()).map { i ->
            val a = arr("retakes").getJSONArray(i)
            Exam(
                course = str(a, 0), timeText = str(a, 1), date = str(a, 2),
                startTime = str(a, 3), endTime = str(a, 4), place = str(a, 5),
                form = str(a, 6), seat = str(a, 7), campus = str(a, 8), courseNo = str(a, 9),
            )
        }
        val levels = (0 until arr("levels").length()).map { i ->
            val a = arr("levels").getJSONArray(i)
            LevelExam(
                year = str(a, 0), term = str(a, 1), name = str(a, 2), ticket = str(a, 3),
                dateText = str(a, 4), score = str(a, 5), listen = str(a, 6),
                read = str(a, 7), write = str(a, 8), total = str(a, 9),
            )
        }
        val history = (0 until arr("history").length()).mapNotNull { i ->
            val t = arr("history").optJSONObject(i) ?: return@mapNotNull null
            val inner = t.optJSONArray("grades") ?: JSONArray()
            TermGrades(
                year = t.optString("year", ""),
                term = t.optString("term", ""),
                grades = (0 until inner.length()).map { gradeOf(inner.getJSONArray(it)) },
            )
        }
        val profileObj = o.optJSONObject("profile")
        return EduSnapshot(
            syncedAt = o.optLong("syncedAt", 0L),
            termLabel = o.optString("termLabel", ""),
            college = o.optString("college", ""),
            profession = o.optString("profession", ""),
            clazz = o.optString("clazz", ""),
            studentName = o.optString("studentName", ""),
            exams = exams,
            grades = grades,
            practice = practice,
            adjusts = adjusts,
            plan = plan,
            retakes = retakes,
            levels = levels,
            history = history,
            unscheduled = (0 until arr("unscheduled").length()).map { practiceOf(arr("unscheduled").getJSONArray(it)) },
            intern = (0 until arr("intern").length()).map { practiceOf(arr("intern").getJSONArray(it)) },
            profile = StudentProfile(
                enterDate = profileObj?.optString("enterDate", "").orEmpty(),
                dorm = profileObj?.optString("dorm", "").orEmpty(),
                studyYears = profileObj?.optString("studyYears", "").orEmpty(),
                college = profileObj?.optString("college", "").orEmpty(),
                profession = profileObj?.optString("profession", "").orEmpty(),
                clazz = profileObj?.optString("clazz", "").orEmpty(),
            ),
        )
    }
}

/** 教务数据的展示格式化（只做字符串，不碰状态） */
object EduFormat {
    private val WEEK = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /**
     * 按时段问候（v6.8.2）：学业页顶部标题用。
     *
     * 界限按正常作息划：5~8 早上、9~10 上午、11~12 中午、13~17 下午、18~22 晚上，
     * 23 点到凌晨 4 点算「夜深了」（夜猫子也不该被叫「早上好」）。
     */
    fun greeting(hour: Int): String = when (hour) {
        in 5..8 -> "早上好"
        in 9..10 -> "上午好"
        in 11..12 -> "中午好"
        in 13..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }

    /**
     * 「早上好，吕少伟同学」。姓名在登录教务时顺带读到（[EduSnapshot.studentName]），
     * 没同步过 / 姓名没读到就只说问候，别在名字位置留个空括号。
     */
    fun greetingLine(hour: Int, name: String): String {
        val n = name.trim()
        return if (n.isEmpty()) greeting(hour) else greeting(hour) + "，" + n + "同学"
    }

    /** 「2026-10-31 23:12 同步」；0 表示从未同步 */
    fun syncTime(ms: Long): String {
        if (ms <= 0L) return "还没同步过"
        val t = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
        val f = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        return t.format(f) + " 同步"
    }

    /** 距上次同步多久：「刚刚 / 3 小时前 / 2 天前」 */
    fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
        if (ms <= 0L) return "还没同步过"
        val d = now - ms
        if (d < 60_000L) return "刚刚同步"
        if (d < 3_600_000L) return (d / 60_000L).toString() + " 分钟前同步"
        if (d < 86_400_000L) return (d / 3_600_000L).toString() + " 小时前同步"
        return (d / 86_400_000L).toString() + " 天前同步"
    }

    /** 考试日期行：「12月13日 周日 08:00-09:30」，缺项自动省略 */
    fun examWhen(e: Exam): String {
        val date = runCatching { java.time.LocalDate.parse(e.date) }.getOrNull()
        val day = if (date == null) e.date.ifBlank { e.timeText } else {
            (date.monthValue).toString() + "月" + date.dayOfMonth + "日 " +
                WEEK[(date.dayOfWeek.value - 1) % 7]
        }
        val clock = if (e.startTime.isBlank()) "" else e.startTime + "-" + e.endTime
        return listOf(day, clock).filter { it.isNotBlank() }.joinToString(" ")
    }

    /** 还有几天：「今天 / 明天 / 3 天后」，已过返回空串 */
    fun daysLeft(sortKey: Long, now: Long = System.currentTimeMillis()): String {
        if (sortKey == Long.MAX_VALUE) return ""
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val target = java.time.Instant.ofEpochMilli(sortKey).atZone(zone).toLocalDate()
        return when (val d = java.time.temporal.ChronoUnit.DAYS.between(today, target)) {
            0L -> "今天"
            1L -> "明天"
            2L -> "后天"
            else -> if (d > 0) d.toString() + " 天后" else ""
        }
    }

    /**
     * 周次文本：教务原文用「起止周」表示，单周也写成 17-17，且带前导零（09-10）。
     * 「17-17」→「17」，「09-10」→「9-10」；不是数字区间的原文（如「第1-16周(单)」）原样返回。
     */
    fun weeks(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return ""
        val range = Regex("""^(\d{1,2})\s*[-~—–至]\s*(\d{1,2})$""").find(s)
        if (range != null) {
            val a = range.groupValues[1].toIntOrNull() ?: return s
            val b = range.groupValues[2].toIntOrNull() ?: return s
            return if (a == b) a.toString() else a.toString() + "-" + b
        }
        return s.toIntOrNull()?.toString() ?: s
    }

    /** 学分：「1.0 / 3.5」，去掉多余的 .0 保留一位小数 */
    fun credit(c: Double): String = if (c <= 0.0) "" else String.format("%.1f", c)

    /** GPA：「3.42」 */
    fun gpa(v: Double?): String = if (v == null) "" else String.format("%.2f", v)

    /** 成绩单一条的副标题：学分 · 绩点 · 课程性质 */
    fun gradeSub(g: Grade): String = listOf(
        if (g.credit > 0) credit(g.credit) + " 学分" else "",
        if (g.gpa != null) "绩点 " + gpa(g.gpa) else "",
        g.nature,
        if (g.note.isNotBlank()) g.note else "",
    ).filter { it.isNotBlank() }.joinToString(" · ")
}
