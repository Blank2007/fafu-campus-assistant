package com.campusglass.edu

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * 用户自己加的考试（v6.6.1）。
 *
 * 为什么要有：教务只排期末考试，四六级、计算机等级、教资这类考试教务系统里根本不显示，
 * 但学生一样要记时间地点。所以考试段里允许手动加一条，存本机、跟着同步的快照并存。
 *
 * 为什么不塞进 [EduSnapshot]：快照每次同步都会被整份覆盖，自建数据会被冲掉。
 */
data class CustomExam(
    val id: Long,
    /** 考试名称，如「大学英语四级」 */
    val course: String,
    /** yyyy-MM-dd */
    val date: String,
    /** HH:mm，允许空 */
    val start: String,
    val end: String,
    val place: String,
    /** 备注，如「带准考证和身份证」 */
    val note: String,
) {
    /** 转成教务那套 [Exam]，这样列表、首页卡片、倒计时全部复用同一套渲染与排序 */
    fun toExam(): Exam = Exam(
        course = course,
        timeText = listOf(date, if (start.isBlank()) "" else start + "-" + end)
            .filter { it.isNotBlank() }
            .joinToString(" "),
        date = date,
        startTime = start,
        endTime = end,
        place = place,
        form = "",
        seat = "",
        campus = "",
        courseNo = COURSE_NO_PREFIX + id,
        note = note,
    )

    companion object {
        /** 自建考试在 [Exam.courseNo] 上的标记，UI 靠它显示「自建」并给编辑入口 */
        const val COURSE_NO_PREFIX = "custom:"
    }
}

/** [Exam] 是不是自建的那条 */
val Exam.isCustom: Boolean get() = courseNo.startsWith(CustomExam.COURSE_NO_PREFIX)

/**
 * 自建考试的持久化（SharedPreferences + org.json，和 [EduStore] 同一风格，不引序列化库）。
 *
 * [version] 跟 [EduStore.version] 一样：Compose 的 remember 不会因为别处写盘而失效，
 * 页面观察版本号才能在「加完一条考试」后立刻刷新。
 */
object CustomExamStore {

    private const val PREFS = "edu_custom"
    private const val KEY = "exams_v1"

    val version = mutableIntStateOf(0)

    fun load(context: Context): List<CustomExam> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val course = o.optString("course").trim()
                if (course.isEmpty()) return@mapNotNull null
                CustomExam(
                    id = o.optLong("id"),
                    course = course,
                    date = o.optString("date"),
                    start = o.optString("start"),
                    end = o.optString("end"),
                    place = o.optString("place"),
                    note = o.optString("note"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, list: List<CustomExam>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("course", e.course)
                    put("date", e.date)
                    put("start", e.start)
                    put("end", e.end)
                    put("place", e.place)
                    put("note", e.note)
                }
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, arr.toString())
            .apply()
        version.intValue++
    }

    /** 新增一条（id 为 0 时自动分配），返回写盘后的列表 */
    fun upsert(context: Context, e: CustomExam): List<CustomExam> {
        val now = System.currentTimeMillis()
        val list = load(context).toMutableList()
        val id = if (e.id > 0L) e.id else now
        val merged = e.copy(id = id)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = merged else list.add(merged)
        save(context, list)
        return list
    }

    fun remove(context: Context, id: Long) {
        save(context, load(context).filterNot { it.id == id })
    }
}

/**
 * 把「教务同步来的考试」和「自建考试」合成一份，供学业页与首页卡片共用。
 *
 * 合并规则：同一门课同一天同一时刻的，以教务的为准（自建那条视为重复，不重复显示）。
 */
object ExamFeed {

    private fun mergedExams(context: Context, snapshot: EduSnapshot?): List<Exam> {
        val synced = snapshot?.exams ?: emptyList()
        val syncedKeys = synced.map { it.course.trim() + "|" + it.date + "|" + it.startTime }.toSet()
        val custom = CustomExamStore.load(context).map { it.toExam() }.filter {
            (it.course.trim() + "|" + it.date + "|" + it.startTime) !in syncedKeys
        }
        // 教务的考试表没有备注列：备注单独存在 [ExamNoteStore]（键 = 上面那个去重键），
        // 在这里统一回填一次，列表/详情/首页就不用各自再查一遍。自建考试的备注自带来。
        if (synced.isEmpty()) return custom
        val notes = ExamNoteStore.load(context)
        if (notes.isEmpty()) return synced + custom
        val syncedWithNote = synced.map { e ->
            notes[ExamNoteStore.keyOf(e)]?.let { e.copy(note = it) } ?: e
        }
        return syncedWithNote + custom
    }

    /** 还没到的考试，按时间升序 */
    fun upcoming(context: Context, snapshot: EduSnapshot?, now: Long = System.currentTimeMillis()): List<Exam> =
        mergedExams(context, snapshot)
            .filter { it.sortKey != Long.MAX_VALUE && it.sortKey >= now }
            .sortedBy { it.sortKey }

    /** 已结束（或时间填不对）的考试，按时间降序 */
    fun past(context: Context, snapshot: EduSnapshot?, now: Long = System.currentTimeMillis()): List<Exam> =
        mergedExams(context, snapshot)
            .filter { it.sortKey == Long.MAX_VALUE || it.sortKey < now }
            .sortedByDescending { it.sortKey }

    /** 自建考试条数（chips 上要把它们算进「考试 N」） */
    fun customCount(context: Context): Int = CustomExamStore.load(context).size
}
