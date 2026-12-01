package com.campusglass.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.campusglass.schedule.ScheduleText
import com.campusglass.ui.glass.AcrylicCard
import com.campusglass.ui.motion.LocalTabActive
import com.campusglass.ui.motion.MotionPrefs
import com.campusglass.ui.motion.motionSpec
import com.campusglass.ui.motion.pressable
import com.campusglass.ui.theme.ThemePrefs
import com.campusglass.widget.WidgetPin
import java.io.File
import android.widget.Toast

/**
 * 设置页的二级页面骨架（v6.6 方案 A）。
 *
 * 设置项越加越多，主页面原本平铺 8 张大卡片，一屏只能看到两张，找东西全靠滑。
 * 现在主页面只留「分组 + 一行摘要」，具体开关都收进这些全屏二级页。
 *
 * 结构与 ChangelogPage 保持一致：全屏 Dialog + 顶部返回 + 可滚动内容。
 */
@Composable
internal fun SettingPage(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 常驻 Tab 里的 BackHandler 会抢按键，只有当前 Tab 可见时才接管返回
    androidx.activity.compose.BackHandler(enabled = LocalTabActive.current, onBack = onClose)
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // 全屏 Dialog 是独立窗口，状态栏图标外观不跟着 Activity 走：
        // 浅色主题下会变成白图标白底（看不见 22:16 / 电池）。这里按背景亮度重新声明一次。
        val view = androidx.compose.ui.platform.LocalView.current
        val lightBg = MaterialTheme.colorScheme.background.luminance() > 0.5f
        androidx.compose.runtime.SideEffect {
            val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            if (window != null) {
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = lightBg
                    isAppearanceLightNavigationBars = lightBg
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
                HorizontalDivider()
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

/** 主页面上的一个分组入口：图标 + 名称 + 当前值摘要 + › */
@Composable
internal fun SettingNavRow(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary.isNotBlank()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
        )
    }
}

// ============================ 外观 ============================

/** 外观：深色模式、亚克力/液态玻璃、主题色、背景图与裁切 */
@Composable
internal fun AppearancePage(onClose: () -> Unit) {
    val context = LocalContext.current
    var showColorPicker by remember { mutableStateOf(false) }
    var showResetBg by remember { mutableStateOf(false) }

    val pickBgImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val file = File(context.filesDir, "bg_image.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                // A3：先校验能解码再报成功
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    file.delete()
                    Toast.makeText(context, "背景设置失败：图片无法解析", Toast.LENGTH_SHORT).show()
                } else {
                    ThemePrefs.setBgImage(context, file.absolutePath)
                    Toast.makeText(context, "背景已更换 ✅（可选裁切方式）", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(context, "背景设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    SettingPage("外观", "深色模式 · 主题色 · 背景", onClose) {
        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🌙 深色模式", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThemePrefs.ThemeMode.entries.toList()) { m ->
                        FilterChip(
                            selected = ThemePrefs.themeMode.value == m,
                            onClick = { ThemePrefs.setThemeMode(context, m) },
                            label = {
                                Text(
                                    when (m) {
                                        ThemePrefs.ThemeMode.SYSTEM -> "跟随系统"
                                        ThemePrefs.ThemeMode.LIGHT -> "浅色"
                                        ThemePrefs.ThemeMode.DARK -> "深色"
                                    }
                                )
                            },
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable {
                        ThemePrefs.setAcrylic(context, !ThemePrefs.acrylicEnabled.value)
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "全局亚克力效果（需自定义背景）",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = ThemePrefs.acrylicEnabled.value,
                        onCheckedChange = { ThemePrefs.setAcrylic(context, it) },
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clickable {
                        ThemePrefs.setLiquidGlass(context, !ThemePrefs.liquidGlassEnabled.value)
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "底栏液态玻璃（实时模糊 / 选中胶囊）",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = ThemePrefs.liquidGlassEnabled.value,
                        onCheckedChange = { ThemePrefs.setLiquidGlass(context, it) },
                    )
                }
            }
        }

        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🎯 主题色", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        ColorDot(
                            color = MaterialTheme.colorScheme.primary,
                            label = "系统",
                            selected = ThemePrefs.themeColorIndex.value == 0,
                        ) { ThemePrefs.setColorIndex(context, 0) }
                    }
                    items(ThemePrefs.THEME_COLORS.size) { i ->
                        val (label, color) = ThemePrefs.THEME_COLORS[i]
                        ColorDot(
                            color = com.campusglass.ui.theme.adjustColorStyle(color),
                            label = label,
                            selected = ThemePrefs.themeColorIndex.value == i + 1,
                        ) { ThemePrefs.setColorIndex(context, i + 1) }
                    }
                }
                OutlinedButton(onClick = { showColorPicker = true }) {
                    Text("🎨 调色盘自定义" + if (ThemePrefs.themeColorIndex.value == 8) "（当前生效）" else "")
                }
            }
        }

        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🎨 软件背景", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            pickBgImage.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("选择背景图") }
                    OutlinedButton(
                        onClick = { showResetBg = true },
                        modifier = Modifier.weight(1f),
                    ) { Text("恢复默认") }
                }
                Text("裁切方式（按屏幕尺寸）", style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThemePrefs.BgCrop.entries.toList()) { c ->
                        FilterChip(
                            selected = ThemePrefs.bgCropMode.value == c,
                            onClick = { ThemePrefs.setBgCrop(context, c) },
                            label = {
                                Text(
                                    when (c) {
                                        ThemePrefs.BgCrop.CENTER -> "居中"
                                        ThemePrefs.BgCrop.TOP -> "顶部"
                                        ThemePrefs.BgCrop.BOTTOM -> "底部"
                                        ThemePrefs.BgCrop.FIT_WIDTH -> "适应宽度"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                }
                Text(
                    "已按当前设备屏幕比例裁切铺满，立即生效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }
    }

    if (showColorPicker) ColorPickerDialog(onDismiss = { showColorPicker = false })
    if (showResetBg) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showResetBg = false },
            title = { Text("恢复默认背景？") },
            text = { Text("将移除自定义背景图并删除本机图片文件，确定吗？") },
            confirmButton = {
                TextButton(onClick = {
                    val oldPath = ThemePrefs.bgImagePath.value
                    ThemePrefs.setBgImage(context, "")
                    runCatching { if (oldPath.isNotBlank()) File(oldPath).delete() }
                    showResetBg = false
                    Toast.makeText(context, "已恢复默认背景并清理图片", Toast.LENGTH_SHORT).show()
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showResetBg = false }) { Text("取消") } },
        )
    }
}

