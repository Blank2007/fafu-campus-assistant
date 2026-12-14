package com.campusglass.edu

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.campusglass.schedule.CaptchaImage
import com.campusglass.schedule.ScheduleStore
import com.campusglass.schedule.ZfCredentials
import com.campusglass.schedule.ZfsoftClient
import com.campusglass.schedule.ZfsoftException
import com.campusglass.ui.motion.bottomBarPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 教务数据同步页（v5.7）。
 *
 * 交互刻意做成「手动刷新」，因为没有别的好办法：
 *  - 打开 App 不会自动登录（不该把密码当常驻凭据反复使用，教务也会因为频繁登录限流）；
 *  - 用户想更新时点「同步」→ 输验证码 → 一次抓考试 / 成绩 / 班级课表 / 个人课表 → 存本地。
 *
 * v5.9.4：个人课表也一起抓了并直接写进课表模块（[ScheduleStore.importFromEdu]），
 * 课表页不再需要「从教务系统导入课表」按钮。
 *
 * 账号密码只在用户明确打开「同意保存学号和密码」开关后才写进 Keystore（[ZfCredentials]）；
 * 不保存就每次都手输，绝无静默落盘。
 */
@Composable
fun EduSyncScreen(
    onBack: () -> Unit,
    onSynced: (EduSnapshot) -> Unit,
) {
    // v5.9.5：页面常驻，切到别的 Tab 后不能再抢返回键
    BackHandler(enabled = com.campusglass.ui.motion.LocalTabActive.current, onBack = onBack)

    // v6.9：课表备份入口搬到这类（课表页那条「从备份恢复」条幅撤了，用户要求放进同步界面）
    var showBackup by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 2.dp, end = 12.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text(
                    "同步教务数据",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showBackup = true }) { Text("备份") }
            }
            HorizontalDivider()
            SyncBody(onSynced, onOpenBackup = { showBackup = true })
        }
    }
    if (showBackup) ScheduleBackupDialog(onDismiss = { showBackup = false })
}

