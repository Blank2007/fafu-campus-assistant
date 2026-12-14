package com.campusglass.ui.home

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.campusglass.ui.motion.bottomBarPadding
import com.campusglass.ui.motion.pressable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.campusglass.ui.glass.AcrylicCard
import com.campusglass.ui.motion.motionSpec
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 农大常用网站（已核实可访问）。
 *
 * 这里用矢量图标而不是 emoji：MuMu 等模拟器上的 emoji 字体是精简版，
 * 实测 🎓(U+1F393) 会渲染成一个「Y」—— 缺字形没法靠代码兜底，
 * 而 Material 图标随 APK 一起打包，一定画得出来。
 */
private data class SchoolSite(val icon: ImageVector, val name: String, val url: String)

private val schoolSites = listOf(
    SchoolSite(Icons.Filled.AccountBalance, "金山学院官网", "http://jsxy.fafu.edu.cn/"),
    SchoolSite(Icons.AutoMirrored.Filled.Assignment, "金山学院教务系统（正方）", "http://jsxyjwgl.fafu.edu.cn/"),
    SchoolSite(Icons.Filled.School, "福建农林大学官网", "https://www.fafu.edu.cn/"),
    SchoolSite(Icons.AutoMirrored.Filled.MenuBook, "福农大教务管理系统", "http://jwgl.fafu.edu.cn/"),
)

/**
 * 快捷打开数字FAFU（华为云 WeLink 白牌）。
 * Android 11+ 需 Manifest <queries> 声明包名才可见；再加查活动 + scheme 三级兜底。
 */
