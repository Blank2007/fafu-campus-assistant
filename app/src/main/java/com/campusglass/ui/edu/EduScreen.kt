package com.campusglass.ui.edu

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.campusglass.ui.motion.bottomBarPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Grading
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.campusglass.edu.AdjustRecord
import com.campusglass.edu.EduFormat
import com.campusglass.edu.EduSnapshot
import com.campusglass.edu.EduStore
import com.campusglass.edu.EduSyncScreen
import com.campusglass.edu.Exam
import com.campusglass.edu.Grade
import com.campusglass.edu.LevelExam
import com.campusglass.edu.PlanCourse
import com.campusglass.edu.PracticeCourse
import com.campusglass.schedule.ScheduleScreen
import com.campusglass.ui.glass.AcrylicCard

/**
 * 学业页（v5.9）：课表 / 考试安排 / 成绩 / 实践课 / 调停课 / 培养计划（v6.3）。
 *
 * 课表原本是底栏独立的一个 Tab，v5.9 并进来当第一段（用户要求：像「日常」那样分段，
 * 打开先看课表）。后四段来自上次手动同步的教务快照，所以顶部要显示「上次同步时间」——
 * 快照可能旧，不标时间的过期数据会让人误以为是实时。
 */
object EduNav {
    const val SEG_SCHEDULE = 0
    const val SEG_EXAM = 1
    const val SEG_GRADE = 2
    const val SEG_PRACTICE = 3
    const val SEG_ADJUST = 4
    const val SEG_PLAN = 5

    /** 由外部（首页卡片、桌面小部件深链）指定进入时先显示哪一段，被消费一次即清空 */
    var pendingSegment: Int? = null
}

