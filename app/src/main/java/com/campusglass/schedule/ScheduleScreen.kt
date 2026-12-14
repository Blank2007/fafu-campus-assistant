package com.campusglass.schedule

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.campusglass.ui.motion.bottomBarPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.campusglass.ui.motion.motionSpec
import androidx.compose.ui.unit.sp
import com.campusglass.ui.theme.ThemePrefs
import com.campusglass.ui.glass.AcrylicCard
import com.campusglass.ui.widgets.WidgetPromoBar
import com.campusglass.widget.WidgetPin
import kotlinx.coroutines.launch
import java.time.LocalDate

// ======================= 常量 =======================

private val PALETTE = listOf(
    Color(0xFF8FA8FF), Color(0xFFFFBC6B), Color(0xFF6FDFC0), Color(0xFFFF9DB0),
    Color(0xFFC4A0FF), Color(0xFFFFD966), Color(0xFF72D4F0), Color(0xFFAEDD6E),
    Color(0xFFFFAE82), Color(0xFF8FE0D8), Color(0xFFF08FB4), Color(0xFFB3BEFF),
)

private fun dayLabel(wd: Int) = "周" + "一二三四五六日"[wd - 1]

private val DAY_ORDER = listOf(7, 1, 2, 3, 4, 5, 6)

/**
 * 课程名 → 颜色下标（S25）。配色规则见 [CourseColors]：
 * 同名必定同色、不同课程尽量不撞色（先各占一个槽位，超过 12 门才回绕）。
 * 传整份课表，保证切周/增删课颜色稳定。
 */
private fun courseColorIndex(courses: List<Course>): Map<String, Int> =
    CourseColors.indexMap(courses)

/** v6.6：行高由用户设定的字号派生（字号 × 7，夹在 60~110dp），换算见 [ScheduleText] */
private fun rowHeightDp(): Int = ScheduleText.rowHeightDp(ThemePrefs.scheduleFontSp.value)

private data class Slot(val weekday: Int, val start: Int, val end: Int)

/**
 * v6.9：课表左右滑动换周。
 *
 * 跟手指走：拖动时整张表跟着位移。到头（第 1 周继续往右 / 最后一周继续往左）按 0.25 阻尼
 * 再走一点，让手指摸得到边界而不是突然冻住；松手后位移超过 64dp 或甩得够快（600dp/s）才真换周。
 *
 * v6.7.7：改成「相邻周同时在场的传送带」，修掉换周中间空一页。
 * 旧做法是先把旧表整张滑出屏幕、再换数据、再把新表从另一侧滑进来 —— 两段动画之间有
 * 一瞬间屏幕上既没有旧表也没有新表（旧表已经出界、新表还没进来），看起来就是「空一页」。
 * 现在把上一周 / 本周 / 下一周三张表按 -w / 0 / +w 排好、一起平移：
 * 旧表往左走的同时新表已经从右边顶进来，任何一帧都有内容，画面连续。
 * 落位时用 Snapshot.withMutableSnapshot 把「换周」和「位移归零」一次写完，
 * 避免先归零再换周时闪回旧表一帧。
 */
