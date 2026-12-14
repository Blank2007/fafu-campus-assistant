package com.campusglass.schedule

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

/** 一门课（同一门课多个时段拆成多条，同名即同一门课） */
data class Course(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val weekday: Int,          // 1=周一 ... 6=周六 7=周日
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: Set<Int>,
)

/**
 * 课程配色（S25）：**同名课程必定同色、不同课程尽量不撞色**。
 *
 * App 内课表与桌面小部件共用这一份逻辑，保证两处颜色一致。
 * 调色板容量 12，课程种类超过 12 时才开始回绕复用。
 *
 * 分配方式：把整份课表里**不同的课程名**排序后依次占位。
 * 按名字（而非首次出现顺序）排序，是为了增删课、切周时已有课程颜色不跳变。
 */
object CourseColors {

    /** 调色板容量（实际色值由各渲染端各自持有：App 用 [Color]，小部件用 Int） */
    const val SIZE = 12

    /**
     * 课程名 → 调色板下标（0..SIZE-1）。
     * 传入的应是**整份课表**（不只是当前显示的某一周），这样切周颜色稳定。
     */
    fun indexMap(courses: List<Course>): Map<String, Int> =
        courses.asSequence()
            .map { it.name }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
            .mapIndexed { i, name -> name to (i % SIZE) }
            .toMap()

    /** 单门课的颜色下标；名字不在映射表里时按名字哈希兜底（保证同色） */
    fun indexOf(map: Map<String, Int>, name: String): Int =
        map[name] ?: Math.floorMod(name.hashCode(), SIZE)
}

/**
 * 节次作息（每天节数 1-24 自定义；逐节时间可改）。
 * 审查修复：T4 条目错位（不再丢条目）、S24 结果缓存、W-7 变更后推送小部件。
 */
object PeriodTable {

    /**
     * 福建农林大学（金山校区 / 金山学院）官方作息，共 12 节。
     * 来源：金山学院官网 https://jsxy.fafu.edu.cn/47/2c/c517a83756/pagem.htm
     *      教务处「作息时间安排表（金山校区）」https://jwc.fafu.edu.cn/_t44/e4/cb/c2012a58571/page.htm
     * 注意：第 2、3 节之间还有一次 09:35-09:55 的课间，所以第 3 节从 09:55 开始，
     * 不是「每节 40 分钟 + 固定 10 分钟」那种理想值（旧版默认值就是自己编的，全错）。
     */
    private val DEFAULT_TIMES = listOf(
        "08:00-08:45", "08:50-09:35", "09:55-10:40", "10:45-11:30", "11:35-12:20",
        "14:00-14:45", "14:50-15:35", "15:50-16:35", "16:40-17:25",
        "18:25-19:10", "19:15-20:00", "20:05-20:50",
    )

    /** v5.8 之前那套错的默认作息（11 节，时间全对不上），只用于识别「用户没改过、要帮他换掉」。 */
    private val LEGACY_DEFAULT_TIMES =
        "08:00-08:45,08:55-09:40,10:00-10:45,10:55-11:40,14:00-14:45," +
            "14:55-15:40,16:00-16:45,16:55-17:40,19:00-19:45,19:55-20:40,20:50-21:35"

    /** 迁移版本号：老用户里存着旧默认作息的，升级后自动换成官方 12 节。 */
    private const val MIGRATION_LEVEL = 1

    const val MAX_PERIODS = 24

    private val TIME_RE = Regex("^\\d{1,2}:\\d{2}-\\d{1,2}:\\d{2}$")

    private fun prefs(c: Context) = c.getSharedPreferences("schedule", Context.MODE_PRIVATE)

    // S24/V4-15：按 prefs 版本缓存解析结果（含课程表）
    @Volatile private var cacheKey = -1
    @Volatile private var cacheList: List<String> = emptyList()
    /** 返回每节 "HH:mm-HH:mm"；条目损坏时按位补 "未设置-未设置"（T4：不再整体错位） */
    fun all(c: Context): List<String> {
        ensureCurrentDefaults(c)
        val p = prefs(c)
        val ver = p.getInt("timesVer", 0)
        synchronized(this) {
            if (ver == cacheKey) return cacheList
        }
        val saved = p.getString("periodTimes", null)
        val list = saved?.split(",")?.map { it.trim() } ?: emptyList()
        val normalized = (0 until MAX_PERIODS).map { i ->
            val e = list.getOrNull(i).orEmpty()
            // V4-27：格式 + 数值范围都合法才算（99:99-99:99 不再放过）
            if (validTimeEntry(e)) e
            else if (i < DEFAULT_TIMES.size && list.isEmpty()) DEFAULT_TIMES[i]
            else "未设置-未设置"
        }
        val result = normalized
        synchronized(this) {
            cacheKey = ver
            cacheList = result
        }
        return result
    }

