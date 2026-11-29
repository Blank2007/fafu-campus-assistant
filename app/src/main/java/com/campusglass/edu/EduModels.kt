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
) {
    /** 用 [date]+[startTime] 拼出的排序键，解析失败排最后 */
    val sortKey: Long get() = runCatching {
        val d = java.time.LocalDate.parse(date)
        val t = java.time.LocalTime.parse(if (startTime.isBlank()) "23:59" else startTime)
        java.time.LocalDateTime.of(d, t).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrDefault(Long.MAX_VALUE)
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

/** 一次同步的完整结果 */
data class EduSnapshot(
    val syncedAt: Long = 0L,
    /** 成绩页里的学期标题，如「2026-2027学年第1学期」 */
    val termLabel: String = "",
    val college: String = "",
    val profession: String = "",
    val clazz: String = "",
    val exams: List<Exam> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val practice: List<PracticeCourse> = emptyList(),
    val adjusts: List<AdjustRecord> = emptyList(),
) {
    val isEmpty: Boolean
        get() = exams.isEmpty() && grades.isEmpty() && practice.isEmpty() && adjusts.isEmpty()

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

    private fun encode(s: EduSnapshot): String {
        val o = JSONObject()
        o.put("syncedAt", s.syncedAt)
        o.put("termLabel", s.termLabel)
        o.put("college", s.college)
        o.put("profession", s.profession)
        o.put("clazz", s.clazz)
        o.put("exams", JSONArray().apply {
            s.exams.forEach { e ->
                put(JSONArray().apply {
                    put(e.course); put(e.timeText); put(e.date); put(e.startTime); put(e.endTime)
                    put(e.place); put(e.form); put(e.seat); put(e.campus); put(e.courseNo)
                })
            }
        })
        o.put("grades", JSONArray().apply {
            s.grades.forEach { g ->
                put(JSONArray().apply {
                    put(g.year); put(g.term); put(g.code); put(g.name); put(g.nature)
                    put(g.credit); put(g.score); put(g.gpa?.toString().orEmpty())
                    put(g.makeupScore); put(g.retake); put(g.college); put(g.note)
                })
            }
        })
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
        return o.toString()
    }

    private fun decode(raw: String): EduSnapshot {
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
        val grades = (0 until arr("grades").length()).map { i ->
            val a = arr("grades").getJSONArray(i)
            Grade(
                year = str(a, 0), term = str(a, 1), code = str(a, 2), name = str(a, 3),
                nature = str(a, 4), credit = dbl(a, 5), score = str(a, 6),
                gpa = str(a, 7).toDoubleOrNull(), makeupScore = str(a, 8),
                retake = str(a, 9), college = str(a, 10), note = str(a, 11),
            )
        }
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
        return EduSnapshot(
            syncedAt = o.optLong("syncedAt", 0L),
            termLabel = o.optString("termLabel", ""),
            college = o.optString("college", ""),
            profession = o.optString("profession", ""),
            clazz = o.optString("clazz", ""),
            exams = exams,
            grades = grades,
            practice = practice,
            adjusts = adjusts,
        )
    }
}

/** 教务数据的展示格式化（只做字符串，不碰状态） */
object EduFormat {
    private val WEEK = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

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