private fun openDigitalFafuApp(context: android.content.Context): Boolean {
    val pkg = "cn.edu.fafu.iportal"
    val pm = context.packageManager
    // 1) 标准启动
    runCatching {
        pm.getLaunchIntentForPackage(pkg)?.let {
            context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        }
    }
    // 2) 机型 getLaunchIntentForPackage 失灵时：查 MAIN 活动显式拉起
    runCatching {
        val q = pm.queryIntentActivities(
            android.content.Intent(android.content.Intent.ACTION_MAIN).setPackage(pkg), 0
        )
        q.firstOrNull()?.let {
            context.startActivity(
                android.content.Intent().setComponent(
                    android.content.ComponentName(it.activityInfo.packageName, it.activityInfo.name)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return true
        }
    }
    // 3) WeLink 系常见 scheme 探测
    for (uri in listOf("iportal://", "iportal://main", "cloudlink://", "welink://")) {
        val ok = runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uri))
                    .setPackage(pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (ok) return true
    }
    return false
}

/** 请假模板（点击复制） */
private const val LEAVE_TEMPLATE = """x导你好！我是202x级xxx专业1班xxx的家长
学生姓名：xxx
请假时间：2026年4月3日xx点～2026年4月6日xx点xx分
请假原因：xx
具体去向地址：xx省xx市xx区xx街道x号xx室
请假外出期间也将配合学校做好孩子安全教育，请假结束按时返校！"""

/**
 * 首页（v4.2）三行布局：
 * 1️⃣ 每日一句 → 2️⃣ 数字FAFU（打卡/请假模板）→ 3️⃣ 常用官网
 */
@Composable
fun HomeScreen(onGoto: (String) -> Unit) {
    val context = LocalContext.current

    // A6：只有当天没拉过才刷新
    var quote by remember { mutableStateOf(com.campusglass.home.Hitokoto.cached(context)) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (com.campusglass.home.Hitokoto.needsFetch(context) || quote == null) {
            quote = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.campusglass.home.Hitokoto.fetchToday(context)
                    ?: com.campusglass.home.Hitokoto.cached(context)
            }
        }
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
        Toast.makeText(context, "已复制到剪贴板 ✅", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
            Text(
                "首页",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    // v6.1：底部留出悬浮玻璃底栏的高度，否则滚到最底下最后一张卡被玻璃条盖住
                    .padding(
                        start = 24.dp, end = 24.dp, top = 16.dp,
                        bottom = bottomBarPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {

                // ===== 1️⃣ 每日一句 =====
                AcrylicCard(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .pressable(pressedScale = 0.97f) {
                            if (quote != null) {
                                copyText("每日一句", "「${quote!!.text}」 —— ${quote!!.from}")
                            }
                        },
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "📜 每日一句",
                            Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (quote != null) {
                            Text(
                                "「${quote!!.text}」",
                                Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "—— ${quote!!.from}",
                                Modifier.fillMaxWidth(),
                                textAlign = TextAlign.End,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                            Text(
                                "点一下复制",
                                Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            )
                        } else {
                            Text(
                                "获取失败，稍后再试（点卡片可重试）",
                                Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            )
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val q = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.campusglass.home.Hitokoto.fetchNew(context)
                                    }
                                    if (q != null) quote = q
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("⟳ 换一句", style = MaterialTheme.typography.labelSmall) }
                    }
                }

                // ===== 学业速览（v5.9）：按时间自己判断「下一节课」和「最近考试」 =====
                // 订阅版本号：同步发生在学业页，首页卡片一直挂在组合里，光 remember 不会重读
                val eduVer = com.campusglass.edu.EduStore.version.intValue
                val eduSnap = remember(eduVer) { com.campusglass.edu.EduStore.load(context) }
                // 自建考试（四六级等）也要出现在「最近考试」里，同样靠版本号订阅
                val customVer = com.campusglass.edu.CustomExamStore.version.intValue
                // 30 秒走一次表：「还有 35 分钟下课」「今天 09:55 开始」这些字是随时间变的，
                // 不刷新就会一直停在打开首页那一刻，跨节次也不会自己切到下一节。
                // 代价只有每 30 秒读一次课表（SharedPreferences 已常驻内存，可忽略）。
                var clockTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                LaunchedEffect(Unit) {
                    while (true) {
                        kotlinx.coroutines.delay(30_000L)
                        clockTick++
                    }
                }
                val now = remember(clockTick) { java.time.LocalDateTime.now() }
                val scheduleCourses = remember(clockTick) {
                    com.campusglass.schedule.ScheduleStore.loadCourses(context)
                }
                val nextClass = remember(clockTick, eduVer) {
                    if (scheduleCourses.isEmpty()) null
                    else com.campusglass.schedule.NextUp.next(
                        courses = scheduleCourses,
                        now = now,
                        periodTimes = com.campusglass.schedule.PeriodTable.all(context),
                        weekOf = { d -> com.campusglass.schedule.ScheduleStore.weekOf(context, d) },
                    )
                }
                // 考试备注单独存一张表，改完也要让这条重新算（ExamFeed 会回填备注）
                val noteVer = com.campusglass.edu.ExamNoteStore.version.intValue
                val nextExam = remember(clockTick, eduVer, customVer, noteVer) {
                    com.campusglass.edu.ExamFeed.upcoming(context, eduSnap).firstOrNull()
                }
                AcrylicCard(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .pressable(pressedScale = 0.97f) { onGoto("edu") },
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.AutoMirrored.Filled.Assignment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("学业", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (eduSnap != null) {
                                Text(
                                    com.campusglass.edu.EduFormat.ago(eduSnap.syncedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                )
                            }
                        }
                        if ((eduSnap == null || eduSnap.isEmpty) && nextExam == null) {
                            Text(
                                "登录一次教务，把考试安排、成绩、实践课读到本机。之后点同步只需要输验证码。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            )
                        }
                        // 下一节课：只靠课表就能算，教务没同步过也照常显示
                        if (nextClass != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MiniTag("下一节课")
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    nextClass.course.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                com.campusglass.schedule.NextUp.summary(nextClass, now),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            )
                            val where = listOf(nextClass.course.location, nextClass.course.teacher)
                                .filter { it.isNotBlank() }
                            if (where.isNotEmpty()) {
                                Text(
                                    where.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                            }
                        }
                        // 最近考试：教务快照 + 自建考试合并后的第一条
                        if (nextExam != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MiniTag("最近考试")
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    nextExam.course,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    com.campusglass.edu.EduFormat.daysLeft(nextExam.sortKey),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                com.campusglass.edu.EduFormat.examWhen(nextExam) +
                                    if (nextExam.place.isBlank()) "" else " · " + nextExam.place,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                            // 备注：只占一行、比正文更淡，卡片不能被它撑高
                            if (nextExam.note.isNotBlank()) {
                                Text(
                                    nextExam.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (eduSnap != null && eduSnap.grades.isNotEmpty()) {
                            val gpaText = com.campusglass.edu.EduFormat.gpa(eduSnap.weightedGpa)
                            Text(
                                "成绩 " + eduSnap.grades.size + " 门" +
                                    (if (gpaText.isBlank()) "" else " · 加权绩点 " + gpaText) +
                                    (if (eduSnap.totalCredits > 0.0) " · 已修 " +
                                        com.campusglass.edu.EduFormat.credit(eduSnap.totalCredits) + " 学分" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        }
                        Text(
                            "点开查看全部 ›",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        )
                    }
                }

                // ===== 2️⃣ 数字FAFU =====
                AcrylicCard(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "📱 数字FAFU",
                            Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleSmall,
                        )

                        // 快捷打开 App（已装直接开；未装引导去下载）
                        Button(
                            onClick = {
                                if (!openDigitalFafuApp(context)) {
                                    Toast.makeText(
                                        context,
                                        "未能拉起数字FAFU（可能未安装），已打开下载页面 ⬇️",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://m.fafu.edu.cn/"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("📲 快捷打开 数字FAFU") }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://m.fafu.edu.cn/"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("⬇️ 下载地址（m.fafu.edu.cn）") }

                        HorizontalDivider()

                        // 查看课表（旧微信链接已失效删除，指向可用渠道）
                        Text("📅 查看课表", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold)
                        Text(
                            "下面的「教务系统」可以查看课表 👇\n微信「教务系统」公众号也可以查看课表",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        )

                        HorizontalDivider()

                        // 📅 本学期校历（与课表「校历提示栏」同源：HolidayData.events）
                        //
                        // v6.9：原来 15 条全铺在首页，既长又混着已经过去的条目。
                        // 改成默认折叠：只显示「正在进行」+ 最近 3 条未开始的；
                        // 点标题行右侧「展开 15 条」看全表，已过条目降透明度并标「已结束」。
                        var showCalendar by remember { mutableStateOf(false) }
                        var calendarExpanded by remember { mutableStateOf(false) }
                        // 只在进入首页时取一次「今天」：跨零点不刷新可以接受，重新进页会重算。
                        val calendarToday = remember { LocalDate.now() }
                        val m = motionSpec()
                        val allEvents = com.campusglass.schedule.HolidayData.events
                        val collapsedEvents =
                            com.campusglass.schedule.HolidayData.collapsedEvents(calendarToday)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "📅 本学期校历（2026-2027学年第一学期）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (calendarExpanded) "收起 ▴" else "展开全部 ▾",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { calendarExpanded = !calendarExpanded }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                        if (!calendarExpanded) {
                            if (collapsedEvents.isEmpty()) {
                                Text(
                                    "本学期校历事件已全部结束，点右上角可展开看全表",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                            } else {
                                collapsedEvents.forEach { e ->
                                    CalendarEventLine(e, calendarToday, dimmed = false)
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = calendarExpanded,
                            enter = m.revealEnter,
                            exit = m.revealExit,
                        ) {
                            Column {
                                allEvents.forEach { e ->
                                    CalendarEventLine(
                                        e,
                                        calendarToday,
                                        dimmed = e.end.isBefore(calendarToday),
                                    )
                                }
                            }
                        }
                        Text("「时间安排若有调整另行通知」",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                        OutlinedButton(
                            onClick = { showCalendar = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("🖼 查看校历原图") }

                        if (showCalendar) {
                            val bmp = remember {
                                runCatching {
                                    android.graphics.BitmapFactory.decodeStream(
                                        context.assets.open("calendar_2026_2027_s1.jpg")
                                    )
                                }.getOrNull()
                            }
                            Dialog(onDismissRequest = { showCalendar = false }) {
                                Surface(shape = RoundedCornerShape(14.dp)) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text("📅 校历原图（2026-2027学年第一学期）",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(10.dp))
                                        if (bmp != null) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 520.dp)
                                                    .verticalScroll(rememberScrollState())
                                            ) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "校历原图",
                                                    modifier = Modifier.fillMaxWidth(),
                                                    contentScale = ContentScale.FillWidth,
                                                )
                                            }
                                        } else {
                                            Text("原图加载失败 😥")
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        TextButton(
                                            onClick = { showCalendar = false },
                                            modifier = Modifier.align(Alignment.End),
                                        ) { Text("关闭") }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // 打卡模块
                        Text("🌙 打卡模块", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold)
                        Text(
                            "本校正常会在 21 点后进行晚归签到，请及时进入「数字FAFU → 主页 → 学生管理」内进行签到 ✅",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "⚠️ 注意！！！若更换手机，需和辅导员联系在后台更新主设备，否则无法通过认证、无法签到！",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )

                        HorizontalDivider()

                        // 请假模块
                        Text("📝 请假模块", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold)
                        Text(
                            "👇 请假模板（点一下复制）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .pressable(pressedScale = 0.985f) { copyText("请假模板", LEAVE_TEMPLATE) },
                        ) {
                            Text(
                                LEAVE_TEMPLATE,
                                Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            "📌 短信自行发送至辅导员，并截图提交至「数字FAFU → 学生管理 → 请假申请材料」中；返校后请及时销假 🏠",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        )
                    }
                }

                // ===== 3️⃣ 常用官网 =====
                AcrylicCard(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                ) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("🏫 常用官网", style = MaterialTheme.typography.titleMedium)
                        schoolSites.forEach { site ->
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(site.url)))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            site.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(site.name)
                                    }
                                    Text(
                                        site.url,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    )
                                }
                            }
                        }
                        Text(
                            "点击在浏览器打开（已核实可访问）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        )

                        HorizontalDivider()

                        // 官方公众号（微信搜索关注）
                        Text(
                            "📱 官方公众号（微信搜索名称关注）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val officialAccounts = listOf(
                            "福建农林大学" to "学校官微 · 校园新闻/通知",
                            "福建农林大学金山学院" to "学院官微 · 学院动态",
                            "福建农林大学金山学院教务处" to "成绩/课表查询 · 绑定正方教务账号",
                            "福建农林大学金山学院彼小星" to "学院团委官微 · 活动/团学资讯",
                        )
                        officialAccounts.forEach { (name, desc) ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("🔹", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        desc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    )
                                }
                            }
                        }
                        Text(
                            "在微信「搜一搜」输入名称即可关注",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 校历一行（v6.9）。
 *
 * @param dimmed 已结束的条目在展开态下降低透明度并标「已结束」；折叠态不会传 true。
 */
@Composable
private fun CalendarEventLine(
    e: com.campusglass.schedule.HolidayData.CalendarEvent,
    today: LocalDate,
    dimmed: Boolean,
) {
    val ongoing = e.contains(today)
    val tag = when {
        ongoing -> "进行中"
        e.end.isBefore(today) -> "已结束"
        else -> ""
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${e.kind.emoji} ${e.title()}" + if (e.note.isNotBlank()) "（${e.note}）" else "",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (ongoing) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dimmed) 0.45f else 1f),
            modifier = Modifier.weight(1f),
        )
        if (tag.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(
                tag,
                style = MaterialTheme.typography.labelSmall,
                color = if (ongoing) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
        }
    }
}

/** 卡片里的小标签（v5.9）：一眼分清这一行是「下一节课」还是「最近考试」 */
@Composable
private fun MiniTag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