    /** "HH:mm-HH:mm" 且数值合法（时<24、分<60） */
    fun validTimeEntry(e: String): Boolean {
        if (!TIME_RE.matches(e)) return false
        return e.split("-").all { half ->
            val parts = half.split(":")
            val h = parts[0].toIntOrNull() ?: return false
            val m = parts[1].toIntOrNull() ?: return false
            h in 0..23 && m in 0..59
        }
    }

    fun save(c: Context, times: List<String>) {
        prefs(c).edit()
            .putString("periodTimes", times.take(MAX_PERIODS).joinToString(","))
            .putInt("timesVer", (cacheKey + 1).coerceAtLeast(0))
            .apply()
        runCatching { com.campusglass.widget.TodayWidgetProvider.pushUpdate(c) }   // W-7
    }

    /** 恢复默认作息（T8） */
    fun reset(c: Context) {
        prefs(c).edit()
            .remove("periodTimes")
            .putInt("timesVer", (cacheKey + 1).coerceAtLeast(0))
            .apply()
        runCatching { com.campusglass.widget.TodayWidgetProvider.pushUpdate(c) }
    }

    fun startStr(c: Context, p: Int): String =
        all(c)[(p - 1).coerceIn(0, MAX_PERIODS - 1)].substringBefore("-")

    fun endStr(c: Context, p: Int): String =
        all(c)[(p - 1).coerceIn(0, MAX_PERIODS - 1)].substringAfter("-")

    fun periodsPerDay(c: Context): Int {
        ensureCurrentDefaults(c)
        return prefs(c).getInt("periodsPerDay", DEFAULT_TIMES.size).coerceIn(1, MAX_PERIODS)
    }

    @Volatile private var migrated = false

    /**
     * 老用户手上可能还存着旧版那套错作息（用户从没动过设置）。
     * 升级后第一次读就换成官方 12 节：只有「存的值与旧默认一字不差」才动，
     * 用户自己改过的作息绝不覆盖（那是他的学校/校区可能真的不一样）。
     */
    private fun ensureCurrentDefaults(c: Context) {
        if (migrated) return
        synchronized(this) {
            if (migrated) return
            val p = prefs(c)
            if (p.getInt("timesMigrated", 0) < MIGRATION_LEVEL) {
                val e = p.edit().putInt("timesMigrated", MIGRATION_LEVEL)
                if (p.getString("periodTimes", null)?.trim() == LEGACY_DEFAULT_TIMES) {
                    e.remove("periodTimes")
                    if (p.getInt("periodsPerDay", 0) == LEGACY_DEFAULT_TIMES.split(",").size) {
                        e.putInt("periodsPerDay", DEFAULT_TIMES.size)
                    }
                }
                e.putInt("timesVer", p.getInt("timesVer", 0) + 1)
                e.apply()
            }
            migrated = true
        }
    }

    fun setPeriodsPerDay(c: Context, n: Int) {
        prefs(c).edit().putInt("periodsPerDay", n.coerceIn(1, MAX_PERIODS)).apply()
        runCatching { com.campusglass.widget.TodayWidgetProvider.pushUpdate(c) }   // W-7
    }
}

/**
 * 课表本地存储（周从【周日】起算）。
 * 审查修复：S1 周次上限、S2 学期起始日范围、S11 整表损坏保护、S24 缓存、W-1 weekOf、W-7 推送。
 */
object ScheduleStore {

    private val DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** 学期起始日合理区间（S2） */
    private val TERM_MIN: LocalDate = LocalDate.of(2000, 1, 1)
    private val TERM_MAX: LocalDate = LocalDate.of(2100, 12, 31)

    /** 周次硬上限（S1：防 OOM） */
    const val MAX_WEEK = 60

    private fun prefs(c: Context) = c.getSharedPreferences("schedule", Context.MODE_PRIVATE)

    // V4-15：课程表解析缓存
    @Volatile private var coursesVer = -1
    @Volatile private var coursesCache: List<Course> = emptyList()