// ============================ 课表 ============================

/**
 * 课表：字号（连续滑杆 + 预设）、格子显示内容、是否显示周末、节次时间。
 *
 * 字号这块是 v6.6 的重点：用户反馈「字被裁掉」+ 想自己定字号。
 * 滑杆范围就是 [ScheduleText.MIN_SP]~[ScheduleText.MAX_SP]，下面有实时预览，
 * 不用退回课表页面试。
 */
@Composable
internal fun ScheduleSettingPage(onClose: () -> Unit) {
    val context = LocalContext.current
    var showTimeDialog by remember { mutableStateOf(false) }
    val fontSp = ThemePrefs.scheduleFontSp.value

    SettingPage("课表", "字号 · 显示内容 · 节次时间", onClose) {
        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("课表字号", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(
                        formatSp(fontSp),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = fontSp,
                    onValueChange = { ThemePrefs.setScheduleFontSp(context, it) },
                    valueRange = ScheduleText.MIN_SP..ScheduleText.MAX_SP,
                    steps = 15,   // 8~16 每 0.5 一档，共 17 个位置
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    listOf("小" to 9f, "标准" to 10f, "大" to 13f).forEach { pair ->
                        FilterChip(
                            selected = fontSp == pair.second,
                            onClick = { ThemePrefs.setScheduleFontSp(context, pair.second) },
                            label = { Text(pair.first, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { ThemePrefs.setScheduleFontSp(context, ScheduleText.DEFAULT_SP) }) {
                        Text("默认", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(
                    "字放不下时格子里的字会自动缩小一点，不会把课名裁掉半截。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )

                Text("格子显示内容", style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = ThemePrefs.cellContent.value == ThemePrefs.CellContent.All,
                            onClick = { ThemePrefs.setCellContent(context, ThemePrefs.CellContent.All) },
                            label = { Text("课名 + 地点 + 教师", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = ThemePrefs.cellContent.value == ThemePrefs.CellContent.NameLocation,
                            onClick = { ThemePrefs.setCellContent(context, ThemePrefs.CellContent.NameLocation) },
                            label = { Text("课名 + 地点", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = ThemePrefs.cellContent.value == ThemePrefs.CellContent.NameOnly,
                            onClick = { ThemePrefs.setCellContent(context, ThemePrefs.CellContent.NameOnly) },
                            label = { Text("只显示课名（字更大）", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Text("预览", style = MaterialTheme.typography.bodySmall)
                CellPreview()
            }
        }

        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        ThemePrefs.setShowWeekend(context, !ThemePrefs.showWeekend.value)
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "课表显示周六/周日",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = ThemePrefs.showWeekend.value,
                        onCheckedChange = { ThemePrefs.setShowWeekend(context, it) },
                    )
                }
                OutlinedButton(
                    onClick = { showTimeDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("⏰ 节次时间设置 / 每天上课节数 / 学期起始日") }
            }
        }
    }

    if (showTimeDialog) PeriodTimesDialog(onDismiss = { showTimeDialog = false })
}

/** 8.0 -> "8 sp"，9.5 -> "9.5 sp" */
private fun formatSp(sp: Float): String =
    if (sp % 1f == 0f) sp.toInt().toString() + " sp" else sp.toString() + " sp"

/** 课表格子的实时预览：改字号/内容时立刻看到效果 */
@Composable
private fun CellPreview() {
    val fontSp = ThemePrefs.scheduleFontSp.value
    val mode = ThemePrefs.cellContent.value
    val showLoc = mode != ThemePrefs.CellContent.NameOnly
    val showTeacher = mode == ThemePrefs.CellContent.All
    val subSp = ScheduleText.subSp(fontSp)
    Card(
        Modifier.fillMaxWidth().height((ScheduleText.rowHeightDp(fontSp) + 10).dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF8FA8FF)),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                "高等数学A1",
                fontSize = fontSp.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = ScheduleText.lineHeightDp(fontSp).sp,
                color = Color.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (showLoc) {
                Text(
                    "厚德B106",
                    fontSize = subSp.sp,
                    color = Color.Black.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showTeacher) {
                Text(
                    "吴金华",
                    fontSize = subSp.sp,
                    color = Color.Black.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ============================ 动效 ============================

/** 动效：速度 / 按压 / Tab 切换 / 减少动效 + 实时预览 + 恢复默认 */
@Composable
internal fun MotionSettingPage(onClose: () -> Unit) {
    val context = LocalContext.current
    SettingPage("动效", "速度 · 按压 · Tab 切换", onClose) {
        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "全应用的动效都从这里取参数：底栏进出、Tab 切换、展开收起、按压回弹。改完立即生效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )

                Text("动画速度", style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MotionPrefs.Speed.entries.toList()) { s ->
                        FilterChip(
                            selected = MotionPrefs.speed.value == s,
                            onClick = { MotionPrefs.setSpeed(context, s) },
                            label = { Text(s.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Text("按压反馈", style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MotionPrefs.Press.entries.toList()) { p ->
                        FilterChip(
                            selected = MotionPrefs.press.value == p,
                            onClick = { MotionPrefs.setPress(context, p) },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Text("Tab 切换", style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MotionPrefs.TabStyle.entries.toList()) { t ->
                        FilterChip(
                            selected = MotionPrefs.tabStyle.value == t,
                            onClick = { MotionPrefs.setTabStyle(context, t) },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                MotionSwitchRow(
                    title = "减少动效",
                    desc = "无障碍选项：去掉位移与缩放，只保留短淡入淡出",
                    checked = MotionPrefs.reduceMotion.value,
                ) { MotionPrefs.setReduceMotion(context, it) }

                val m = motionSpec()
                var previewOpen by remember { mutableStateOf(false) }
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(pressedScale = 0.95f) { previewOpen = !previewOpen },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("按一下预览（按住能看到按压反馈）", style = MaterialTheme.typography.bodySmall)
                            Text(
                                if (previewOpen) "▴" else "▾",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = previewOpen,
                            enter = m.revealEnter,
                            exit = m.revealExit,
                        ) {
                            Text(
                                "展开 / 收起就是这个手感；底栏进出、Tab 切换、各处折叠都用同一套令牌。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { MotionPrefs.reset(context) },
                    enabled = !MotionPrefs.isDefault(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("恢复默认动效") }
            }
        }
    }
}

// ============================ 桌面小部件 ============================

/**
 * 桌面小部件：两个部件各一行，能一键唤起系统「添加到桌面」；不支持时给手动指路。
 * 文案里明说「部分系统支持拉伸」（用户要求）。
 *
 * v6.6.1：取件身份码不再拆横条/竖条两个部件 —— 淘宝和拼多多合进同一个 2x1 里，只此一个尺寸。
 */
@Composable
internal fun WidgetSettingPage(onClose: () -> Unit) {
    SettingPage("桌面小部件", "今日课表 · 取件身份码", onClose) {
        Text(
            "把常用信息放到桌面，不用打开 App 也能看。点「添加到桌面」会唤起系统的确认框；" +
                "\n\n⚠️ 部分定制系统 / 第三方桌面调用这个接口后什么都不会弹（App 侧感知不到），" +
                "这不是坏了 —— 直接按页面最下面「手动添加」的三步走就行，效果一样。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
        )

        WidgetCard(
            title = "今日课表",
            summary = "今天的课 + 每日一句，可切换明天；2x2 起",
            extra = "部分系统支持把小部件边缘拖大，拉伸后一屏能多显示几节课。",
            kind = WidgetPin.KIND_TODAY,
        )
        WidgetCard(
            title = "取件身份码",
            summary = "2x1，横着时左淘宝右拼多多，各自直达取件码",
            extra = "桌面把格子摆成竖长时，会自动改成淘宝在上、拼多多在下，不留大片空白。",
            kind = WidgetPin.KIND_CODE,
        )

        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("手动添加（所有桌面都适用）", style = MaterialTheme.typography.titleSmall)
                Text(
                    "1. 回到桌面，长按空白处（部分系统是双指捏合）\n" +
                        "2. 点「小部件 / 小组件」\n" +
                        "3. 找到「农小助」，把要的拖到桌面\n\n" +
                        "· 部分系统上要长按小部件才能强制刷新课表\n" +
                        "· 取件身份码小部件不刷新也不耗电（内容是固定的）",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun WidgetCard(title: String, summary: String, extra: String, kind: String) {
    val context = LocalContext.current
    // v6.6.2：一键添加失败（桌面不支持，或实现了接口却静默不弹）时弹出手动步骤，
    // 不再只给一闪而过的 Toast —— 那种提示来不及看完，用户只会觉得「点了没反应」。
    var showManual by remember { mutableStateOf(false) }
    AcrylicCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(summary, style = MaterialTheme.typography.bodySmall)
            Text(
                extra,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
            Button(
                onClick = { if (!WidgetPin.request(context, kind)) showManual = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("添加到桌面") }
            Text(
                "没弹出确认框？按「手动添加」三步走即可。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
        }
    }

    if (showManual) {
        AlertDialog(
            onDismissRequest = { showManual = false },
            title = { Text("手动添加「${WidgetPin.displayName(kind)}」") },
            text = {
                Text(
                    WidgetPin.MANUAL_STEPS +
                        "\n\n· 部分系统上要长按小部件才能强制刷新课表\n" +
                        "· 取件身份码小部件内容是固定的，不刷新也不耗电",
                )
            },
            confirmButton = { TextButton(onClick = { showManual = false }) { Text("知道了") } },
        )
    }
}
