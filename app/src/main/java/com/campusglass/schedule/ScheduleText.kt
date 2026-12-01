package com.campusglass.schedule

import kotlin.math.roundToInt

/**
 * 课表格子排版的换算（v6.6 从 ScheduleScreen 抽出的纯函数，便于单测）。
 *
 * 背景：以前格内字号是三档（0.85×/1×/1.2× 的 labelSmall=11sp），并且课名 maxLines=2、
 * 地点/教师 maxLines=1 且没有 overflow —— 长课名直接被裁掉半个字，用户看不到完整信息。
 * 现在改成「用户自己给一个 sp 值 + 格子内自动缩字」：
 * 行高由字号派生，每格能放几行由格子高度和字号算出来，缩字下限 [SHRINK_SP]。
 */
object ScheduleText {

    /** 用户可选字号的上下限（设置页滑杆范围） */
    const val MIN_SP = 8f
    const val MAX_SP = 16f

    /** 默认字号：比旧的「中」11sp 小一号 */
    const val DEFAULT_SP = 10f

    /** 格子内自动缩字的下限：再小就真看不清了，宁可省略号 */
    const val SHRINK_SP = 6f

    /** 一格的最小/最大高度（dp）：单节课格子不能矮到放不下一行字，也不能高到一屏放不下几节 */
    const val MIN_ROW_DP = 60
    const val MAX_ROW_DP = 110

    /** 课表格子的上下 padding 之和（CourseBlock 里 4dp + 4dp） */
    const val CELL_PADDING_DP = 8

    /** 字号夹取 + 按 0.5 步进取整 */
    fun normalizeSp(sp: Float): Float =
        (kotlin.math.round(sp * 2f) / 2f).coerceIn(MIN_SP, MAX_SP)

    /** 单节课行高：字号 × 7，夹在 [MIN_ROW_DP]~[MAX_ROW_DP]（10sp→70dp，16sp→110dp，8sp→60dp） */
    fun rowHeightDp(fontSp: Float): Int =
        (normalizeSp(fontSp) * 7f).roundToInt().coerceIn(MIN_ROW_DP, MAX_ROW_DP)

    /** 行高（dp）：1.22 倍字号，保证中文不挤在一起 */
    fun lineHeightDp(fontSp: Float): Int =
        (fontSp * 1.22f).roundToInt().coerceAtLeast(7)

    /** 副行（地点/教师）字号：主字号的 0.92 倍 */
    fun subSp(fontSp: Float): Float = fontSp * 0.92f

    /**
     * 课名最多排几行。
     *
     * @param blockHeightDp 整个格子的高度（= 跨节数 × 行高 - 4dp）
     * @param fontSp 用户设定的字号
     * @param withSub 是否还要在课名下面放「地点 + 教师」两行
     */
    fun nameMaxLines(blockHeightDp: Int, fontSp: Float, withSub: Boolean): Int {
        val inner = (blockHeightDp - CELL_PADDING_DP).coerceAtLeast(8)
        val lineH = lineHeightDp(fontSp)
        // 副行两行 + 行间距 2dp
        val subH = if (withSub) lineHeightDp(subSp(fontSp)) * 2 + 2 else 0
        val budget = (inner - subH).coerceAtLeast(lineH)
        return (budget / lineH).coerceIn(1, 8)
    }

    /**
     * 地点那一行最多能放几行（1~2）。
     *
     * v6.6 之前地点写死 maxLines = 1，像「网络课程（在线）」这种较长的地点在窄格里
     * 会被截成「网络课程（在…」。
     *
     * ⚠️ 这里**不能**拿 nameMaxLines 的结果去扣空间：那个上限是按格子高度算的理论行数
     * （高格子里会给到 8 行），实际课名只有两三行，扣完就只剩 1 行给地点了。
     * 所以按「课名最少 2 行 + 地点 2 行 + 教师 1 行」这个下限来判断格子够不够高。
     */
    fun subMaxLines(blockHeightDp: Int, fontSp: Float, withSub: Boolean): Int {
        if (!withSub) return 1
        val inner = (blockHeightDp - CELL_PADDING_DP).coerceAtLeast(8)
        val need = 2 * lineHeightDp(fontSp) + 3 * lineHeightDp(subSp(fontSp)) + 2
        return if (inner >= need) 2 else 1
    }

    /** 左侧节次时间的小字字号（跟着主字号走，比副行更小一点） */
    fun timeSp(fontSp: Float): Float = (fontSp * 0.8f).coerceIn(7f, 11f)
}
