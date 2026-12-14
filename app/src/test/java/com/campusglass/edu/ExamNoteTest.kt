package com.campusglass.edu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 考试备注的纯 JVM 单测。
 *
 * 这里刻意不碰 Context：备注的读写本身走 SharedPreferences，只有编解码是纯函数
 * （见 ExamNoteStore.kt 文件头「为什么编解码不用 org.json」），所以单测只覆盖
 * keyOf 的稳定性 + JSON 往返，不引入 Robolectric。
 */
class ExamNoteTest {

    private fun exam(
        course: String = "高等数学",
        date: String = "2026-01-08",
        start: String = "09:00",
    ) = Exam(
        course = course,
        timeText = date + " " + start + "-11:00",
        date = date,
        startTime = start,
        endTime = "11:00",
        place = "诚智楼A302",
        form = "闭卷",
        seat = "18",
        campus = "旗山",
        courseNo = "",
    )

    @Test
    fun keyOf_sameCourseDateStart_givesSameKey() {
        val a = ExamNoteStore.keyOf(exam())
        val b = ExamNoteStore.keyOf(exam())
        assertEquals(a, b)
        // 课程名前后歪了空格也算同一条（keyOf 里 trim 过），否则同步一次备注就丢了
        assertEquals(a, ExamNoteStore.keyOf(exam(course = "  高等数学  ")))
    }

    @Test
    fun keyOf_oneMinuteLater_isDifferentExam() {
        val a = ExamNoteStore.keyOf(exam(start = "09:00"))
        val b = ExamNoteStore.keyOf(exam(start = "09:01"))
        assertNotEquals(a, b)
        // 日期不同同样算另一条
        assertNotEquals(a, ExamNoteStore.keyOf(exam(date = "2026-01-09")))
    }

    @Test
    fun json_roundTrip_keepsText() {
        val notes = linkedMapOf(
            "高等数学|2026-01-08|09:00" to "带准考证",
            "大学英语|2026-01-10|14:30" to "听力要自备耳机",
            "奇怪|2026-01-11|08:00" to "引号\" 反斜杠\\ 换行\n 制表\t 控制\u0001\u000C",
        )
        val raw = encodeNotes(notes)
        assertTrue(raw.startsWith("{"))
        assertTrue(raw.endsWith("}"))
        // 引号和换行必须被转义，否则落盘的不是合法 JSON
        assertTrue(raw.contains("\\\""))
        assertTrue(raw.contains("\\n"))
        assertEquals(notes, decodeNotes(raw))
    }

    @Test
    fun json_emptyNote_isDropped() {
        val raw = encodeNotes(
            linkedMapOf(
                "有备注|2026-01-08|09:00" to "记着",
                "空备注|2026-01-08|09:00" to "",
                "全空格|2026-01-08|09:00" to "   ",
                "" to "没键不算",
            ),
        )
        assertEquals(linkedMapOf("有备注|2026-01-08|09:00" to "记着"), decodeNotes(raw))
        // 一条有效备注都没有时就是空对象
        assertEquals("{}", encodeNotes(linkedMapOf("空|2026-01-08|09:00" to "")))
    }

    @Test
    fun json_noteIsPreservedVerbatim() {
        // 编解码是「写得进就取得回来」：首尾空白也原样保留。
        // 备注的 trim 由 ExamNoteStore.set() 负责（用户确认保存时才去掉首尾空格），
        // 序列化层再 trim 一次会让「以空格结尾的备注」存进去再读出来就变了样。
        val decoded = decodeNotes(encodeNotes(mapOf("k" to "  背书 ")))
        assertEquals(mapOf("k" to "  背书 "), decoded)
    }

    @Test
    fun json_badInput_decodesToEmptyMap() {
        assertEquals(emptyMap<String, String>(), decodeNotes(""))
        assertEquals(emptyMap<String, String>(), decodeNotes("not json"))
        assertEquals(emptyMap<String, String>(), decodeNotes("{\"a\":"))
        assertEquals(emptyMap<String, String>(), decodeNotes("[]"))
        // 值为空的记录在解码时也剔掉，界面上不会出现一行空备注
        assertEquals(emptyMap<String, String>(), decodeNotes("{\"a\":\"\"}"))
    }
}
