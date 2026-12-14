package com.campusglass.ui.edu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.campusglass.ui.motion.LocalTabActive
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Grading
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.campusglass.edu.AdjustRecord
import com.campusglass.edu.CreditProgress
import com.campusglass.edu.CustomExam
import com.campusglass.edu.CustomExamStore
import com.campusglass.edu.EduModule
import com.campusglass.edu.EduModulePrefs
import com.campusglass.edu.ExamFeed
import com.campusglass.edu.ExamNoteStore
import com.campusglass.edu.EduFormat
import com.campusglass.edu.EduSnapshot
import com.campusglass.edu.EduStore
import com.campusglass.edu.EduSyncScreen
import com.campusglass.edu.Exam
import com.campusglass.edu.isCustom
import com.campusglass.edu.Grade
import com.campusglass.edu.LevelExam
import com.campusglass.edu.PlanCourse
import com.campusglass.edu.PracticeCourse
import com.campusglass.schedule.ScheduleScreen
import com.campusglass.ui.glass.AcrylicCard
import kotlin.math.roundToInt

/**
 * 学业页（v5.9）：课表 / 考试安排 / 成绩 / 实践课 / 调停课 / 培养计划（v6.3）。
 *
 * 课表原本是底栏独立的一个 Tab，v5.9 并进来当第一段（用户要求：像「日常」那样分段，
 * 打开先看课表）。后四段来自上次手动同步的教务快照，所以顶部要显示「上次同步时间」——
 * 快照可能旧，不标时间的过期数据会让人误以为是实时。
 */
object EduNav {
    // v7.0：分段不再写死 6 个，改成「按用户勾选的模块排」，
    // 所以这里保留旧常量给深链用，值必须等于 EduModule 里的同名 id。
    const val SEG_SCHEDULE = com.campusglass.edu.EduModule.SCHEDULE
    const val SEG_EXAM = com.campusglass.edu.EduModule.EXAM
    const val SEG_GRADE = com.campusglass.edu.EduModule.GRADE
    const val SEG_PRACTICE = com.campusglass.edu.EduModule.PRACTICE
    const val SEG_ADJUST = com.campusglass.edu.EduModule.ADJUST
    const val SEG_PLAN = com.campusglass.edu.EduModule.PLAN

    /** 切换条最后一格「更多」：勾选之外的模块都从这里进 */
    const val SEG_MORE = -1

    /** moreModule 的「还没点开任何模块」哨兵 */
    const val NO_MODULE = -2

    /** 由外部（首页卡片、桌面小部件深链）指定进入时先显示哪一段，被消费一次即清空 */
    var pendingSegment: Int? = null
}