    /** S11：整串数据损坏时为 true，禁止写回（防止把空表覆盖掉原数据） */
    @Volatile
    var dataCorrupt = false
        private set

    /** 清除损坏标记并允许重新写入（用户显式重置后调用） */
    fun clearCorrupt(c: Context) {
        dataCorrupt = false
        prefs(c).edit().putString("courses", "[]").apply()
        runCatching { com.campusglass.widget.TodayWidgetProvider.pushUpdate(c) }
    }

    fun loadCourses(c: Context): List<Course> {
        val p = prefs(c)
        val ver = p.getInt("coursesVer", 0)
        synchronized(this) {
            if (ver == coursesVer) return coursesCache      // V4-15：缓存
        }
        val raw = p.getString("courses", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull()
        if (arr == null) {
            // S11：整串损坏——置只读标记，绝不静默清空/写回
            dataCorrupt = true
            p.edit().putString("courses_corrupt_backup", raw).apply()
            return emptyList()
        }
        // S5/SC-5：单条损坏跳过，不影响整表
        val list = (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                Course(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    name = o.getString("name"),
                    teacher = o.optString("teacher"),
                    location = o.optString("location"),
                    weekday = o.getInt("weekday"),
                    startPeriod = o.getInt("start"),
                    endPeriod = o.getInt("end"),
                    weeks = parseWeeks(o.optString("weeks")),
                )
            }.getOrNull()
        }
        // V4-5：合法数组但条条坏字段 → 同样按损坏处理（防静默覆盖）
        if (arr.length() > 0 && list.isEmpty()) {
            dataCorrupt = true
            p.edit().putString("courses_corrupt_backup", raw).apply()
            return emptyList()
        }
        dataCorrupt = false
        synchronized(this) {
            coursesVer = ver
            coursesCache = list
        }
        return list
    }

    /**
     * v5.9.4：给 Compose 用的可观察版本号。
     *
     * 教务同步（学业页 → 同步）会把课表一起写进来，而课表页的 `remember { loadCourses() }`
     * 不会因为 SharedPreferences 变了就失效 —— 同步完切回课表段还是旧数据。
     * 所有写入口（saveCourses / importFromEdu / restoreBackup）都 ++ 它，界面用 remember(rev) 重读。
     */
    val rev = androidx.compose.runtime.mutableIntStateOf(0)

    /** 写回课表；数据损坏保护期间拒绝写入（S11）。返回是否写入成功 */
    fun saveCourses(c: Context, courses: List<Course>): Boolean {
        if (dataCorrupt) return false
        val arr = JSONArray()
        courses.forEach { co ->
            arr.put(
                JSONObject()
                    .put("id", co.id).put("name", co.name).put("teacher", co.teacher)
                    .put("location", co.location).put("weekday", co.weekday)
                    .put("start", co.startPeriod).put("end", co.endPeriod)
                    .put("weeks", compactWeeks(co.weeks))
            )
        }
        prefs(c).edit().putString("courses", arr.toString())
            .putInt("coursesVer", (coursesVer + 1).coerceAtLeast(0))    // V4-15
            .apply()
        rev.intValue++
        runCatching { com.campusglass.widget.TodayWidgetProvider.pushUpdate(c) }
        return true
    }

    /**
     * 教务同步直接写课表（v5.9.4）：整表替换 + 全字段去重。
     *
     * 原来这套逻辑长在课表页的「从教务系统导入课表」按钮里，入口一删就得搬到数据层，
     * 这样同步页和任何未来的调用方拿到的是同一套规则（备份格式与「从备份恢复」一致）。
     *
     * v6.9：替换前不再自动备份 —— 那个备份用户看不见也管不着，恢复时根本不知道回到了
     * 哪一次同步之前。备份改成用户主动点（[backupNow]），入口在同步页右上角。
     *
     * @return 写入的时段数；数据损坏保护生效或写失败返回 -1
     */
    fun importFromEdu(c: Context, imported: List<Course>): Int {
        val distinct = dedupeCourses(imported)
        if (distinct.isEmpty()) return -1
        if (!saveCourses(c, distinct)) return -1
        return distinct.size
    }

    /**
     * 课表去重（v5.9.4）：同一门课出现在多个时段是正常的，指「课程名 + 星期 + 起止节 + 周次」
     * 完全相同的重复行才要合并。教务课表里同一格偶发重复渲染，不去重会多出幽灵格子。
     */
    fun dedupeCourses(courses: List<Course>): List<Course> {
        fun key(co: Course) = co.name + "|" + co.weekday + "|" + co.startPeriod + "|" +
            co.endPeriod + "|" + compactWeeks(co.weeks)
        return courses.distinctBy { key(it) }
    }