@Composable
private fun SyncBody(onSynced: (EduSnapshot) -> Unit, onOpenBackup: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = remember { ZfCredentials.load(context) }

    var siteIdx by rememberSaveable {
        mutableIntStateOf((saved?.siteIndex ?: 0).coerceIn(0, ZfsoftClient.SITES.size - 1))
    }
    var studentId by rememberSaveable { mutableStateOf(saved?.studentId.orEmpty()) }
    var password by rememberSaveable { mutableStateOf(saved?.password.orEmpty()) }
    // 「同意保存账号密码」：已有保存记录时开关为开，反映现状；首次默认关，必须用户主动打开
    var rememberMe by rememberSaveable { mutableStateOf(saved != null) }
    var editing by rememberSaveable { mutableStateOf(saved == null) }
    var code by rememberSaveable { mutableStateOf("") }
    var captcha by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var done by remember { mutableStateOf<EduSnapshot?>(null) }
    var warnings by remember { mutableStateOf<List<String>>(emptyList()) }
    // v5.9.4：本轮同步写进课表的时段数（-1 表示写失败，0 表示教务没给出课表）
    var doneCourses by remember { mutableIntStateOf(0) }
    var doneScheduleNote by remember { mutableStateOf<String?>(null) }
    // 教务「先完成教学评价」拦截：整轮都抓不到成绩/培养计划等页时，结果页顶部要说清原因
    var doneEval by remember { mutableStateOf(false) }
    // v6.9：本机课表非空且从没手动备份过时，点「同步」先问一句（不自动备份）
    var showOverwriteWarn by remember { mutableStateOf(false) }

    var session by remember { mutableStateOf(ZfsoftClient.Session(ZfsoftClient.SITES[siteIdx])) }

    fun refreshCaptcha(clearError: Boolean = true) {
        busy = true
        if (clearError) error = ""
        status = "正在连接教务系统…"
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { session.loadLoginPage() }
                val bmp = withContext(Dispatchers.Default) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?.let { CaptchaImage.enhance(it) }
                        ?.asImageBitmap()
                }
                captcha = bmp
                code = ""
                status = ""
                if (bmp == null) error = "验证码图片没解开，点图片重新加载"
            } catch (e: ZfsoftException) {
                error = e.message ?: "连接教务系统失败"
                status = ""
            } catch (e: Exception) {
                error = "连不上教务系统：校外访问可能需要连校园网或学校 VPN"
                status = ""
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(siteIdx) {
        session = ZfsoftClient.Session(ZfsoftClient.SITES[siteIdx])
        refreshCaptcha()
    }

    fun submit() {
        if (busy) return
        if (studentId.isBlank() || password.isBlank() || code.isBlank()) {
            error = "学号、密码、验证码都要填"
            return
        }
        busy = true
        error = ""
        status = "正在登录…"
        scope.launch {
            try {
                val name = withContext(Dispatchers.IO) { session.login(studentId, password, code) }
                status = "登录成功，正在读取考试 / 补考 / 成绩 / 等级考试 / 调停课 / 培养计划 / 课表…"
                val outcome = withContext(Dispatchers.IO) { EduSync.sync(session, studentId, name) }
                val snapshot = outcome.result.snapshot

                // 课表：解析出课程就整表替换（v6.9 起不再自动备份，回滚靠用户手动备份的那份）
                val imported = if (outcome.courses.isNotEmpty()) {
                    withContext(Dispatchers.IO) { ScheduleStore.importFromEdu(context, outcome.courses) }
                } else {
                    0
                }

                // 登录确实成功了才保存凭据（能到这一步就说明验证码没错）
                if (rememberMe) {
                    ZfCredentials.save(context, studentId.trim(), password, siteIdx)
                } else {
                    ZfCredentials.clear(context)
                }

                // 一页都没抓到、课表也没解析出东西时不要覆盖旧数据（宁可留着上次的）
                if (snapshot.isEmpty && imported == 0 && outcome.scheduleNote == null) {
                    status = ""
                    busy = false
                    refreshCaptcha(clearError = false)
                    error = outcome.failedPages.firstOrNull()
                        ?: "四页都连上了，但教务里还没有本学期的考试 / 成绩 / 课表数据"
                    return@launch
                }

                if (!snapshot.isEmpty) EduStore.save(context, snapshot)
                warnings = outcome.result.warnings + outcome.failedPages
                doneCourses = imported
                doneScheduleNote = outcome.scheduleNote
                doneEval = outcome.evalRequired
                status = ""
                busy = false
                done = snapshot
            } catch (e: ZfsoftException) {
                status = ""
                busy = false
                refreshCaptcha(clearError = false)
                error = e.message ?: "同步失败"
            } catch (e: Exception) {
                status = ""
                busy = false
                error = "同步失败：" + (e.message ?: "网络异常")
            }
        }
    }

    val doneSnapshot = done
    if (doneSnapshot != null) {
        SyncDone(
            snapshot = doneSnapshot,
            warnings = warnings,
            courses = doneCourses,
            scheduleNote = doneScheduleNote,
            evalRequired = doneEval,
            onOk = { onSynced(doneSnapshot) },
            onAgain = { done = null; refreshCaptcha() },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // v6.2：同步页是全屏二级页，底栏照样盖在它下面；底部留白必须让出玻璃条高度，
            // 否则「同步」按钮滚到底会被遮住一半。
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomBarPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "登录一次教务，把考试安排、补考与等级考试、成绩、实践课、调停课与培养计划一起读到本机。只读取，不改动教务里的任何数据。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!editing && studentId.isNotBlank()) {
            // 已保存账号：日常路径只让用户输验证码
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("学号 ${maskId(studentId)}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        ZfsoftClient.SITES.getOrNull(siteIdx)?.label.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { editing = true }) { Text("更换账号") }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZfsoftClient.SITES.forEachIndexed { i, site ->
                    FilterChip(
                        selected = siteIdx == i,
                        onClick = { if (!busy) siteIdx = i },
                        label = { Text(site.label) },
                    )
                }
            }
            OutlinedTextField(
                value = studentId,
                onValueChange = { studentId = it.trim() },
                label = { Text("学号") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码") },
                singleLine = true,
                // 必须声明成 Password 类型：Compose 会把它翻译成 EditorInfo 的
                // TYPE_TEXT_VARIATION_PASSWORD，系统（MIUI/OriginOS/鸿蒙等）的安全键盘
                // 只认这个 inputType —— 不写的话弹出的是普通输入法，还可能带联想/词库记忆。
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = code,
                onValueChange = { v -> code = v.filter { c -> !c.isWhitespace() }.take(6) },
                label = { Text("验证码") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            CaptchaBox(captcha = captcha, busy = busy, onRefresh = { refreshCaptcha() })
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Switch(checked = rememberMe, onCheckedChange = { rememberMe = it })
            Column(Modifier.weight(1f)) {
                Text("同意保存学号和密码", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (rememberMe) "用系统 Keystore 加密存在本机，下次只需输入验证码"
                    else "关闭时每次同步都要重输账号密码",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // v6.9：同步 = 整表覆盖课表，而备份改成手动了 —— 点之前先把话说清楚
        Text(
            "同步会用教务课表整表替换本机课表。想留住现在这份（尤其是手动加过的课），先点右上角「备份」。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val current = ScheduleStore.loadCourses(context)
                    if (current.isNotEmpty() && ScheduleStore.backupInfo(context) == null) {
                        showOverwriteWarn = true
                    } else {
                        submit()
                    }
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) {
                Text("同步")
            }
            OutlinedButton(onClick = { refreshCaptcha() }, enabled = !busy) { Text("换验证码") }
        }

        if (showOverwriteWarn) {
            val currentCount = ScheduleStore.loadCourses(context).size
            AlertDialog(
                onDismissRequest = { showOverwriteWarn = false },
                title = { Text("先备份课表再同步？") },
                text = {
                    Text(
                        "本机课表现在有 $currentCount 个时段，还从来没备份过。" +
                            "同步会用教务课表把它整表换掉 —— 手动加的课、改过的教室都会没有。",
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showOverwriteWarn = false; submit() }) { Text("直接同步") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { showOverwriteWarn = false; onOpenBackup() }) { Text("先备份") }
                        TextButton(onClick = { showOverwriteWarn = false }) { Text("取消") }
                    }
                },
            )
        }

        if (busy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    status.ifBlank { "处理中…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (error.isNotBlank()) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Text(
            "验证码看不清就点图片换一张。同步只在你点「同步」时发生，App 不会在后台自己登录。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 验证码按整数倍物理像素放大，非整数倍会把笔画拉变形（读错字） */
@Composable
private fun CaptchaBox(
    captcha: ImageBitmap?,
    busy: Boolean,
    onRefresh: () -> Unit,
) {
    val box = if (captcha == null) {
        Modifier.size(width = 240.dp, height = 90.dp)
    } else {
        with(LocalDensity.current) {
            val target = 232.dp.toPx()
            val k = (target / captcha.width).toInt().coerceAtLeast(2)
            Modifier.size(width = (captcha.width * k).toDp(), height = (captcha.height * k).toDp())
        }
    }
    Box(box.clickable(enabled = !busy) { onRefresh() }, contentAlignment = Alignment.Center) {
        if (captcha != null) {
            Image(
                bitmap = captcha,
                contentDescription = "验证码，点一下换一张",
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                if (busy) "加载中…" else "点这里加载",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** 同步完成后的结果摘要 */
@Composable
private fun SyncDone(
    snapshot: EduSnapshot,
    warnings: List<String>,
    courses: Int,
    scheduleNote: String?,
    evalRequired: Boolean,
    onOk: () -> Unit,
    onAgain: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // v6.2：同步页是全屏二级页，底栏照样盖在它下面；底部留白必须让出玻璃条高度，
            // 否则「同步」按钮滚到底会被遮住一半。
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomBarPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("同步完成", style = MaterialTheme.typography.titleMedium)
        Text(
            EduFormat.syncTime(snapshot.syncedAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 评教拦截：教务把成绩 / 培养计划 / 班级课表附表 / 等级考试 / 个人信息全挡在一个
        // 「请先完成教学评价」的脚本页后面（HTTP 200、214 字节）。这不是网络或解析问题，
        // 用户唯一能做的是去教务把评教做完，所以放在最上面用错误色说清楚。
        if (evalRequired) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "教务要求先完成教学评价",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        "成绩、培养计划、实践课、调停课、等级考试、个人信息这几页现在都被教务挡着。" +
                            "用浏览器登录教务，在「信息查询 / 学生教学评价」里把本学期课程评完，" +
                            "再回来同步一次就全有了。考试安排和课表不受影响，已经在下面了。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatLine("考试安排", "${snapshot.exams.size} 场")
                StatLine("补考安排", "${snapshot.retakes.size} 场")
                StatLine("成绩记录", "${snapshot.grades.size} 条")
                StatLine("等级考试", "${snapshot.levels.size} 门")
                if (snapshot.termLabel.isNotBlank()) StatLine("成绩学期", snapshot.termLabel)
                StatLine("实践课", "${snapshot.practice.size} 门")
                StatLine("调停补课", "${snapshot.adjusts.size} 条")
                StatLine("培养计划", "${snapshot.plan.size} 门")
                if (snapshot.clazz.isNotBlank()) StatLine("行政班", snapshot.clazz)
                StatLine(
                    "课表",
                    when {
                        courses > 0 -> "$courses 个时段（已替换本机课表）"
                        courses < 0 -> "没写进去，课表保持原样"
                        else -> "教务没给出，课表保持原样"
                    },
                )
            }
        }

        if (scheduleNote != null) {
            Text(
                "课表：" + scheduleNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (warnings.isNotEmpty()) {
            Text("部分内容没读到：", style = MaterialTheme.typography.bodySmall)
            warnings.forEach { w ->
                Text(
                    "· " + w,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOk, modifier = Modifier.weight(1f)) { Text("完成") }
            OutlinedButton(onClick = onAgain, modifier = Modifier.weight(1f)) { Text("再同步一次") }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 学号打码：首尾各留两位 */
internal fun maskId(id: String): String {
    val t = id.trim()
    if (t.length <= 4) return "*".repeat(t.length)
    val stars = (t.length - 4).coerceAtMost(6)
    return t.take(2) + "*".repeat(stars) + t.takeLast(2)
}

/**
 * v6.9：课表备份面板（从课表页搬到同步页；用户要求「恢复备份课表按钮放在同步界面内」）。
 *
 * 备份只在本机：用户点「备份当前课表」才写一份，记下时间；同步替换课表前不再自动备份，
 * 所以「上一次备份」就是用户自己认可的那一版。
 */
@Composable
private fun ScheduleBackupDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    // 备份/恢复后 ++ 这个版本号，让面板里的条数与时间立刻刷新
    var rev by remember { mutableIntStateOf(ScheduleStore.rev.intValue) }
    val courseCount = remember(rev) { ScheduleStore.loadCourses(context).size }
    val info = remember(rev) { ScheduleStore.backupInfo(context) }
    var confirmRestore by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("课表备份") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("当前课表：$courseCount 个时段")
                Text(
                    if (info == null) {
                        "上次备份：从未备份"
                    } else {
                        "上次备份：${backupTimeText(info.at)} · ${info.source} · ${info.count} 个时段"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "备份只存在本机。同步教务之前想留住现在的课表，先在这里备份一份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = ScheduleStore.backupNow(context)
                Toast.makeText(
                    context,
                    if (n < 0) "课表是空的，没什么可备份" else "已备份 $n 个时段",
                    Toast.LENGTH_SHORT,
                ).show()
                if (n > 0) rev++
            }) { Text("备份当前课表") }
        },
        dismissButton = {
            Row {
                TextButton(enabled = info != null, onClick = { confirmRestore = true }) { Text("从备份恢复") }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("从备份恢复课表？") },
            text = {
                Text("将用备份替换当前 $courseCount 个时段的课表。当前课表会再存一份备份，恢复错了还能回来。")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    val n = ScheduleStore.restoreBackup(context)
                    Toast.makeText(
                        context,
                        if (n < 0) "没有可用的备份" else "已恢复备份（$n 个时段）",
                        Toast.LENGTH_SHORT,
                    ).show()
                    if (n >= 0) rev++
                }) { Text("确定恢复") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("取消") }
            },
        )
    }
}

/** 备份时间文案；v6.9 之前写的旧备份没有时间戳，别显示成 1970 年 */
private fun backupTimeText(at: Long): String {
    if (at <= 0L) return "时间未知"
    return java.time.Instant.ofEpochMilli(at)
        .atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm"))
}
