package com.campusglass.ui.daily

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.campusglass.bus.BusScreen
import com.campusglass.pickup.PickupScreen
import com.campusglass.ui.widgets.ScreenHeader

/**
 * 日常页的深链落点：小部件/首页卡片把 "bus" / "pickup" 映射到本页时，
 * 用它指定进来先显示哪一段；null = 沿用用户上次停留的那段。
 */
object DailyNav {
    // v5.9：取件挪到前面（用户要求与公交对调），默认落在第一段
    const val SEG_PICKUP = 0
    const val SEG_BUS = 1

    var pendingSegment: Int? = null
}

/**
 * 日常页（v5.7）：公交 + 快递合成一页，页内分段切换。
 *
 * 为什么不拆成两个 Tab：这两件事都不是每天必看，却都占了底栏一格；
 * 合成后底栏四项，标题层级也更清楚（日常 → 取件 / 公交）。
 */
@Composable
fun DailyScreen() {
    var seg by rememberSaveable { mutableIntStateOf(DailyNav.pendingSegment ?: DailyNav.SEG_PICKUP) }

    // 深链只生效一次，之后用户手动切段就按自己的选择走
    LaunchedEffect(Unit) { DailyNav.pendingSegment = null }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("日常")
        SegmentTabs(selected = seg, onSelect = { seg = it })
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (seg) {
                DailyNav.SEG_PICKUP -> PickupScreen()
                else -> BusScreen(showHeader = false)
            }
        }
    }
}

/** 玻璃风格分段条：两段等宽，选中底色跟随主色轻微着色 */
@Composable
private fun SegmentTabs(selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    val items: List<Pair<String, ImageVector>> = listOf(
        // 取件段现在只做「身份码直达」，不再是快递查询（v5.9 起），标签跟着改口；排在公交前面
        "取件" to Icons.Filled.QrCodeScanner,
        "公交" to Icons.Filled.DirectionsBus,
    )

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEachIndexed { i, (label, icon) ->
                val on = i == selected
                // 颜色动画用 tween：motionSpec().fluid 是 Float 的弹簧规格，颜色通道上不通用
                val bg by animateColorAsState(
                    targetValue = if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                    animationSpec = tween(180),
                    label = "segBg",
                )
                val fg by animateColorAsState(
                    targetValue = if (on) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "segFg",
                )
                Row(
                    Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(bg)
                        .selectable(selected = on, role = Role.Tab) { onSelect(i) }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = fg)
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
                }
            }
        }
    }
}