    // ---- V4-1：备份可恢复（不再只写不读） ----

    /**
     * v6.9：手动备份课表（用户在同步页点「备份当前课表」才写）。
     *
     * 备份 JSON 与「从备份恢复」解析的格式完全一致；时间一并记下来，
     * 恢复面板才知道自己恢复的是哪一份。备份只在本机，不上传。
     *
     * @return 备份的时段数；课表为空或处于损坏保护期返回 -1
     */
    fun backupNow(c: Context): Int {
        val current = loadCourses(c)
        if (current.isEmpty()) return -1
        val a = JSONArray()
        current.forEach { co ->
            a.put(
                JSONObject()
                    .put("name", co.name).put("teacher", co.teacher).put("location", co.location)
                    .put("weekday", co.weekday).put("start", co.startPeriod).put("end", co.endPeriod)
                    .put("weeks", compactWeeks(co.weeks))
            )
        }
        prefs(c).edit()
            .putString("courses_backup", a.toString())
            .putLong("courses_backup_at", System.currentTimeMillis())
            .apply()
        return current.size
    }

    /** 备份信息：来源、条数、备份时间（v6.9 之前的旧备份没有时间，给 0） */
    data class BackupInfo(val source: String, val count: Int, val at: Long)

    /** 备份信息；无备份返回 null */
    fun backupInfo(c: Context): BackupInfo? {
        val p = prefs(c)
        val manual = p.getString("courses_backup", null)
        val raw = manual ?: p.getString("courses_corrupt_backup", null) ?: return null
        val n = runCatching { JSONArray(raw).length() }.getOrDefault(0)
        // v6.9：「courses_backup」只由 backupNow() 写（用户手动备份）
        val source = if (manual != null) "手动备份" else "数据损坏备份"
        return BackupInfo(source, n, p.getLong("courses_backup_at", 0L))
    }

    /** 从备份恢复课表（覆盖当前；当前课表同时再备份一份，双保险）。返回恢复条数，失败 -1 */
    fun restoreBackup(c: Context): Int {
        val p = prefs(c)
        val raw = p.getString("courses_backup", null)
            ?: p.getString("courses_corrupt_backup", null)
            ?: return -1
        // 先把当前课表转存到损坏备份槽（双保险）
        p.getString("courses", null)?.let { current ->
            if (current != raw) p.edit().putString("courses_corrupt_backup", current).apply()
        }
        dataCorrupt = false
        p.edit().putString("courses", raw)
            .putInt("coursesVer", (coursesVer + 1).coerceAtLeast(0))
            .apply()
        rev.intValue++
        val n = loadCourses(c).size
        runCatching { com.campusglass.widget.TodayWidgetProvider.pushUpdate(c) }
        return n
    }

    /** 周次集合 → 压缩区间（1-16 / 2-5,7-8） */
    fun compactWeeks(weeks: Set<Int>): String {
        val sorted = weeks.sorted()
        val sb = StringBuilder()
        var i = 0
        while (i < sorted.size) {
            var j = i
            while (j + 1 < sorted.size && sorted[j + 1] == sorted[j] + 1) j++
            if (sb.isNotEmpty()) sb.append(",")
            sb.append(if (i == j) "${sorted[i]}" else "${sorted[i]}-${sorted[j]}")
            i = j + 1
        }
        return sb.toString()
    }

    /**
     * 解析周次文本（支持 1-16 / 2-5,7-8 / 单 / 双）。
     * S1：区间上限 MAX_WEEK（b > 60 视为非法，截断并记录）。
     * 返回集合可能为空——调用方需区分"没填"与"解析不出"（S9）。
     */
    fun parseWeeks(raw: String): Set<Int> {
        if (raw.isBlank()) return emptySet()
        val single = raw.contains("单")
        val even = raw.contains("双")
        val base = raw.removeSuffix("周")
        val weeks = mutableSetOf<Int>()
        Regex("\\d+\\s*[-~－—]\\s*\\d+").findAll(base).forEach { m ->
            val parts = m.value.split(Regex("\\s*[-~－—]\\s*"))
            val a = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val bRaw = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val b = bRaw.coerceAtMost(MAX_WEEK)          // S1：上限
            if (a in 1..MAX_WEEK && b >= a) weeks += a..b
        }
        val rest = base.replace(Regex("\\d+\\s*[-~－—]\\s*\\d+"), " ")
        Regex("\\d+").findAll(rest).forEach { m ->
            m.value.toIntOrNull()?.let { if (it in 1..MAX_WEEK) weeks += it }
        }
        return weeks.filter { w ->
            when {
                single && even -> true
                single -> w % 2 == 1
                even -> w % 2 == 0
                else -> true
            }
        }.toSet()
    }