@Composable
fun EduScreen(onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    // 二级页模式（被别处盖上来）才需要自己接返回；作为底栏一级页时返回键归系统。
    // v5.9.5：页面常驻后要确认自己在前台，否则会抢走别的 Tab 的返回键。
    if (onBack != null) {
        androidx.activity.compose.BackHandler(
            enabled = com.campusglass.ui.motion.LocalTabActive.current,
            onBack = onBack,
        )
    }
    // 订阅 EduStore.version：在别处同步完回到本页时，remember 不会失效，靠版本号强制重读
    val ver = EduStore.version.intValue
    var snapshot by remember(ver) { mutableStateOf(EduStore.load(context)) }
    var showSync by remember { mutableStateOf(false) }
    var seg by rememberSaveable { mutableIntStateOf(EduNav.pendingSegment ?: EduNav.SEG_SCHEDULE) }
    // 深链指定的段只用一次：否则用户切到别的段、再离开再回来又会被拽回去
    LaunchedEffect(Unit) { EduNav.pendingSegment = null }

    if (showSync) {
        EduSyncScreen(
            onBack = { showSync = false },
            onSynced = { s ->
                snapshot = s
                showSync = false
            },
        )
        return
    }

    val snap = snapshot
    // 二级页要自己铺背景并让开状态栏（Scaffold 是透明的，不铺就会把首页内容透上来）；
    // 作为底栏一级页时这些交给外面的 Scaffold，自己别再叠一层，否则壁纸背景会被盖掉。
    val shell = if (onBack == null) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
    }
    Column(shell) {
        if (onBack == null) {
            // 一级页：标题跟首页/课表一致（headlineSmall + 16dp 边距）
            Text(
                "学业",
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
                style = MaterialTheme.typography.headlineSmall,
            )
        } else {
            // 二级页必须有可见的返回入口（系统返回键之外），否则只能靠手势猜
            Row(
                Modifier.fillMaxWidth().padding(start = 2.dp, end = 12.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text(
                    "学业",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider()
        }
        // 同步条始终在：课表段也要能进同步页，否则用户得先切到别的段才找得到入口
        SyncBar(
            snapshot = snap,
            onSync = { showSync = true },
        )
        SegmentTabs(
            labels = listOf(
                "课表",
                if (snap == null) "考试" else "考试 " + snap.upcomingExams().size,
                if (snap == null) "成绩" else "成绩 " + snap.grades.size,
                if (snap == null) "实践" else "实践 " + snap.practice.size,
                if (snap == null) "调停" else "调停 " + snap.adjusts.size,
                if (snap == null) "培养" else "培养 " + snap.plan.size,
            ),
            selected = seg,
            onSelect = { seg = it },
        )
        // 课表段直接复用原来的课表页（自带 LazyColumn、周次切换和各种弹层）。
        // 它内部是 fillMaxSize，套在 Column 里必须用 weight 限高，否则会把下面的内容挤出屏幕。
        if (seg == EduNav.SEG_SCHEDULE) {
            Box(Modifier.weight(1f).fillMaxWidth()) { ScheduleScreen() }
            return@Column
        }
        if (snap == null || snap.isEmpty) {
            Box(Modifier.weight(1f).fillMaxWidth()) { EmptyState(onSync = { showSync = true }) }
            return@Column
        }
        AnimatedContent(
            targetState = seg,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
            label = "edu-seg",
            modifier = Modifier.weight(1f),
        ) { s ->
            when (s) {
                EduNav.SEG_GRADE -> GradeList(snap)
                EduNav.SEG_PRACTICE -> PracticeList(snap.practice)
                EduNav.SEG_ADJUST -> AdjustList(snap.adjusts)
                EduNav.SEG_PLAN -> PlanList(snap)
                else -> ExamList(snap)
            }
        }
    }
}

@Composable
private fun SyncBar(snapshot: EduSnapshot?, onSync: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (snapshot == null) "还没同步过教务数据" else EduFormat.ago(snapshot.syncedAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Button(onClick = onSync) {
            Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("同步")
        }
    }
}

@Composable
private fun SegmentTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(3.dp)) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                val fg = if (on) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
                val tabShape = RoundedCornerShape(percent = 50)
                Box(
                    // v5.9.4：先 clip 再 selectable。原来只有 background 带圆角、selectable 的
                    // ripple 画在没被裁剪的矩形上，点一下整块方形闪一下。
                    Modifier
                        .weight(1f)
                        .clip(tabShape)
                        .background(
                            if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                            tabShape,
                        )
                        .selectable(selected = on, role = Role.Tab) { onSelect(i) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onSync: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.CloudSync,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(12.dp))
        Text("还没有教务数据", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "点下面按钮登录一次教务，把考试、成绩、实践课、调停课和培养计划读到本机。之后想看就点同步，只需要输验证码。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onSync) { Text("同步教务数据") }
    }
}

// ---------------- 考试 ----------------

@Composable
private fun ExamList(snapshot: EduSnapshot) {
    val upcoming = snapshot.upcomingExams()
    val past = snapshot.pastExams()
    // v6.3：补考安排与等级考试没有独立分段，跟期末考试一起放进「考试」段，
    // 且只在有数据时才出现小节（大多数时候这两块是空的，固定占两节只会让人以为坏了）
    val retakes = snapshot.retakes
    val levels = snapshot.levels
    if (upcoming.isEmpty() && past.isEmpty() && retakes.isEmpty() && levels.isEmpty()) {
        Placeholder(Icons.Filled.EventBusy, "教务里还没有考试安排")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            bottom = bottomBarPadding,
                        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (retakes.isNotEmpty()) {
            item { SectionTitle("补考安排") }
            items(retakes, key = { "r-" + it.courseNo + it.timeText + it.course }) { e ->
                ExamCard(e, highlight = true)
            }
        }
        if (upcoming.isNotEmpty()) {
            item { SectionTitle("即将到来") }
            items(upcoming, key = { "u-" + it.courseNo + it.timeText + it.course }) { e ->
                ExamCard(e, highlight = true)
            }
        }
        if (past.isNotEmpty()) {
            item { SectionTitle("已结束") }
            items(past, key = { "p-" + it.courseNo + it.timeText + it.course }) { e ->
                ExamCard(e, highlight = false)
            }
        }
        if (levels.isNotEmpty()) {
            item { SectionTitle("等级考试") }
            items(levels, key = { "l-" + it.name + it.dateText + it.score }) { l ->
                LevelRow(l)
            }
        }
    }
}

/** 等级考试一行：名称 + 总分，副标题是学年学期/准考证/日期，有分项时再补一行 */
@Composable
private fun LevelRow(l: LevelExam) {
    AcrylicCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    l.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (l.score.isNotBlank()) {
                    Text(
                        l.score,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (l.sub.isNotBlank()) {
                Text(
                    l.sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val parts = listOf(
                if (l.listen.isNotBlank()) "听力 " + l.listen else "",
                if (l.read.isNotBlank()) "阅读 " + l.read else "",
                if (l.write.isNotBlank()) "写作 " + l.write else "",
                if (l.total.isNotBlank()) "综合 " + l.total else "",
            ).filter { it.isNotBlank() }
            if (parts.isNotEmpty()) {
                Text(
                    parts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ExamCard(e: Exam, highlight: Boolean) {
    AcrylicCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.course,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (highlight) {
                    val left = EduFormat.daysLeft(e.sortKey)
                    if (left.isNotBlank()) {
                        Text(
                            left,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Text(
                EduFormat.examWhen(e),
                style = MaterialTheme.typography.bodyMedium,
                color = if (highlight) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val meta = listOf(
                e.place,
                if (e.seat.isNotBlank()) "座位 " + e.seat else "",
                e.form,
                e.campus,
            ).filter { it.isNotBlank() }
            if (meta.isNotEmpty()) {
                Text(
                    meta.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------- 成绩 ----------------

@Composable
private fun GradeList(snapshot: EduSnapshot) {
    if (snapshot.grades.isEmpty()) {
        Placeholder(Icons.AutoMirrored.Filled.Grading, "教务里还没有成绩，等出分后再同步一次")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            bottom = bottomBarPadding,
                        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AcrylicCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCell("加权绩点", EduFormat.gpa(snapshot.weightedGpa), Modifier.weight(1f))
                    StatCell("已修学分", trimNum(snapshot.totalCredits), Modifier.weight(1f))
                    StatCell("课程门数", snapshot.grades.size.toString(), Modifier.weight(1f))
                }
            }
        }
        if (snapshot.termLabel.isNotBlank()) {
            item { SectionTitle(snapshot.termLabel) }
        }
        items(snapshot.grades, key = { "g-" + it.code + it.term + it.name }) { g ->
            GradeRow(g)
        }
        item {
            Text(
                "绩点按「学分 × 绩点」加权平均，只统计有效成绩；补考、重修记录单独列出。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.ifBlank { "—" }, style = MaterialTheme.typography.titleMedium)
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun trimNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v)

@Composable
private fun GradeRow(g: Grade) {
    AcrylicCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(g.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = EduFormat.gradeSub(g)
                if (sub.isNotBlank()) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                g.score.ifBlank { g.makeupScore.ifBlank { "—" } },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scoreColor(g),
            )
        }
    }
}

@Composable
private fun scoreColor(g: Grade): Color {
    val v = g.scoreValue ?: return MaterialTheme.colorScheme.onSurface
    return when {
        v < 60.0 -> MaterialTheme.colorScheme.error
        v >= 90.0 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
}

// ---------------- 实践课 ----------------

@Composable
private fun PracticeList(list: List<PracticeCourse>) {
    if (list.isEmpty()) {
        Placeholder(Icons.Filled.School, "没有实践课或无上课时间的课程")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            bottom = bottomBarPadding,
                        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "这些课在班级课表里没有固定周次节次（实践、军训等），所以单独列在这里。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(list, key = { "pr-" + it.name + it.weeks }) { p ->
            AcrylicCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val meta = listOf(
                        p.teacher,
                        if (p.credit.isNotBlank()) p.credit + " 学分" else "",
                        if (p.weeks.isNotBlank()) "第 " + EduFormat.weeks(p.weeks) + " 周" else "",
                        p.time,
                        p.place,
                    ).filter { it.isNotBlank() }
                    if (meta.isNotEmpty()) {
                        Text(
                            meta.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// ---------------- 调停课 ----------------

@Composable
private fun AdjustList(list: List<AdjustRecord>) {
    if (list.isEmpty()) {
        Placeholder(Icons.Filled.SwapHoriz, "没有调课、停课、补课记录")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            bottom = bottomBarPadding,
                        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "教务发布的调停补课通知。具体以任课老师和教务最新通知为准。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(list, key = { "ad-" + it.no + it.course }) { a ->
            AcrylicCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            a.course,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (a.no.isNotBlank()) {
                            Text(
                                a.no,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (a.original.isNotBlank()) {
                        Text(
                            "原：" + a.original,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (a.current.isNotBlank()) {
                        Text(
                            "现：" + a.current,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

// ---------------- 培养计划 ----------------

@Composable
private fun PlanList(snapshot: EduSnapshot) {
    if (snapshot.plan.isEmpty()) {
        Placeholder(Icons.AutoMirrored.Filled.MenuBook, "教务里没有培养计划数据")
        return
    }
    val groups = snapshot.planByTerm()
    LazyColumn(
        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            bottom = bottomBarPadding,
                        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AcrylicCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCell("计划课程", snapshot.plan.size.toString(), Modifier.weight(1f))
                    StatCell("计划总学分", trimNum(snapshot.planCredits), Modifier.weight(1f))
                    StatCell("学期数", groups.count { it.first > 0 }.toString(), Modifier.weight(1f))
                }
            }
        }
        item {
            Text(
                "培养计划是培养方案规定的课程大纲，不是已修记录。学期是「建议修读学期」，实际开课以课表为准。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        groups.forEach { (term, list) ->
            item(key = "plan-term-" + term) {
                SectionTitle(
                    (if (term <= 0) "未标注学期" else "第 " + term + " 学期") + " · " + list.size + " 门",
                )
            }
            items(list, key = { "plan-" + it.code + it.name }) { p -> PlanRow(p) }
        }
    }
}

@Composable
private fun PlanRow(p: PlanCourse) {
    AcrylicCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (p.credit > 0) {
                    Text(
                        trimNum(p.credit) + " 学分",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            val meta = listOf(
                p.nature,
                p.assess,
                if (p.hours.isNotBlank()) "周学时 " + p.hours else "",
                if (p.weeks.isNotBlank()) p.weeks.trimStart('0').ifBlank { "0" } + " 周" else "",
                p.category,
            ).filter { it.isNotBlank() }
            if (meta.isNotEmpty()) {
                Text(
                    meta.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------- 通用 ----------------

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun Placeholder(icon: ImageVector, text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
        Spacer(Modifier.height(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