@Composable
private fun SwipeWeeks(
    week: Int,
    maxWeek: Int,
    onWeekChange: (Int) -> Unit,
    content: @Composable (Int) -> Unit,
) {
    val m = motionSpec()
    // 位移用普通状态存：拖动事件一帧可能来好几次，走 Animatable 会有一帧延迟、手指和表对不齐。
    // 松手后手动跑 animate() 把值写回同一个状态，拖动与回弹共用一套渲染，切换时不会跳。
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val changeThreshold = with(density) { 64.dp.toPx() }
    val flingThreshold = with(density) { 600.dp.toPx() }
    val settleMs = m.quick.durationMillis.coerceAtMost(180)

    val dragState = rememberDraggableState { delta ->
        if (busy || width == 0) return@rememberDraggableState
        val atEdge = (week == 1 && delta > 0f) || (week == maxWeek && delta < 0f)
        val step = if (atEdge) delta * 0.25f else delta
        offset = (offset + step).coerceIn(-width.toFloat(), width.toFloat())
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { width = it.width }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStopped = { velocity ->
                    if (width == 0) return@draggable
                    val from = offset
                    val goNext = week < maxWeek && (from < -changeThreshold || velocity < -flingThreshold)
                    val goPrev = week > 1 && (from > changeThreshold || velocity > flingThreshold)
                    val target = when {
                        goNext -> week + 1
                        goPrev -> week - 1
                        else -> week
                    }
                    val dest = when {
                        goNext -> -width.toFloat()
                        goPrev -> width.toFloat()
                        else -> 0f
                    }
                    busy = true
                    scope.launch {
                        try {
                            when {
                                // 「减少动效」：不整张平移，直接换（换周本身是功能，不是装饰）
                                m.reduceMotion -> {
                                    Snapshot.withMutableSnapshot {
                                        offset = 0f
                                        if (target != week) onWeekChange(target)
                                    }
                                }
                                else -> {
                                    // 时长按「还剩多少路」算：手指已经拖过大半屏时不该再等满一拍
                                    val remain = kotlin.math.abs(dest - from) / width.toFloat()
                                    val spec: AnimationSpec<Float> =
                                        tween((settleMs * remain).toInt().coerceIn(80, settleMs))
                                    animate(from, dest, animationSpec = spec) { v, _ ->
                                        offset = v
                                    }
                                    if (target != week) {
                                        // 换周 + 归零必须同一帧落：分开写会先闪回旧表一帧
                                        Snapshot.withMutableSnapshot {
                                            onWeekChange(target)
                                            offset = 0f
                                        }
                                    }
                                }
                            }
                        } finally {
                            busy = false
                        }
                    }
                },
            ),
    ) {
        val w = width.toFloat()
        // 相邻周先画（在下面），本周最后画（在最上层），拖动时只露出边缘，不会互相盖住。
        if (week > 1) {
            Box(Modifier.graphicsLayer { translationX = offset - w }) { content(week - 1) }
        }
        if (week < maxWeek) {
            Box(Modifier.graphicsLayer { translationX = offset + w }) { content(week + 1) }
        }
        Box(Modifier.graphicsLayer { translationX = offset }) { content(week) }
    }
}

// ======================= 主界面 =======================

/** 课表 v4：跨节占格 · 冲突分栏 · 可编辑（审查 S1-S24 全量修复）。
 * v5.9.4：分享码与教务导入入口撤掉 —— 教务同步会连课表一起写进来。
 * v6.9（发布为 v6.7.5）：课表页那条「从备份恢复」条幅也撤了，备份/恢复统一在「同步教务数据」页右上角。 */