    // ---- 学期与周次 ----

    /** 设置学期起始日（S2：范围 2000-2100，越界拒绝） */
    fun setTermStart(c: Context, d: LocalDate): Boolean {
        if (d.isBefore(TERM_MIN) || d.isAfter(TERM_MAX)) return false
        prefs(c).edit().putString("termStart", d.format(DATE_FMT)).apply()
        runCatching { com.campusglass.widget.TodayWidgetProvider.pushUpdate(c) }   // W-7
        return true
    }

    fun termStart(c: Context): LocalDate {
        val s = prefs(c).getString("termStart", null)
        val d = runCatching { s?.let { LocalDate.parse(it, DATE_FMT) } }.getOrNull()
        return if (d == null || d.isBefore(TERM_MIN) || d.isAfter(TERM_MAX)) {
            LocalDate.of(2026, 8, 30)     // 默认：2026-2027 学年第一周周日
        } else d
    }

    /** 指定日期属于第几周（周日起算）（W-1） */
    fun weekOf(c: Context, date: LocalDate): Int {
        val days = ChronoUnit.DAYS.between(termStart(c), date)
        return (days / 7 + 1).toInt().coerceIn(1, MAX_WEEK)   // S19：上限
    }

    fun currentWeek(c: Context): Int = weekOf(c, LocalDate.now())

    /** 第 w 周的周 x 对应日期（S2：兜底不抛异常） */
    fun dateOf(c: Context, week: Int, weekday: Int): LocalDate = runCatching {
        termStart(c).plusDays(((week - 1) * 7 + (weekday % 7)).toLong())
    }.getOrDefault(termStart(c))

    /** 星期（1=周一 … 7=周日；周日为一周起点）。
     *  ISO 的 dayOfWeek.value 恰好就是 1=周一…7=周日，与本项目约定一致，直接返回 */
    fun weekdayOf(date: LocalDate): Int = date.dayOfWeek.value
}

/**
 * 课表分享码：FAFUSCH1: + Base64(deflate(JSON))。
 * 输入侧安全（SH1-SH8）：长度上限、解压上限、字段语义校验、跳过计数、空课表合法。
 *
 * v5.9.4：课表页的「分享 / 导入」入口已经删掉（用户要求：教务直接连课表一起同步，
 * 不必再手动倒分享码）。编解码本身留着 —— 它同时被内置的备份/恢复链路当作
 * 「课表文本格式」使用，删除会牵连到备份兼容性。
 */
object ScheduleShare {

    private const val PREFIX = "FAFUSCH1:"
    private const val MAX_CODE_LEN = 30_000      // V4-4：与 200 条上限匹配（8000 会自己导不进）
    private const val MAX_INFLATED = 2 * 1024 * 1024
    private const val MAX_COURSES = 200

    /** 导入结果：学期起始日 + 课程 + 跳过条数 */
    data class Imported(val termStart: String, val courses: List<Course>, val skipped: Int)

    /** 生成分享码；课表过大放不下时返回 null（V4-4：自己生成的必须自己导得进） */
    fun encode(courses: List<Course>, termStart: String): String? {
        val arr = JSONArray()
        courses.take(MAX_COURSES).forEach { c ->
            arr.put(
                JSONArray().put(c.name).put(c.teacher).put(c.location)
                    .put(c.weekday).put(c.startPeriod).put(c.endPeriod)
                    .put(ScheduleStore.compactWeeks(c.weeks))
            )
        }
        val json = JSONArray().put(termStart).put(arr).toString()
        val code = PREFIX + android.util.Base64.encodeToString(
            deflate(json.toByteArray(Charsets.UTF_8)),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP,
        )
        return if (code.length > MAX_CODE_LEN) null else code   // V4-4：超限明确失败
    }

