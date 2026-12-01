package com.campusglass.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.campusglass.ui.glass.AcrylicCard

/**
 * 「把 XX 放到桌面」的一行提示条（v6.6 课表页首版，v6.6.1 抽成公用）。
 *
 * 为什么只有一行：v6.6 最初做的是带说明和两个按钮的大卡片，实际占掉大半屏内容，
 * 用户反馈「不要老是一大坨在那边」。现在 = 图标 + 一句话 + 「添加」+ 关闭，
 * 点那句话才弹完整的手动添加步骤。
 *
 * 关掉之后由调用方写进 [com.campusglass.widget.WidgetPin] 的 prefs，不再出现；
 * 想找回来去 设置 → 桌面小部件。
 *
 * @param title 一行文案，如「把课表放到桌面」
 * @param helpTitle 点文案后弹窗的标题
 * @param helpText 弹窗正文（手动添加步骤，调用方各自写清楚是哪个小部件）
 * @param icon 左侧小图标
 * @param onAdd 点「添加」，返回 true = 系统确认框已弹出；返回 false = 这套桌面不支持（或静默吃掉请求），
 *   本条会自己弹出手动添加步骤，避免用户点了没反应（v6.6.2）
 * @param onClose 点关闭（调用方负责持久化）
 */
@Composable
fun WidgetPromoBar(
    title: String,
    helpTitle: String,
    helpText: String,
    onAdd: () -> Boolean,
    onClose: () -> Unit,
    icon: ImageVector = Icons.Filled.Widgets,
) {
    var showHelp by rememberSaveable { mutableStateOf(false) }

    AcrylicCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f).clickable { showHelp = true },
            )
            TextButton(
                // v6.6.2：一键添加失败（部分桌面不支持 / 静默无反应）时改成弹手动步骤，
                // 而不是一闪而过的 Toast —— 用户得能照着一步一步加。
                onClick = { if (!onAdd()) showHelp = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) { Text("添加", style = MaterialTheme.typography.labelLarge) }
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "不再显示",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(helpTitle) },
            text = { Text(helpText) },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("知道了") } },
        )
    }
}