@Composable
fun ScheduleScreen() {
    val context = LocalContext.current
    // v5.9.4：教务同步在学业页把课表整表写掉，靠 ScheduleStore.rev 通知本页重读
    //（remember 不会因为 SharedPreferences 变了就失效，同步完切回来还是旧数据）
    val storeRev = ScheduleStore.rev.intValue
    var courses by remember(storeRev) { mutableStateOf(ScheduleStore.loadCourses(context)) }
    var week by rememberSaveable { mutableIntStateOf(ScheduleStore.currentWeek(context)) }   // S17
    var showAdd by rememberSaveable { mutableStateOf(false) }
    // v6.6：小部件引导卡，用户点「以后再说」后就不再出现
    var promoDismissed by rememberSaveable { mutableStateOf(WidgetPin.isPromoDismissed(context)) }
    var detailId by rememberSaveable { mutableStateOf("") }        // S17：存 id 不存对象
    var editId by rememberSaveable { mutableStateOf("") }
    var pendingDeleteAllId by rememberSaveable { mutableStateOf("") }
    val detail = courses.firstOrNull { it.id == detailId }
    val editTarget = courses.firstOrNull { it.id == editId }
    val pendingDeleteAll = courses.firstOrNull { it.id == pendingDeleteAllId }

    fun reload() { courses = ScheduleStore.loadCourses(context) }

    // v6.9：左右滑动换周与周次芯片共用同一份周数推导
    // V4-12：按学期推导（未来无课周也可点，能看到假期横幅）
    val currentWeek = ScheduleStore.currentWeek(context)
    val maxWeek = maxOf(week, currentWeek + 8, courses.flatMap { it.weeks }.maxOrNull() ?: 1, 20)
        .coerceAtMost(ScheduleStore.MAX_WEEK)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp,
                        bottom = bottomBarPadding,
                    ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 标题栏由外层（学业页）提供，这里不再画「课表」大标题
            // ---- 警示横幅（S10/S11/S22） ----
            if (ScheduleStore.dataCorrupt) {
                item {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "⚠️ 课表数据已损坏，为保护原数据已停止写入（原始内容已备份）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    ScheduleStore.clearCorrupt(context)
                                    reload()
                                    Toast.makeText(context, "已重置为空课表（备份仍保留在本机）", Toast.LENGTH_SHORT).show()
                                }) { Text("重置课表") }
                            }
                        }
                    }
                }
            }

            val periodsNow = PeriodTable.periodsPerDay(context)
            val hiddenByPeriod = courses.filter { it.startPeriod > periodsNow }.size
            val weekendHidden = if (!ThemePrefs.showWeekend.value)
                courses.count { it.weekday == 7 || it.weekday == 6 } else 0

            if (hiddenByPeriod > 0) {
                item {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "⚠️ 有 $hiddenByPeriod 个时段超出当前每天节数（${periodsNow} 节）未显示",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                Toast.makeText(context, "请到 设置 → 节次与学期设置 调大每天节数", Toast.LENGTH_LONG).show()
                            }) { Text("去调整") }
                        }
                    }
                }
            }
            if (weekendHidden > 0) {
                item {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "📅 周末还有 $weekendHidden 门课，当前已隐藏",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { ThemePrefs.setShowWeekend(context, true) }) { Text("显示周末") }
                        }
                    }
                }
            }

            item {
                Text(
                    "第${week}周" +
                        if (week == ScheduleStore.currentWeek(context)) "（当前周）" else "（当前为第${ScheduleStore.currentWeek(context)}周）" +
                        "（周日起算）· 点周次切换 · 点课程可编辑/删除",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
            }
            // v6.6：原来这里只有一行灰字提示，用户根本不知道能放小部件。
            // 现在是一条紧凑的单行提示：一键唤起系统「添加到桌面」确认框；关掉后不再出现。
            if (!promoDismissed) {
                item {
                    WidgetPromoBar(
                        title = "把课表放到桌面",
                        helpTitle = "添加桌面小部件",
                        helpText = "1. 回到桌面，长按空白处（部分系统是双指捏合）\n" +
                            "2. 点「小部件 / 小组件」\n" +
                            "3. 找到「农小助」，把「今日课表」拖到桌面\n\n" +
                            "· 部分系统支持把小部件边缘拖大，拉伸后一屏能多显示几节课\n" +
                            "· 部分系统上要长按小部件才能强制刷新课表\n" +
                            "· 取件身份码也有小部件：日常 → 取件",
                        // v6.6.2：直接返回结果，失败时由 WidgetPromoBar 弹手动添加步骤
                        onAdd = { WidgetPin.request(context, WidgetPin.KIND_TODAY) },
                        onClose = {
                            WidgetPin.dismissPromo(context, WidgetPin.KIND_TODAY)
                            promoDismissed = true
                        },
                    )
                }
            }

            // ---- 周次芯片（选中周精确居中；当前周标注；S19 范围动态） ----
            item {
                val curWeek = currentWeek
                val chipState = rememberLazyListState()
                // V4-6：选中周【居中】（不是顶到最左/最右）
                LaunchedEffect(week, maxWeek) {
                    chipState.scrollToItem((week - 1).coerceAtLeast(0))
                    val info = chipState.layoutInfo
                    val vp = info.viewportEndOffset - info.viewportStartOffset
                    val item = info.visibleItemsInfo.find { it.index == week - 1 }
                    if (vp > 0 && item != null) {
                        val delta = (item.offset + item.size / 2f) - vp / 2f
                        chipState.scrollBy(delta)          // 正=内容前滚(项左移)，负=后滚(项右移)
                    }
                }
                LazyRow(state = chipState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items((1..maxWeek).toList()) { w ->
                        FilterChip(
                            selected = week == w,
                            onClick = { week = w },
                            label = { Text(if (w == curWeek) "第${w}周·当前" else "第${w}周") },
                        )
                    }
                }
            }

            item { HolidayBanner(week) }
            // v6.9：左右滑动换周（[SwipeWeeks]）。位移由手势/回弹负责，
            // 所以这里只留一层很淡的交叉淡入 —— 再做上浮/下滑会和手指拖出来的位移打架。
            item {
                // v6.7.6：换周只有位移，没有淡入淡出。滑出/滑入由 [SwipeWeeks] 负责，
                // 这里不能再用 AnimatedContent 包一层 —— 透明度渐变会和手指拖出来的位移叠在一起。
                // 点周次芯片切换同理：直接换表，不做转场动画。
                SwipeWeeks(week = week, maxWeek = maxWeek, onWeekChange = { week = it }) { w ->
                    Timetable(courses, w) { detailId = it.id }
                }
            }
        }

        Column(
            // v5.9.4：底栏改成常驻的悬浮玻璃条后，FAB 原来贴着屏幕底边会被它整块盖住。
            // v6.2：留白不再写死 96dp，改用 bottomBarPadding（底栏实测高度 + 呼吸位），
            // 三键导航 / 手势条 / 大字号机型都自动对得上。
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = bottomBarPadding),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // V4-6：查看其他周时，可一键回到当前周
            val curWeekNow = ScheduleStore.currentWeek(context)
            val m = motionSpec()
            // 出现/消失都做缩放+淡入淡出，避免 FAB 凭空闪现（点后面容易被吓一跳）；
            // 时长统一走动效令牌，跟着设置里的「动画速度」走。「减少动效」时只淡入淡出，不缩放。
            AnimatedVisibility(
                visible = week != curWeekNow,
                enter = if (m.reduceMotion) fadeIn(m.quick) else fadeIn(m.quick) + scaleIn(m.fluid, initialScale = 0.85f),
                exit = if (m.reduceMotion) fadeOut(m.quick) else fadeOut(m.quick) + scaleOut(m.quick, targetScale = 0.85f),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { week = curWeekNow },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    text = { Text("回到当前周") },
                )
            }
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("添加课程") },
            )
        }
    }

    // ---- 详情（S13/S23） ----
    detail?.let { c ->
        AlertDialog(
            onDismissRequest = { detailId = "" },
            title = { Text(c.name) },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),      // S13
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("老师：${c.teacher.ifBlank { "—" }}", color = MaterialTheme.colorScheme.onSurface)
                    Text("地点：${c.location.ifBlank { "—" }}", color = MaterialTheme.colorScheme.onSurface)
                    val span = (c.endPeriod - c.startPeriod + 1).coerceAtLeast(1)          // S13
                    Text("时间：${dayLabel(c.weekday)} 第${c.startPeriod}-${c.endPeriod}节（占${span}格）",
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("周次：" + ScheduleStore.compactWeeks(c.weeks) + " 周",              // S13 压缩
                        color = MaterialTheme.colorScheme.onSurface)
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { editId = c.id; detailId = "" }) { Text("✏️ 编辑") }
                        TextButton(onClick = {
                            val next = courses - c
                            if (ScheduleStore.saveCourses(context, next)) {
                                Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "数据已损坏，删除未生效（已保护原数据）", Toast.LENGTH_LONG).show()
                            }
                            detailId = ""
                            reload()          // V4-21：以盘上数据为准
                        }) { Text("删除该时段") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            pendingDeleteAllId = c.id                                     // S6/SC-6
                            detailId = ""
                        }) { Text("删除同名全部") }
                        TextButton(onClick = { detailId = "" }) { Text("关闭") }
                    }
                }
            },
        )
    }

    // ---- 删除同名确认 ----
    pendingDeleteAll?.let { c ->
        AlertDialog(
            onDismissRequest = { pendingDeleteAllId = "" },
            title = { Text("删除同名课程？") },
            text = {
                Text("将删除「${c.name}」的全部时段（同名课程会一起删）。确定吗？",
                    color = MaterialTheme.colorScheme.onSurface)
            },
            confirmButton = {
                TextButton(onClick = {
                    val next = courses.filterNot { it.name == c.name }
                    if (ScheduleStore.saveCourses(context, next)) {
                        Toast.makeText(context, "已删除同名课程", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "数据已损坏，删除未生效（已保护原数据）", Toast.LENGTH_LONG).show()
                    }
                    pendingDeleteAllId = ""
                    reload()          // V4-21
                }) { Text("确定删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteAllId = "" }) { Text("取消") } },
        )
    }

    // ---- 新增 / 编辑 ----
    if (showAdd || editTarget != null) {
        AddCourseDialog(
            initial = editTarget,
            onDismiss = { showAdd = false; editId = "" },
            onSave = { newOnes ->
                val ok = if (editTarget != null) {
                    ScheduleStore.saveCourses(context, courses - editTarget + newOnes)
                } else {
                    ScheduleStore.saveCourses(context, courses + newOnes)
                }
                if (!ok) {
                    Toast.makeText(context, "课表数据损坏，已停止写入；请先重置课表", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(
                        context,
                        if (editTarget != null) "已更新：${newOnes.first().name}（${newOnes.size} 个时段）"
                        else "已添加：${newOnes.first().name}（${newOnes.size} 个时段）",
                        Toast.LENGTH_SHORT,
                    ).show()
                    showAdd = false
                    editId = ""
                    reload()
                }
            },
        )
    }
}

// ======================= 周表格（跨节占格） =======================

@Composable
private fun Timetable(courses: List<Course>, week: Int, onCourse: (Course) -> Unit) {
    val context = LocalContext.current
    val periods = PeriodTable.periodsPerDay(context)
    val days = if (ThemePrefs.showWeekend.value) DAY_ORDER else listOf(1, 2, 3, 4, 5)
    val todayWd = ScheduleStore.weekdayOf(LocalDate.now())
    val isCurrentWeek = week == ScheduleStore.currentWeek(context)      // S12
    val times = remember(periods) { PeriodTable.all(context) }          // S24：只读一次
    val rowH = rowHeightDp()                                            // S15
    val timeFont = ScheduleText.timeSp(ThemePrefs.scheduleFontSp.value)    // v6.6：跟着字号走

    // 「课程名 → 配色下标」映射：让**同名课程颜色一致、不同课程尽量不撞色**。
    // 依赖整份课表（而非仅当周），且按课程名排序后分配 —— 因此切周时颜色稳定不跳。
    val colorIdx = remember(courses) { courseColorIndex(courses) }

    Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(3.dp)) {
        Column(Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(46.dp), contentAlignment = Alignment.Center) {
                    Text("节", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface)
                }
                days.forEach { wd ->
                    val date = ScheduleStore.dateOf(context, week, wd)
                    val today = isCurrentWeek && wd == todayWd          // S12
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            dayLabel(wd),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                            color = if (today) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "${date.monthValue}/${date.dayOfMonth}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (today) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    }
                }
            }

            Row {
                Column(Modifier.width(46.dp)) {
                    (1..periods).forEach { p ->
                        Column(
                            Modifier.height(rowH.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("$p", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text(times.getOrNull(p - 1)?.substringBefore("-") ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = timeFont.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                            Text(times.getOrNull(p - 1)?.substringAfter("-") ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = timeFont.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))
                        }
                    }
                }
                days.forEach { wd ->
                    val dayCourses = courses.filter { it.weekday == wd && week in it.weeks }
                    val lanes = mutableListOf<MutableList<Course>>()
                    dayCourses.sortedBy { it.startPeriod }.forEach { c ->
                        val lane = lanes.firstOrNull { l ->
                            l.none { it.startPeriod <= c.endPeriod && c.startPeriod <= it.endPeriod }
                        }
                        if (lane != null) lane.add(c) else lanes.add(mutableListOf(c))
                    }

                    Box(
                        Modifier
                            .weight(1f)
                            .height((periods * rowH).dp)
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            repeat(periods) {
                                Box(
                                    Modifier
                                        .height(rowH.dp)
                                        .fillMaxWidth()
                                        .padding(2.dp)
                                        .background(
                                            if (isCurrentWeek && wd == todayWd)      // S12
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
                                            else Color.Transparent,
                                            RoundedCornerShape(8.dp),
                                        )
                                )
                            }
                        }
                        Row(Modifier.fillMaxSize()) {
                            lanes.forEach { lane ->
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    lane.forEach { c ->
                                        if (c.startPeriod in 1..periods) {
                                            val span = (c.endPeriod.coerceAtMost(periods) - c.startPeriod + 1)
                                                .coerceIn(1, periods)
                                            CourseBlock(
                                                c,
                                                PALETTE[CourseColors.indexOf(colorIdx, c.name)],
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 2.dp)
                                                    .absoluteOffset(y = ((c.startPeriod - 1) * rowH + 2).dp)
                                                    .height((span * rowH - 4).dp),
                                                blockHeightDp = span * rowH - 4,
                                                onCourse = onCourse,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 格子内文字（v6.6）：按用户字号排版，放不下时**自动缩小**而不是裁字。
 *
 * 用 BasicText 的 autoSize（StepBased）从 [fontSp] 往下逐档试，最小到 [ScheduleText.SHRINK_SP]；
 * 同时用 heightIn 把可用高度钉死在「行数 × 行高」上，autoSize 才有约束可比。
 */
@Composable
private fun FitText(
    text: String,
    fontSp: Float,
    weight: FontWeight,
    color: Color,
    maxLines: Int,
) {
    val lineH = ScheduleText.lineHeightDp(fontSp)
    BasicText(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = (lineH * maxLines).dp),
        style = TextStyle(
            color = color,
            fontSize = fontSp.sp,
            fontWeight = weight,
            lineHeight = lineH.sp,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = ScheduleText.SHRINK_SP.sp,
            maxFontSize = fontSp.sp,
        ),
    )
}

@Composable
private fun CourseBlock(
    c: Course,
    color: Color,
    modifier: Modifier,
    blockHeightDp: Int,
    onCourse: (Course) -> Unit,
) {
    val fontSp = ThemePrefs.scheduleFontSp.value                       // v6.6：用户自定字号
    // v6.6：三档内容 —— All 课名+地点+教师 / NameLocation 课名+地点 / NameOnly 只放课名
    val mode = ThemePrefs.cellContent.value
    val showLoc = mode != ThemePrefs.CellContent.NameOnly
    val showTeacher = mode == ThemePrefs.CellContent.All
    val showSub = showLoc || showTeacher
    val nameLines = ScheduleText.nameMaxLines(blockHeightDp, fontSp, withSub = showSub)
    val subSp = ScheduleText.subSp(fontSp)
    // 地点允许放两行（格子够高时），否则「网络课程（在线）」这种会被截断
    val locLines = ScheduleText.subMaxLines(blockHeightDp, fontSp, showSub)

    Card(
        onClick = { onCourse(c) },
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = color),
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            FitText(c.name, fontSp, FontWeight.Bold, Color.Black, nameLines)
            if (showLoc && c.location.isNotBlank()) {
                FitText(c.location, subSp, FontWeight.Normal, Color.Black.copy(alpha = 0.85f), locLines)
            }
            if (showTeacher && c.teacher.isNotBlank()) {
                FitText(c.teacher, subSp, FontWeight.Normal, Color.Black.copy(alpha = 0.68f), 1)
            }
        }
    }
}

// ======================= 校历提示栏 =======================

/**
 * 校历提示栏：展示选中周内的**全部校历事件**（假期 / 调休 / 军训 / 教学安排 / 传统节日）。
 *
 * 数据来自 [HolidayData.events]（逐条对照学校校历原文录入，见首页「查看校历原图」）。
 * 有假期时用暖色底突出，其余情况用中性底色；无事件周给出「本周无校历事件」与本周日期区间。
 */
@Composable
private fun HolidayBanner(week: Int) {
    val context = LocalContext.current
    val weekStart = ScheduleStore.dateOf(context, week, 7)   // 周日为周起点
    val weekEnd = ScheduleStore.dateOf(context, week, 6)
    val weekEvents = HolidayData.eventsInWeek(weekStart, weekEnd)
    val holidayEvents = weekEvents.filter { it.kind.isHoliday }
    val hasHoliday = holidayEvents.isNotEmpty()

    val today = LocalDate.now()
    val todayEvents = HolidayData.eventsOn(today)
    val todayHoliday = todayEvents.firstOrNull { it.kind.isHoliday }
    val stale = today.isAfter(HolidayData.dataEnd)                                    // S20
    val dark = ThemePrefs.themeMode.value == ThemePrefs.ThemeMode.DARK ||
        (ThemePrefs.themeMode.value == ThemePrefs.ThemeMode.SYSTEM &&
            androidx.compose.foundation.isSystemInDarkTheme())

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                hasHoliday -> if (dark) Color(0xFF5A4A20) else Color(0xFFFFF3D6)
                weekEvents.isNotEmpty() -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (stale) {
                Text("校历数据待更新（当前数据仅覆盖到 2026-2027 学年）",   // S20
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface)
            } else if (weekEvents.isEmpty()) {
                Text(
                    "📅 ${weekStart.monthValue}/${weekStart.dayOfMonth}-${weekEnd.monthValue}/${weekEnd.dayOfMonth}" +
                        " 本周无校历事件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                val head = if (hasHoliday) "🏖 本周期间假期：" + holidayEvents.joinToString("、") { it.title() }
                else "📅 本周校历安排"
                Text(
                    head,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // 非假期类事件逐条列出（教学安排 / 军训 / 调休 / 节日）
                weekEvents.filterNot { it.kind.isHoliday }.forEach { e ->
                    Text(
                        "${e.kind.emoji} ${e.title()}" + if (e.note.isNotBlank()) "（${e.note}）" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                // 假期补充说明（如"共3天"）
                holidayEvents.mapNotNull { e -> e.note.takeIf { it.isNotBlank() }?.let { "🏖 ${e.name}：$it" } }
                    .forEach { line ->
                        Text(line, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    }
            }

            // 今天相关提示（与选中周无关，始终提示）
            if (todayHoliday != null) {
                Text("🎉 今天是【${todayHoliday.name}】",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
            } else if (todayEvents.isNotEmpty()) {
                Text("📌 今天：" + todayEvents.joinToString("、") { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface)
            }

            if (!stale) {
                Text("校历事件依据学校校历（可到首页「本学期校历」查看原图）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
        }
    }
}

// ======================= 添加 / 编辑课程 =======================

@Composable
private fun AddCourseDialog(
    initial: Course? = null,
    onDismiss: () -> Unit,
    onSave: (List<Course>) -> Unit,
) {
    val context = LocalContext.current
    val editing = initial != null
    val maxP = PeriodTable.periodsPerDay(context).coerceIn(1, 24)       // S10：下界 1
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var teacher by rememberSaveable { mutableStateOf(initial?.teacher ?: "") }
    var location by rememberSaveable { mutableStateOf(initial?.location ?: "") }
    // V4-20：slots 旋转不丢（自定义 Saver）
    val slots = rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<MutableList<Slot>, String>(
            save = { list -> list.map { "${it.weekday}:${it.start}:${it.end}" } },
            restore = { strs ->
                mutableStateListOf(*(if (strs.isEmpty()) arrayOf(Slot(1, 1, minOf(2, maxP)))
                else strs.map {
                    val a = it.split(":"); Slot(a[0].toInt(), a[1].toInt(), a[2].toInt())
                }.toTypedArray()))
            },
        ),
    ) {
        mutableStateListOf(
            if (initial != null) Slot(initial.weekday, initial.startPeriod, initial.endPeriod)
            else Slot(1, 1, minOf(2, maxP))                              // S10：默认时段夹紧
        )
    }
    var weeksText by rememberSaveable {
        mutableStateOf(
            if (initial != null) ScheduleStore.compactWeeks(initial.weeks) else "1-16"
        )
    }
    var parity by rememberSaveable { mutableIntStateOf(0) }
    var errorText by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing) "✏️ 编辑课程" else "✏️ 添加课程") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .imePadding()                                        // S16
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    name, { name = it; errorText = "" },                 // S14
                    Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("课程名（必填）") },
                    isError = errorText.contains("课程名"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(teacher, { teacher = it }, Modifier.weight(1f),
                        singleLine = true, label = { Text("老师") })
                    OutlinedTextField(location, { location = it }, Modifier.weight(1f),
                        singleLine = true, label = { Text("教室") })
                }

                Text("🕐 上课时间（连上多节就把结束节往后选，自动占满多格）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface)

                slots.forEachIndexed { i, _ ->
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("时段 ${i + 1}", style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface)
                                if (slots.size > 1) {
                                    TextButton(onClick = { slots.removeAt(i) }) { Text("删除") }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(listOf(7, 1, 2, 3, 4, 5, 6)) { wd ->
                                    FilterChip(
                                        selected = slots[i].weekday == wd,
                                        onClick = { slots[i] = slots[i].copy(weekday = wd) },
                                        label = { Text(dayLabel(wd), fontSize = 10.sp) },
                                    )
                                }
                            }
                            Text("起始节", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items((1..maxP).toList()) { p ->
                                    FilterChip(
                                        selected = slots[i].start == p,
                                        onClick = {
                                            slots[i] = slots[i].copy(
                                                start = p,
                                                end = if (slots[i].end < p) p else slots[i].end,
                                            )
                                        },
                                        label = { Text("$p", fontSize = 11.sp) },
                                    )
                                }
                            }
                            Text("结束节", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items((1..maxP).toList()) { p ->
                                    if (p >= slots[i].start) {
                                        FilterChip(
                                            selected = slots[i].end == p,
                                            onClick = { slots[i] = slots[i].copy(end = p) },
                                            label = { Text("$p", fontSize = 11.sp) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { slots.add(Slot(1, 1, minOf(2, maxP))) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("＋ 添加上课时间") }

                Text("📅 周次（支持分段，如 2-5,7-8）", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                OutlinedTextField(
                    weeksText, { weeksText = it; errorText = "" },        // S14
                    Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("周次范围") },
                    isError = errorText.contains("周次"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("全部周", "单周", "双周").forEachIndexed { i, t ->
                        FilterChip(selected = parity == i, onClick = { parity = i }, label = { Text(t) })
                    }
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                if (errorText.isNotBlank()) {                             // S14：错误在按钮上方
                    Text(errorText, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 4.dp))
                }
                Button(
                    onClick = {
                        if (name.isBlank()) {
                            errorText = "请填写课程名（必填）"
                            return@Button
                        }
                        // S9：空白=没填才兜底；非空但解析不出必须报错
                        val parsed = ScheduleStore.parseWeeks(weeksText)
                        val filtered = parsed.filter { w ->
                            when (parity) {
                                1 -> w % 2 == 1
                                2 -> w % 2 == 0
                                else -> true
                            }
                        }.toSet()
                        val weeks = when {
                            filtered.isNotEmpty() -> filtered
                            weeksText.isBlank() && parity == 0 -> (1..16).toSet()
                            weeksText.isNotBlank() && parsed.isEmpty() -> {
                                errorText = "周次解析不出内容，请用 1-16 或 2-5,7-8 这类格式"
                                return@Button
                            }
                            else -> {
                                errorText = "周次与单/双周设置冲突（例如填了奇数周却选了双周），请调整"
                                return@Button
                            }
                        }
                        onSave(
                            slots.map { s ->
                                Course(
                                    name = name.trim(),
                                    teacher = teacher.trim(),
                                    location = location.trim(),
                                    weekday = s.weekday,
                                    startPeriod = s.start,
                                    endPeriod = s.end.coerceIn(s.start, maxP),   // S10
                                    weeks = weeks,
                                )
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("保存") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