    /** 识别并解析分享码；非法返回 null。识别到但空课表 → 合法（S21） */
    fun decode(text: String): Imported? {
        val idx = text.indexOf(PREFIX)
        if (idx < 0) return null
        // V4-9：聊天软件折行/插空格 → 全部剥掉再解码
        var code = text.substring(idx + PREFIX.length).replace(Regex("\\s"), "")
        if (code.isBlank() || code.length > MAX_CODE_LEN) return null        // SH1
        while (code.length % 4 != 0) code += "="                             // SH8：聊天软件吞 padding

        val rawBytes = runCatching {
            android.util.Base64.decode(code, android.util.Base64.URL_SAFE)
        }.getOrNull() ?: return null
        val bodyBytes = inflate(rawBytes) ?: rawBytes
        val body = String(bodyBytes, Charsets.UTF_8)

        return runCatching {
            // 新格式：[termStart, [[name,teacher,loc,weekday,start,end,weeks], ...]]
            runCatching { JSONArray(body) }.getOrNull()?.let { a ->
                if (a.length() >= 2 && a.optJSONArray(1) != null) {
                    val term = sanitizeTerm(a.optString(0))
                    val arrIn = a.getJSONArray(1)
                    val list = mutableListOf<Course>()
                    var skipped = 0
                    for (i in 0 until arrIn.length().coerceAtMost(MAX_COURSES)) {
                        val c = arrIn.optJSONArray(i) ?: run { skipped++; continue }
                        val built = buildCourse(
                            name = c.optString(0), teacher = c.optString(1), location = c.optString(2),
                            weekday = c.optInt(3, -1), start = c.optInt(4, -1), end = c.optInt(5, -1),
                            weeksRaw = c.optString(6),
                        ) ?: run { skipped++; continue }
                        list += built
                    }
                    return Imported(term, list, skipped)      // 空课表合法（S21）
                }
                null
            } ?: run {
                // 旧格式兼容：{"termStart":..,"courses":[{..}]}
                val o = JSONObject(body)
                val arrIn = o.optJSONArray("courses") ?: JSONArray()
                val list = mutableListOf<Course>()
                var skipped = 0
                for (i in 0 until arrIn.length().coerceAtMost(MAX_COURSES)) {
                    val c = arrIn.optJSONObject(i) ?: run { skipped++; continue }   // E7 同源防护
                    val built = buildCourse(
                        name = c.optString("name"), teacher = c.optString("teacher"),
                        location = c.optString("location"),
                        weekday = c.optInt("weekday", -1), start = c.optInt("start", -1),
                        end = c.optInt("end", -1), weeksRaw = c.optString("weeks"),
                    ) ?: run { skipped++; continue }
                    list += built
                }
                Imported(sanitizeTerm(o.optString("termStart")), list, skipped)
            }
        }.getOrNull()
    }

    /** S4：字段语义校验；非法返回 null（计入 skipped） */
    private fun buildCourse(
        name: String, teacher: String, location: String,
        weekday: Int, start: Int, end: Int, weeksRaw: String,
    ): Course? {
        if (name.isBlank() || name.length > 30) return null
        if (weekday !in 1..7) return null
        val maxP = PeriodTable.MAX_PERIODS
        if (start !in 1..maxP) return null
        val end2 = end.coerceIn(start, maxP)
        val weeks = ScheduleStore.parseWeeks(weeksRaw)
        if (weeks.isEmpty()) return null                    // 空周次 = 非法（S4）
        return Course(
            name = name.trim(), teacher = teacher.trim().take(20),
            location = location.trim().take(20),
            weekday = weekday, startPeriod = start, endPeriod = end2, weeks = weeks,
        )
    }

    private fun sanitizeTerm(s: String): String {
        val d = runCatching { LocalDate.parse(s) }.getOrNull() ?: return ""
        return if (d.year in 2000..2100) d.toString() else ""   // S2/SH3
    }

    private fun deflate(bytes: ByteArray): ByteArray = runCatching {
        val d = java.util.zip.Deflater(java.util.zip.Deflater.BEST_COMPRESSION)
        d.setInput(bytes); d.finish()
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        out.toByteArray()
    }.getOrDefault(bytes)

    /** SH1/S3：输出上限 + finally inf.end()（防 deflate 炸弹） */
    private fun inflate(bytes: ByteArray): ByteArray? {
        var inf: java.util.zip.Inflater? = null
        return try {
            inf = java.util.zip.Inflater()
            inf.setInput(bytes)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_INFLATED) return null      // 超限中止
            }
            out.toByteArray().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { inf?.end() }
        }
    }
}