/** AnimatedContent 里的占位（课表段用，真正的课表叠在上面淡入），不能和真实 id 撞 */
private const val SEG_BLANK = -5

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
    var showModules by remember { mutableStateOf(false) }
    // 自建考试存在 SharedPreferences 里，改完要靠版本号触发重算（考试段的计数和卡片都要）
    val customVer = com.campusglass.edu.CustomExamStore.version.intValue
    // 勾选常驻的模块：设置页里改，改完靠版本号重读（和 EduStore 同一套做法）
    val modVer = com.campusglass.edu.EduModulePrefs.version.intValue
    val pinned = remember(modVer) { com.campusglass.edu.EduModulePrefs.load(context) }
    var seg by rememberSaveable { mutableIntStateOf(EduNav.pendingSegment ?: com.campusglass.edu.EduModule.SCHEDULE) }
    // 「更多」里点开的那个模块；NO_MODULE 表示还停在「更多」的列表上
    var moreModule by rememberSaveable { mutableIntStateOf(EduNav.NO_MODULE) }
    // 深链指定的段只用一次：否则用户切到别的段、再离开再回来又会被拽回去
    LaunchedEffect(Unit) { EduNav.pendingSegment = null }
    // 深链带进来的段如果没被勾选（比如小部件直达「课表」但用户把课表收进更多了），
    // 就当作从「更多」里点开的，否则切换条上没有它的落点，看起来像点了没反应。
    LaunchedEffect(pinned) {
        if (seg != EduNav.SEG_MORE && seg !in pinned) {
            moreModule = seg
            seg = EduNav.SEG_MORE
        }
    }
    // 课表段常驻：8×12 网格 + 一堆弹层状态的组合成本太高，每次切段重建会掉帧，
    // 所以进来过就一直留着，切段时用 alpha + 上浮过渡交给它显隐。
    var visitedSchedule by rememberSaveable {
        mutableStateOf(seg == com.campusglass.edu.EduModule.SCHEDULE)
    }
    LaunchedEffect(seg, moreModule) {
        if (seg == com.campusglass.edu.EduModule.SCHEDULE ||
            (seg == EduNav.SEG_MORE && moreModule == com.campusglass.edu.EduModule.SCHEDULE)
        ) {
            visitedSchedule = true
        }
    }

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

    if (showModules) {
        ModuleSettingsPage(
            pinned = pinned,
            onBack = { showModules = false },
            onDone = { ids ->
                com.campusglass.edu.EduModulePrefs.save(context, ids)
                // 当前段被划掉了就退到「更多」，避免停在没有落点的段上
                if (seg != EduNav.SEG_MORE && seg !in ids) {
                    seg = EduNav.SEG_MORE
                    moreModule = EduNav.NO_MODULE
                }
                showModules = false
            },
        )
        return
    }

    // ---- 返回键：全页只挂这一条统一处理 ----
    // 修的问题：从「更多」点开某个模块后（seg == SEG_MORE 且 moreModule != NO_MODULE），
    // 本页没有任何 BackHandler，返回键落到 Activity 默认行为 finish()，整个 App 直接退了。
    //
    // 为什么只允许一条：Compose 的 BackHandler 是「后注册先响应」——同一个宿主上有多条
    // enabled 的处理器时，只有最后注册的那条能收到键，谁生效取决于组合顺序，非常脆；
    // 所以这里挂唯一一条，靠 enabled 决定该不该拦：要拦的状态正好就是那个 bug 状态，
    // 其余情况（停在某个勾选段上、停在「更多」的模块列表上）enabled=false，把键交还系统，
    // 保持「返回键退出 App / 回上一个 Tab」的原语义。
    // 二级页（onBack != null）和模块设置页各自有自己的处理器，它们走各自的分支，互不冲突；
    // 考试详情/编辑这类弹层是独立窗口，返回键由 alert 自己的 onDismissRequest 消化，不归这里管。
    BackHandler(
        enabled = LocalTabActive.current &&
            seg == EduNav.SEG_MORE && moreModule != EduNav.NO_MODULE,
    ) {
        moreModule = EduNav.NO_MODULE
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
            // 一级页标题（v6.8.2）：按时段打招呼「早上好，某某同学」。
            // 走表 60 秒一次，跨过整点自己就换；姓名来自上次同步（EduSnapshot.studentName），
            // 没同步过 / 没读到姓名时只说问候，不显示「，同学」这种半截话。
            var greetTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) {
                    kotlinx.coroutines.delay(60_000L)
                    greetTick++
                }
            }
            val greet = remember(greetTick, snap?.studentName) {
                com.campusglass.edu.EduFormat.greetingLine(
                    java.time.LocalTime.now().hour,
                    snap?.studentName.orEmpty(),
                )
            }
            Text(
                greet,
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
            onSettings = { showModules = true },
        )
        // 切换条 = 勾选的模块（按勾选顺序）+ 固定最后一格「更多」（v7.0）
        val upcomingCount = remember(customVer, snap) {
            com.campusglass.edu.ExamFeed.upcoming(context, snap).size
        }
        val chipLabels = pinned.map { id -> chipLabel(id, snap, upcomingCount) } + listOf("更多")
        // 停在「更多」或某个被收起来的模块上时，高亮落在「更多」那一格
        val chipSelected = pinned.indexOf(seg).takeIf { it >= 0 } ?: pinned.size
        SegmentTabs(
            labels = chipLabels,
            selected = chipSelected,
            onSelect = { i ->
                seg = if (i < pinned.size) pinned[i] else EduNav.SEG_MORE
                moreModule = EduNav.NO_MODULE
            },
        )
        // ⚠️ v6.6：课表段以前用 if 早退（`if (seg == SEG_SCHEDULE) { ScheduleScreen(); return@Column }`），
        // 于是切到课表、从课表切走时没有任何过渡——用户报「学业里切到课表的动效失效」就是这个。
        // 现在课表与其余段叠在同一个 Box 里：课表常驻（重建 8×12 网格会掉帧），显隐走 alpha + 上浮；
        // 其余段仍用 AnimatedContent 交叉淡入（targetState 用 -1 占位让上一段淡出）。
        // 课表内部是 fillMaxSize，外层必须 weight 限高，否则会把下面的内容挤出屏幕。
        // 实际要渲染的段：「更多」里点开了模块就渲染那个模块本身
        val shownSeg = if (seg == EduNav.SEG_MORE && moreModule != EduNav.NO_MODULE) moreModule else seg
        val onSchedule = shownSeg == com.campusglass.edu.EduModule.SCHEDULE
        val emptySnap = snap == null || snap.isEmpty
        // 从「更多」点进来的模块，上面补一条返回「更多」的行（否则只能切到别的格再切回来）
        if (seg == EduNav.SEG_MORE && moreModule != EduNav.NO_MODULE) {
            Row(
                Modifier.fillMaxWidth().padding(start = 2.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { moreModule = EduNav.NO_MODULE }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回更多")
                }
                Text(
                    com.campusglass.edu.EduModule.info(moreModule).label,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                // SEG_BLANK = 课表段：这一层只留占位，真正的课表叠在上面做淡入
                targetState = if (onSchedule) SEG_BLANK else shownSeg,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "edu-seg",
                modifier = Modifier.fillMaxSize(),
            ) { s ->
                // 考试段例外：即使教务一条都没有（或压根没同步过），用户自己加的考试也要能看能加；
                // 「更多」也不拦，不然没同步过的人连模块列表都看不到
                if (emptySnap && s != com.campusglass.edu.EduModule.EXAM && s != EduNav.SEG_MORE) {
                    Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) }
                } else {
                    when (s) {
                        SEG_BLANK -> Box(Modifier.fillMaxSize())
                        EduNav.SEG_MORE -> MoreList(
                            snapshot = snap,
                            pinned = pinned,
                            onOpen = { moreModule = it },
                        )
                        com.campusglass.edu.EduModule.EXAM -> ExamList(snap)
                        com.campusglass.edu.EduModule.GRADE -> if (snap == null) Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) } else GradeList(snap)
                        com.campusglass.edu.EduModule.CREDIT -> if (snap == null) Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) } else CreditList(snap)
                        com.campusglass.edu.EduModule.HISTORY -> if (snap == null) Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) } else HistoryList(snap)
                        com.campusglass.edu.EduModule.PRACTICE -> if (snap == null) Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) } else PracticeList(snap)
                        com.campusglass.edu.EduModule.ADJUST -> if (snap == null) Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) } else AdjustList(snap.adjusts)
                        com.campusglass.edu.EduModule.PLAN -> if (snap == null) Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) } else PlanList(snap)
                        com.campusglass.edu.EduModule.PROFILE -> if (snap == null) Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) } else ProfileList(snap)
                        else -> Box(Modifier.fillMaxSize()) { EmptyState(onSync = { showSync = true }) }
                    }
                }
            }
            if (visitedSchedule) {
                val schedAlpha by animateFloatAsState(
                    targetValue = if (onSchedule) 1f else 0f,
                    animationSpec = tween(180),
                    label = "edu-schedule",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(if (onSchedule) 1f else 0f)
                        .graphicsLayer {
                            alpha = schedAlpha
                            // 淡出彻底结束后才挪出视口：位移在命中测试里会做逆变换，
                            // 留在原地的话上面的列表会收不到点击。
                            translationY = if (!onSchedule && schedAlpha == 0f) 200_000f else (1f - schedAlpha) * 36f
                        },
                ) { ScheduleScreen() }
            }
        }
    }
}

