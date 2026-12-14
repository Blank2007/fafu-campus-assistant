package com.campusglass.edu

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

/**
 * 考试备注的持久化。
 *
 * 为什么要单独存：教务的考试表（xskscx.aspx，8 列）根本没有备注列，备注只能是本机数据；
 * 而 [EduSnapshot] 每次同步都会被整份覆盖，塞进去必然被冲掉 —— 所以按考试单独存一张键值表。
 *
 * 为什么 key 用「课程名|日期|开始时间」：教务每次同步的行序都可能变，下标靠不住；
 * 这个键跟 [ExamFeed] 的去重键同一个口径，同步后仍然对得上同一条考试。
 *
 * 为什么编解码不用 org.json：本地 JVM 单测里的 org.json 是 Android 的空桩实现
 * （一调用就抛 not mocked），备注的读写就没法在单测里验；备注表是最扁的一种 JSON
 * （只有 String→String），自带一个只认这一种形状的最小实现即可，落盘仍是标准 JSON。
 */
object ExamNoteStore {

    private const val PREFS = "edu_exam_notes"
    private const val KEY = "notes_v1"

    /** 跟 [CustomExamStore.version] 一样：页面 observe 它，改完备注才能立刻重组 */
    val version = mutableIntStateOf(0)

    /** 一条备注的键：课程名 + 日期 + 开始时间（与 [ExamFeed] 的去重键同口径） */
    fun keyOf(e: Exam): String = e.course.trim() + "|" + e.date + "|" + e.startTime

    fun load(context: Context): Map<String, String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "")
        return decodeNotes(raw.orEmpty())
    }

    fun noteOf(context: Context, e: Exam): String = load(context)[keyOf(e)].orEmpty()

    /** 写一条备注；空备注等于删除（没有备注就不占地方，列表也不会多一行空文本） */
    fun set(context: Context, e: Exam, note: String) {
        val notes = load(context).toMutableMap()
        val key = keyOf(e)
        val text = note.trim()
        if (text.isEmpty()) notes.remove(key) else notes[key] = text
        save(context, notes)
    }

    fun remove(context: Context, e: Exam) {
        val notes = load(context).toMutableMap()
        if (notes.remove(keyOf(e)) != null) save(context, notes)
    }

    private fun save(context: Context, notes: Map<String, String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, encodeNotes(notes))
            .apply()
        version.intValue++
    }
}

// ---------------- 备注表 ⇄ JSON（纯 JVM，单测直接覆盖，见文件头的说明） ----------------

/**
 * Map → JSON 对象字符串，只做「扁平对象、值全是字符串」这一种形状。
 *
 * 空键/空白备注不落盘：没有备注就不该有这条记录。
 *
 * v6.9：有内容的备注原样写，不做 trim —— 序列化的职责是「写得进就取得回来」，
 * 备注首尾的空格/换行由写入方（[ExamNoteStore.set]）决定要不要去掉。
 * 原来这里对 value 调了 trim，导致「以空格结尾的备注」存进去再读出来就变了样。
 */
internal fun encodeNotes(notes: Map<String, String>): String {
    val sb = StringBuilder("{")
    var first = true
    notes.forEach { (key, value) ->
        if (key.isNotEmpty() && value.isNotBlank()) {
            if (!first) sb.append(',')
            first = false
            sb.appendQuoted(key)
            sb.append(':')
            sb.appendQuoted(value)
        }
    }
    return sb.append('}').toString()
}

/** JSON 对象字符串 → Map；不认识的形状（被手改坏、版本对不上）一律当空表，别让页面崩 */
internal fun decodeNotes(raw: String): Map<String, String> =
    runCatching { NotesJsonReader(raw).parse() }.getOrDefault(emptyMap())

private const val HEX = "0123456789abcdef"

/** 按 JSON 规则把一个字符串写成带引号的字面量 */
private fun StringBuilder.appendQuoted(raw: String) {
    append('"')
    for (c in raw) {
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            else -> if (c < ' ') {
                // 其余控制字符在 JSON 里必须转成 \u00XX
                append("\\u")
                val code = c.code
                append(HEX[(code shr 12) and 0xF])
                append(HEX[(code shr 8) and 0xF])
                append(HEX[(code shr 4) and 0xF])
                append(HEX[code and 0xF])
            } else {
                append(c)
            }
        }
    }
    append('"')
}

/** 只认 [encodeNotes] 产出的那种形状；格式不认就抛，由 [decodeNotes] 兜底成空表 */
private class NotesJsonReader(private val raw: String) {

    private var i = 0

    fun parse(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        skipWs()
        expect('{')
        skipWs()
        if (peek() == '}') {
            i++
            return out
        }
        while (true) {
            skipWs()
            val key = readString()
            skipWs()
            expect(':')
            skipWs()
            val value = readString()
            if (key.isNotEmpty() && value.isNotEmpty()) out[key] = value
            skipWs()
            when (peek()) {
                ',' -> i++
                '}' -> {
                    i++
                    return out
                }
                else -> fail()
            }
        }
    }

    private fun skipWs() {
        while (i < raw.length && raw[i].isWhitespace()) i++
    }

    private fun peek(): Char {
        if (i >= raw.length) fail()
        return raw[i]
    }

    private fun expect(c: Char) {
        if (peek() != c) fail()
        i++
    }

    private fun fail(): Nothing = throw IllegalArgumentException("unexpected exam-notes json")

    private fun readString(): String {
        expect('"')
        val sb = StringBuilder()
        while (true) {
            if (i >= raw.length) fail()
            when (val c = raw[i++]) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (i >= raw.length) fail()
                    when (val e = raw[i++]) {
                        '"', '\\', '/' -> sb.append(e)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 > raw.length) fail()
                            val code = raw.substring(i, i + 4).toIntOrNull(16) ?: fail()
                            i += 4
                            sb.append(code.toChar())
                        }
                        else -> fail()
                    }
                }
                else -> sb.append(c)
            }
        }
    }
}
