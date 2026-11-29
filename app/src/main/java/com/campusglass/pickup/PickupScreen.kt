package com.campusglass.pickup

import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.campusglass.ui.motion.LocalBottomBarInset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.campusglass.ui.glass.AcrylicCard

/**
 * 取件身份码直达页（v5.9 重写）。
 *
 * 原来的「快递单号查询 + 查询历史」已整体移除：免费数据源不稳定，查一次要重试好几次，
 * 在驿站现场真正要的只是「亮身份码」这一步，所以这页只做一键跳转。
 *
 * 交互：点 = 按回退链打开；长按 = 改写这个入口的链接（App 更新后链接失效时用），
 * 改过的链接只存本机 SharedPreferences，随时可以「恢复默认」。
 */
@Composable
fun PickupScreen() {
    val context = LocalContext.current

    // 一次算好「装没装」，别把 packageManager 调用放进重组里
    val installed: Map<String, Boolean> = remember {
        PickupLinks.entries.associate { it.key to AppJump.isInstalled(context, it.pkg) }
    }

    var editing by remember { mutableStateOf<PickupEntry?>(null) }
    var draft by remember { mutableStateOf("") }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 16.dp,
                        bottom = 16.dp + LocalBottomBarInset.current,
                    ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "在驿站取件要亮身份码。这里一键跳到对应 App 的码页面，不用一层层点。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            )
        }

        items(PickupLinks.entries, key = { it.key }) { entry ->
            EntryCard(
                entry = entry,
                installed = installed[entry.key] == true,
                onOpen = { AppJump.open(context, entry) },
                onLongPress = {
                    editing = entry
                    draft = AppJump.customUris(context, entry.key).joinToString("\n")
                },
            )
        }

        item {
            Text(
                "这些是各 App 的内部页面地址，App 更新后可能失效。失效了就长按对应按钮换个链接，" +
                    "改过的链接只存在本机。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
        }
    }

    val editingEntry = editing
    if (editingEntry != null) {
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("改写「${editingEntry.title}」链接") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "把新的跳转链接粘贴进来，一行一条（多条会依次尝试）。留空保存等于恢复默认。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                        minLines = 3,
                        placeholder = { Text("例如 taobao://… 或 https://…") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AppJump.saveCustomUris(context, editingEntry.key, draft)
                    editing = null
                    Toast.makeText(
                        context,
                        if (draft.isBlank()) "已恢复默认链接" else "已保存，下次点击就用新链接",
                        Toast.LENGTH_SHORT,
                    ).show()
                }) { Text("保存") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        AppJump.resetCustom(context, editingEntry.key)
                        draft = ""
                        Toast.makeText(context, "已恢复默认链接", Toast.LENGTH_SHORT).show()
                    }) { Text("恢复默认") }
                    TextButton(onClick = { editing = null }) { Text("取消") }
                }
            },
        )
    }
}

/** 单个入口：一行标题 + 一行小字，右侧标「打开 / 网页」 */
@Composable
private fun EntryCard(
    entry: PickupEntry,
    installed: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    AcrylicCard(
        Modifier
            .fillMaxWidth()
            .pointerInput(entry.key, installed) {
                detectTapGestures(onTap = { onOpen() }, onLongPress = { onLongPress() })
            },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    entry.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                if (!installed) {
                    Text(
                        "未安装，会打开网页",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    )
                }
            }
            Text(
                if (installed) "打开" else "网页",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