@Composable
private fun SyncBar(snapshot: EduSnapshot?, onSync: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp).padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (snapshot == null) "还没同步过教务数据" else EduFormat.ago(snapshot.syncedAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // v7.0：模块多了以后需要一个地方调「哪些显示在切换条里」，放在同步按钮左边
        IconButton(onClick = onSettings) {
            Icon(
                Icons.Filled.Tune,
                contentDescription = "显示哪些模块",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
private fun ExamList(snapshot: EduSnapshot?) {
    val context = LocalContext.current
    // 自建考试（四六级、计算机等级这类教务不显示的）跟教务考试合在一起显示
    val customVer = CustomExamStore.version.intValue
    // 备注存在另一张本机表里，改完同样要靠版本号让 ExamFeed 重新回填
    val noteVer = ExamNoteStore.version.intValue
    val customList = remember(customVer) { CustomExamStore.load(context) }
    var editing by remember { mutableStateOf<CustomExam?>(null) }
    var creating by remember { mutableStateOf(false) }
    // 点开哪一条看详情：教务的考试也能点（能看全部信息、能写备注，只是改不了名称和时间）
    var detail by remember { mutableStateOf<Exam?>(null) }

    // 备注单独存，ExamFeed 会把它们回填进 Exam；这里把版本号和快照都当 key，
    // 免得每次重组都去读两遍 SharedPreferences。
    val upcoming = remember(noteVer, customVer, snapshot) { ExamFeed.upcoming(context, snapshot) }
    val past = remember(noteVer, customVer, snapshot) { ExamFeed.past(context, snapshot) }
    // v6.3：补考安排与等级考试没有独立分段，跟期末考试一起放进「考试」段，
    // 且只在有数据时才出现小节（大多数时候这两块是空的，固定占两节只会让人以为坏了）
    // 补考卡片也能点开详情，所以备注同样回填（它们不经过 ExamFeed 的合并）
    val retakes = remember(noteVer, snapshot) {
        val notes = ExamNoteStore.load(context)
        (snapshot?.retakes ?: emptyList()).map { e ->
            notes[ExamNoteStore.keyOf(e)]?.let { e.copy(note = it) } ?: e
        }
    }
    val levels = snapshot?.levels ?: emptyList()

    // 教务来的考试没有编辑入口；自建的按 id 找回原记录再弹编辑框
    val editOf: (Exam) -> (() -> Unit)? = { e ->
        val id = e.courseNo.removePrefix(CustomExam.COURSE_NO_PREFIX).toLongOrNull()
        if (!e.isCustom || id == null) {
            null
        } else {
            val action: () -> Unit = { editing = customList.firstOrNull { it.id == id } }
            action
        }
    }
    // 详情里只有自建考试有「编辑/删除」，所以还要能找回原始的 CustomExam
    val customOf: (Exam) -> CustomExam? = { e ->
        val id = if (e.isCustom) {
            e.courseNo.removePrefix(CustomExam.COURSE_NO_PREFIX).toLongOrNull()
        } else {
            null
        }
        if (id == null) null else customList.firstOrNull { it.id == id }
    }

    if (upcoming.isEmpty() && past.isEmpty() && retakes.isEmpty() && levels.isEmpty()) {
        // 空态也要能加考试，否则第一次用的人根本找不到入口
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AddExamCard(onClick = { creating = true })
            Placeholder(Icons.Filled.EventBusy, "教务里还没有考试安排，可以自己加一条")
        }
        NewExamDialog(creating, onDismiss = { creating = false })
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            bottom = bottomBarPadding,
                        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { AddExamCard(onClick = { creating = true }) }
        if (retakes.isNotEmpty()) {
            item { SectionTitle("补考安排") }
            items(retakes, key = { "r-" + it.courseNo + it.timeText + it.course }) { e ->
                ExamCard(e, highlight = true, onOpen = { detail = it })
            }
        }
        if (upcoming.isNotEmpty()) {
            item { SectionTitle("即将到来") }
            items(upcoming, key = { "u-" + it.courseNo + it.timeText + it.course }) { e ->
                ExamCard(e, highlight = true, onEdit = editOf(e), onOpen = { detail = it })
            }
        }
        if (past.isNotEmpty()) {
            item { SectionTitle("已结束") }
            items(past, key = { "p-" + it.courseNo + it.timeText + it.course }) { e ->
                ExamCard(e, highlight = false, onEdit = editOf(e), onOpen = { detail = it })
            }
        }
        if (levels.isNotEmpty()) {
            item { SectionTitle("等级考试") }
            items(levels, key = { "l-" + it.name + it.dateText + it.score }) { l ->
                LevelRow(l)
            }
        }
    }

    NewExamDialog(creating, onDismiss = { creating = false })
    editing?.let { cur ->
        NewExamDialog(
            open = true,
            initial = cur,
            onDismiss = { editing = null },
            onDelete = {
                CustomExamStore.remove(context, cur.id)
                editing = null
            },
        )
    }
    detail?.let { cur ->
        val custom = customOf(cur)
        ExamDetailDialog(
            exam = cur,
            custom = custom,
            onDismiss = { detail = null },
            // 自建考试的备注跟条目一起存（CustomExam.note），教务的考试单独存 ExamNoteStore
            onSaveNote = { text ->
                if (custom != null) {
                    CustomExamStore.upsert(context, custom.copy(note = text.trim()))
                } else {
                    ExamNoteStore.set(context, cur, text)
                }
            },
            onEdit = custom?.let { c ->
                val action: () -> Unit = {
                    detail = null
                    editing = c
                }
                action
            },
            onDelete = custom?.let { c ->
                val action: () -> Unit = {
                    CustomExamStore.remove(context, c.id)
                    detail = null
                }
                action
            },
        )
    }
}

/** 「+ 添加考试」入口：教务不显示的考试（四六级、计算机等级）也能记进来 */
@Composable
private fun AddExamCard(onClick: () -> Unit) {
    AcrylicCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("添加考试", style = MaterialTheme.typography.titleSmall)
                Text(
                    "四六级、计算机等级这类教务不显示的考试，自己记一条",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }
    }
}

/**
 * 自建考试的新增 / 编辑弹层。
 *
 * 时间和日期用系统选择器（android.app.DatePickerDialog / TimePickerDialog），
 * 而不是让用户手打「2026-12-13 08:00」——手打必然会出现一堆格式不该有的输入。
 */
@Composable
private fun NewExamDialog(
    open: Boolean,
    initial: CustomExam? = null,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    if (!open) return
    val context = LocalContext.current
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.course.orEmpty()) }
    var date by rememberSaveable(initial?.id) {
        mutableStateOf(initial?.date?.takeIf { it.isNotBlank() } ?: java.time.LocalDate.now().toString())
    }
    var start by rememberSaveable(initial?.id) { mutableStateOf(initial?.start.orEmpty()) }
    var end by rememberSaveable(initial?.id) { mutableStateOf(initial?.end.orEmpty()) }
    var place by rememberSaveable(initial?.id) { mutableStateOf(initial?.place.orEmpty()) }
    var note by rememberSaveable(initial?.id) { mutableStateOf(initial?.note.orEmpty()) }
    var error by rememberSaveable(initial?.id) { mutableStateOf("") }

    val parsedDate = runCatching { java.time.LocalDate.parse(date.trim()) }.getOrNull()

    val pickDate = {
        val base = parsedDate ?: java.time.LocalDate.now()
        android.app.DatePickerDialog(
            context,
            { _, y, m, d ->
                date = java.time.LocalDate.of(y, m + 1, d).toString()
                error = ""
            },
            base.year,
            base.monthValue - 1,
            base.dayOfMonth,
        ).show()
    }

    val pickTime: (Boolean) -> Unit = { isStart ->
        val raw = if (isStart) start else end
        val parts = raw.split(":").mapNotNull { it.trim().toIntOrNull() }
        android.app.TimePickerDialog(
            context,
            { _, h, min ->
                val v = String.format("%02d:%02d", h, min)
                if (isStart) start = v else end = v
            },
            parts.getOrNull(0) ?: 8,
            parts.getOrNull(1) ?: 0,
            true,
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加考试" else "编辑考试") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = "" },
                    label = { Text("考试名称") },
                    placeholder = { Text("例如 大学英语四级") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { pickDate() }) {
                    Text(
                        if (parsedDate == null) "选择日期（当前写法认不出）" else "日期：" + parsedDate.toString()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { pickTime(true) }) {
                        Text(if (start.isBlank()) "开始时间" else "开始 " + start)
                    }
                    TextButton(onClick = { pickTime(false) }) {
                        Text(if (end.isBlank()) "结束时间" else "结束 " + end)
                    }
                }
                OutlinedTextField(
                    value = place,
                    onValueChange = { place = it },
                    label = { Text("地点（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（选填）") },
                    placeholder = { Text("例如 带准考证和身份证") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error.isNotBlank()) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.trim().isEmpty()) {
                    error = "先填考试名称"
                } else if (parsedDate == null) {
                    error = "日期要选一个"
                } else if (start.isNotBlank() && end.isNotBlank() &&
                    end < start
                ) {
                    error = "结束时间比开始时间还早"
                } else {
                    CustomExamStore.upsert(
                        context,
                        CustomExam(
                            id = initial?.id ?: 0L,
                            course = name.trim(),
                            date = parsedDate.toString(),
                            start = start.trim(),
                            end = end.trim(),
                            place = place.trim(),
                            note = note.trim(),
                        ),
                    )
                    onDismiss()
                }
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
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
private fun ExamCard(
    e: Exam,
    highlight: Boolean,
    onEdit: (() -> Unit)? = null,
    onOpen: ((Exam) -> Unit)? = null,
) {
    AcrylicCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                // 整张卡可点：教务的考试点开看全部信息 + 写备注，自建的还会多出编辑/删除
                .then(if (onOpen != null) Modifier.clickable { onOpen(e) } else Modifier)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.course,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                // 自建的那条给个编辑入口（教务来的考试不能改，改了也没意义）
                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "编辑这条考试",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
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
            // 备注行：只在有备注时出现，最多两行省略 —— 卡片高度不能被备注撑得忽高忽低
            if (e.note.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp).size(14.dp),
                    )
                    Text(
                        e.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 考试详情弹层：教务的考试表缺的三件事都在这里补 —— 完整信息、本机备注、自建的编辑/删除。
 *
 * 备注用 OutlinedTextField + 单独的「保存」按钮，不做边打边存：备注是自由文本，
 * 每敲一个字就写盘会让列表跟着重组闪动，也会把半截输入留在本机。
 * 教务考试的备注写 [ExamNoteStore]；自建的写回 [CustomExamStore]（跟条目存一起）。
 */
@Composable
private fun ExamDetailDialog(
    exam: Exam,
    custom: CustomExam?,
    onDismiss: () -> Unit,
    onSaveNote: (String) -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var note by rememberSaveable(exam.course, exam.date, exam.startTime) {
        mutableStateOf(exam.note)
    }
    val days = EduFormat.daysLeft(exam.sortKey)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    exam.course,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (custom != null) {
                    Text(
                        "自建",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        text = {
            // 列多了要能滚：小屏上信息行 + 备注框很容易把弹层撑出屏幕
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DetailLine("时间", EduFormat.examWhen(exam))
                DetailLine("距离", days)
                DetailLine("地点", exam.place)
                DetailLine("座位", exam.seat)
                DetailLine("形式", exam.form)
                DetailLine("校区", exam.campus)
                Spacer(Modifier.height(2.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（只存在本机）") },
                    placeholder = { Text("例如 带准考证和身份证") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (custom != null) "备注跟着这条自建考试一起存，教务里看不到。"
                    else "考试名称和时间来自教务，改不了；备注只存在本机。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSaveNote(note)
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (onEdit != null) {
                    TextButton(onClick = onEdit) { Text("编辑") }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}

/** 详情里的一行「标签 值」；值为空整行不显示（教务不少列本来就是空的） */
@Composable
private fun DetailLine(label: String, value: String) {
    if (value.isNotBlank()) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(44.dp),
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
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
private fun PracticeList(snapshot: EduSnapshot) {
    // v7.0：班级课表里还有两块没固定节次的课 —— 实习课（DBGridYxkc）与
    // 未安排上课时间的课程（Datagrid2），跟实践课一起列。
    // 同一门课可能同时出现在实践表与未排课表里（内容一样），所以按课程名去重。
    val list = (snapshot.practice + snapshot.unscheduled + snapshot.intern)
        .distinctBy { it.name.trim() }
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

// ---------------- 模块化（v7.0）----------------

/**
 * 切换条上的文字。
 *
 * 只放「简称 + 条数」：勾满 4 个模块 + 「更多」时，1080px 宽每格只有 200 出头，
 * 写成「学分进度」这种全称会被截断。
 */
private fun chipLabel(id: Int, snap: EduSnapshot?, upcoming: Int): String {
    // 0 条就不占位置：勾满 4 格时每个字都要省，而且「学分 0」看着像坏了
    fun n(v: Int?): String = if (v == null || v == 0) "" else " " + v
    return when (id) {
        EduModule.SCHEDULE -> "课表"
        EduModule.EXAM -> "考试" + n(upcoming)
        EduModule.GRADE -> "成绩" + n(snap?.grades?.size)
        EduModule.CREDIT -> "学分"
        EduModule.HISTORY -> "往年" + n(snap?.history?.size)
        EduModule.PRACTICE -> "实践" + n(snap?.practice?.size)
        EduModule.ADJUST -> "调停" + n(snap?.adjusts?.size)
        EduModule.PLAN -> "培养" + n(snap?.plan?.size)
        EduModule.PROFILE -> "信息"
        else -> "模块"
    }
}

/** 「更多」列表里每行的副标题：尽量一句话说清这个模块现在有多少东西 */
private fun moreSummary(id: Int, snap: EduSnapshot?, credit: CreditProgress?): String = when (id) {
    EduModule.GRADE -> when {
        snap == null -> ""
        snap.grades.isEmpty() -> "还没有成绩"
        else -> snap.grades.size.toString() + " 条成绩"
    }
    EduModule.CREDIT -> if (credit == null || credit.isEmpty) {
        // 空态也写一句，否则「更多」里这行只有标题，看着像点不动
        "还没同步到培养计划和成绩"
    } else {
        "已修 " + trimNum(credit.earnedCredits) + " / 计划 " + trimNum(credit.planCredits) + " 学分"
    }
    EduModule.HISTORY -> when {
        snap == null -> "还没同步过"
        snap.history.isEmpty() -> "还没同步到历学年成绩"
        else -> snap.history.size.toString() + " 个学期"
    }
    EduModule.PRACTICE -> when {
        snap == null -> "还没同步过"
        (snap.practice + snap.unscheduled + snap.intern).isEmpty() -> "还没有实践课"
        else -> (snap.practice + snap.unscheduled + snap.intern)
            .distinctBy { it.name.trim() }.size.toString() + " 门"
    }
    EduModule.ADJUST -> when {
        snap == null -> "还没同步过"
        snap.adjusts.isEmpty() -> "还没有调停课通知"
        else -> snap.adjusts.size.toString() + " 条通知"
    }
    EduModule.PLAN -> when {
        snap == null -> "还没同步过"
        snap.plan.isEmpty() -> "还没同步到培养计划"
        else -> snap.plan.size.toString() + " 门课程"
    }
    EduModule.PROFILE -> {
        // 学院/专业/行政班都来自成绩页表头；那页没抓到（比如没评教被挡）时这里会是空的，
        // 与其留一片空白，不如说清楚「为什么没有」
        val head = snap?.let { s ->
            listOf(s.college, s.profession).filter { it.isNotBlank() }.joinToString(" · ")
        }.orEmpty()
        head.ifBlank { if (snap == null) "还没同步过" else "还没同步到学院班级" }
    }
    else -> ""
}

/** 模块显示设置：勾了哪些就排在切换条里，其余进「更多」 */
@Composable
private fun ModuleSettingsPage(
    pinned: List<Int>,
    onBack: () -> Unit,
    onDone: (List<Int>) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    // 先攒在本地，点「完成」才写盘：中途反悔直接返回即可，不用再勾回去
    var picked by remember { mutableStateOf(pinned) }
    androidx.activity.compose.BackHandler(
        enabled = com.campusglass.ui.motion.LocalTabActive.current,
        onBack = onBack,
    )
    Column(
        Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                "显示哪些模块",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onDone(picked) }) { Text("完成") }
        }
        HorizontalDivider()
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 24.dp),
        ) {
            item {
                Column(
                    Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "勾选的模块排在上面那条切换条里，最多 " + EduModulePrefs.MAX_PINNED + " 个；没勾的都收进「更多」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "顺序就是勾选顺序：想换位置，先取消再重新勾一次。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(EduModule.ALL, key = { "mod-" + it.id }) { m ->
                val on = m.id in picked
                // 已经满了就只允许取消，不允许再加（不然会静默丢掉最后勾的那个）
                val full = picked.size >= EduModulePrefs.MAX_PINNED && !on
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !full) {
                            picked = when {
                                on && picked.size <= 1 -> picked          // 至少留一个，否则切换条只剩「更多」
                                on -> picked - m.id
                                else -> picked + m.id
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        m.icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (on) colorScheme.primary else colorScheme.onSurfaceVariant,
                    )
                    Column(
                        Modifier.weight(1f).padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            m.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (full) colorScheme.onSurface.copy(alpha = 0.5f) else colorScheme.onSurface,
                        )
                        Text(
                            m.desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(checked = on, onCheckedChange = null, enabled = !full)
                }
            }
        }
    }
}

/** 切换条最后一格「更多」：列出所有被收起来的模块 */
@Composable
private fun MoreList(snapshot: EduSnapshot?, pinned: List<Int>, onOpen: (Int) -> Unit) {
    val hidden = EduModule.ALL.filter { it.id !in pinned }
    val credit = snapshot?.creditProgress()
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 4.dp,
            bottom = bottomBarPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                if (hidden.isEmpty()) {
                    "所有模块都排在切换条里了。想收起几个，点右上角的调节按钮。"
                } else {
                    "这些模块没排在切换条里。点开就能看，也可以去右上角调整显示。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(hidden, key = { "more-" + it.id }) { m ->
            AcrylicCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(m.id) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        m.icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(
                        Modifier.weight(1f).padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(m.label, style = MaterialTheme.typography.titleSmall)
                        val sub = moreSummary(m.id, snapshot, credit)
                        if (sub.isNotBlank()) {
                            Text(
                                sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ---------------- 学分进度 ----------------

@Composable
private fun CreditList(snapshot: EduSnapshot) {
    val p = snapshot.creditProgress()
    if (p.isEmpty) {
        Placeholder(Icons.Filled.PieChart, "还没有培养计划或成绩，同步一次教务就能算出来")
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "已修学分",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                trimNum(p.earnedCredits) + " / " + trimNum(p.planCredits),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "完成度",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                (p.ratio * 100).roundToInt().toString() + "%",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { p.ratio },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    )
                    Text(
                        "计划课程 " + p.planCourses + " 门，已通过 " + p.passedCourses + " 门；"
                            + "学分只算成绩通过的课（优秀/良好/中等/及格/合格 均按通过算）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (p.failed.isNotEmpty()) {
            item {
                AcrylicCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "有 " + p.failed.size + " 门没过",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        p.failed.take(6).forEach { g ->
                            Text(
                                g.name + " · " + (g.score.ifBlank { g.makeupScore.ifBlank { "—" } }),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (p.failed.size > 6) {
                            Text(
                                "还有 " + (p.failed.size - 6) + " 门，去「往年成绩」看全部",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            "补考/重修过了就不算未通过，具体以教务的成绩记录为准。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (p.remainingRequired.isNotEmpty()) {
            item { SectionTitle("还差的必修课 · " + p.remainingRequired.size + " 门") }
            items(p.remainingRequired, key = { "cr-" + it.code + it.name }) { c -> PlanRow(c) }
        } else if (p.planCourses > 0) {
            item {
                Text(
                    "必修课都过了。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (p.gpaByTerm.isNotEmpty()) {
            item { SectionTitle("每学期绩点") }
            item {
                AcrylicCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.gpaByTerm.forEach { (label, gpa) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    EduFormat.gpa(gpa).ifBlank { "—" },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- 往年成绩 ----------------

@Composable
private fun HistoryList(snapshot: EduSnapshot) {
    val groups = snapshot.termGroups()
    if (groups.isEmpty()) {
        Placeholder(Icons.Filled.History, "教务里还没有往年成绩，等出分后再同步一次")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 4.dp,
            bottom = bottomBarPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "按学期分开列。这是把教务「成绩查询」里学年/学期都设成「全部」读回来的，"
                    + "可能包含补考、重修记录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        groups.forEach { t ->
            item(key = "ht-" + t.label) {
                AcrylicCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                t.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "学分 " + trimNum(t.credits) + " · " + t.grades.size + " 门",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            EduFormat.gpa(t.weightedGpa).ifBlank { "—" },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            items(t.grades, key = { "hg-" + t.label + it.code + it.name }) { g -> GradeRow(g) }
        }
    }
}

// ---------------- 个人信息 ----------------

@Composable
private fun ProfileList(snapshot: EduSnapshot) {
    val rows = listOf(
        "学院" to snapshot.college,
        "专业" to snapshot.profession,
        "行政班" to snapshot.clazz,
        "入学日期" to snapshot.profile.enterDate,
        "宿舍号" to snapshot.profile.dorm,
        "学制" to snapshot.profile.studyYears,
        "成绩学期" to snapshot.termLabel,
    ).filter { it.second.isNotBlank() }
    if (rows.isEmpty()) {
        Placeholder(Icons.Filled.Person, "没读到个人信息，再同步一次试试")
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { (k, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                k,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(80.dp),
                            )
                            Text(v, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "只读学院、专业、行政班、入学日期、宿舍号和学制。手机号、家庭信息、籍贯这些"
                    + "一概不抓、不存。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
