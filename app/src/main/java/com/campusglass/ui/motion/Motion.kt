package com.campusglass.ui.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * 动效令牌（v5.5 起真正生效的唯一动效来源，且**由用户决定手感**）。
 *
 * 手感目标：HyperOS / Material 3 的"流体"动效——偏低阻尼 + 中等刚度的弹簧，
 * 位移用弹簧、透明度用短 tween，跟手（按下就动）而不是等动画播完。
 *
 * 约定（改界面时照抄，别再手写毫秒）：
 * 1. 位移 / 尺寸 / 缩放 → 弹簧：[MotionSpec.fluid]、[MotionSpec.press]、[MotionSpec.navigate]
 * 2. 透明度 / 颜色 → tween：[MotionSpec.fadeThrough]、[MotionSpec.quick]
 * 3. 页面切换统一用 [MotionSpec.tabEnter] / [MotionSpec.tabExit]（fade-through，不做横向滑动）
 * 4. 展开 / 收起统一用 [MotionSpec.revealEnter] / [MotionSpec.revealExit]
 * 5. 可点卡片 / 按钮统一用 [pressable]（按下缩到 0.96 + 松手弹回）
 *
 * 取值来自 [MotionPrefs]（设置页可调），所以**不要在 composable 外缓存**：
 * 每次组合用 `val m = motionSpec()` 现取，用户改完设置立刻生效。
 *
 * 系统"动画时长缩放"（开发者选项 / 无障碍）由 Compose 的 MotionDurationScale 叠加缩放；
 * 用户打开「减少动效」时，本文件会把位移/缩放全部换成长度≈0 的淡入淡出。
 */
@Immutable
data class MotionSpec(
    /** 通用位移 / 缩放弹簧 */
    val fluid: SpringSpec<Float>,
    /** 按压松手回弹 */
    val press: SpringSpec<Float>,
    /** 大块内容位移（详情页进出） */
    val navigate: SpringSpec<Float>,
    /** 整块内容淡入淡出 */
    val fadeThrough: TweenSpec<Float>,
    /** 短促微动效 */
    val quick: TweenSpec<Float>,
    val tabEnter: EnterTransition,
    val tabExit: ExitTransition,
    val barEnter: EnterTransition,
    val barExit: ExitTransition,
    val revealEnter: EnterTransition,
    val revealExit: ExitTransition,
    /** 按压反馈是否启用（「关闭」或「减少动效」时为 false） */
    val pressEnabled: Boolean,
    /** 按压强度倍率，用于把各处的 0.96 / 0.93 放大或缩小 */
    val pressStrength: Float,
    /** 减少动效：装饰性动画（课表 Crossfade、FAB 缩放、色点放大）应由调用方跳过 */
    val reduceMotion: Boolean,
)

/** 各档速度下统一的时长换算：慢 = 更长，快 = 更短，并夹在 40..1200 ms 之间 */
internal fun dur(base: Int, speed: Float): Int = (base / speed).roundToInt().coerceIn(40, 1200)

/** 弹簧刚度随速度平方缩放（时间缩短一半 = 刚度 ×4） */
private fun stiffness(base: Float, speed: Float): Float =
    (base * speed * speed).coerceIn(40f, 6000f)

/**
 * 按用户偏好构造一组令牌。纯函数、无副作用，方便预览与单测。
 *
 * @param speed 播放速度倍率（0.55 / 0.8 / 1.0 / 1.35）
 * @param pressStrength 按压强度（0 关闭 / 1 标准 / 1.8 明显）
 * @param tabFade Tab 切换是否做淡入淡出（false = 瞬切）
 * @param reduceMotion 减少动效（无障碍）
 *
 * v5.9.4：删掉 barAutoHide。底栏是液态玻璃悬浮条，收起等于藏掉整块导航；
 * 实测用户一旦收起就找不到入口，索性让它常驻。
 */
fun buildMotionSpec(
    speed: Float = 1f,
    pressStrength: Float = 1f,
    tabFade: Boolean = true,
    reduceMotion: Boolean = false,
): MotionSpec {
    val s = speed.coerceIn(0.3f, 3f)

    // 减少动效：所有过渡退化成 100ms 内的淡入淡出，不位移、不缩放、不回弹
    if (reduceMotion) {
        val fast = tween<Float>(durationMillis = 110, easing = FastOutSlowInEasing)
        return MotionSpec(
            fluid = spring(dampingRatio = 1f, stiffness = 1200f),
            press = spring(dampingRatio = 1f, stiffness = 1200f),
            navigate = spring(dampingRatio = 1f, stiffness = 1200f),
            fadeThrough = fast,
            quick = tween<Float>(durationMillis = 80, easing = FastOutSlowInEasing),
            tabEnter = fadeIn(tween(dur(110, s), easing = FastOutSlowInEasing)),
            tabExit = fadeOut(tween(dur(80, s), easing = FastOutSlowInEasing)),
            barEnter = fadeIn(tween(dur(100, s), easing = FastOutSlowInEasing)),
            barExit = fadeOut(tween(dur(80, s), easing = FastOutSlowInEasing)),
            revealEnter = fadeIn(tween(dur(100, s), easing = FastOutSlowInEasing)),
            revealExit = fadeOut(tween(dur(80, s), easing = FastOutSlowInEasing)),
            pressEnabled = false,
            pressStrength = 0f,
            reduceMotion = true,
        )
    }

    return MotionSpec(
        fluid = spring(dampingRatio = 0.85f, stiffness = stiffness(300f, s)),
        press = spring(dampingRatio = 0.55f, stiffness = stiffness(560f, s)),
        navigate = spring(dampingRatio = 0.9f, stiffness = stiffness(210f, s)),
        fadeThrough = tween<Float>(durationMillis = dur(330, s), easing = FastOutSlowInEasing),
        quick = tween<Float>(durationMillis = dur(175, s), easing = FastOutSlowInEasing),

        // v5.9.5 Tab 切换：只做一次 130ms 的淡入，旧页 60ms 走掉。
        // 原来是 40ms 延迟 + 220ms 淡入 + 从 0.97 放大 + 上浮 1/90 高度：三个动画叠在一起，
        // 新页面在 delay 里根本不出现，看上去就是「等动画播完才出内容」，点了没反应。
        // 底栏 Tab 的语义是「换内容」不是「演出」，越快落地越好。
        tabEnter = if (!tabFade) {
            EnterTransition.None
        } else {
            fadeIn(tween(dur(130, s), easing = FastOutSlowInEasing))
        },
        tabExit = if (!tabFade) {
            ExitTransition.None
        } else {
            fadeOut(tween(dur(60, s), easing = FastOutSlowInEasing))
        },

        // 底栏 / 横幅：弹簧，从屏幕边缘带阻尼进出
        barEnter = slideInVertically(
            spring(
                dampingRatio = 0.86f,
                stiffness = stiffness(330f, s),
                visibilityThreshold = IntOffset.VisibilityThreshold,
            ),
        ) { height -> height } + fadeIn(tween(dur(160, s))),
        barExit = slideOutVertically(
            spring(
                dampingRatio = 1f,
                stiffness = stiffness(450f, s),
                visibilityThreshold = IntOffset.VisibilityThreshold,
            ),
        ) { height -> height } + fadeOut(tween(dur(140, s))),

        // 展开 / 收起（致谢、支持清单、轨迹…）
        revealEnter = expandVertically(
            animationSpec = spring(dampingRatio = 0.92f, stiffness = stiffness(330f, s)),
            expandFrom = Alignment.Top,
        ) + fadeIn(tween(dur(210, s), easing = FastOutSlowInEasing)),
        revealExit = shrinkVertically(
            animationSpec = spring(dampingRatio = 1f, stiffness = stiffness(430f, s)),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(tween(dur(150, s), easing = FastOutSlowInEasing)),

        pressEnabled = pressStrength > 0.01f,
        pressStrength = pressStrength.coerceIn(0f, 2f),
        reduceMotion = false,
    )
}

/**
 * 当前 Tab 页面是否在前台（v5.9.5）。
 *
 * 底栏内容改成常驻后，藏在后台的页面仍在 composition 里，里面注册的 BackHandler
 * 会继续抢真实返回键 —— 比如学业页开着同步页后切到首页，按返回会去关那个看不见的同步页。
 * 页面内任何返回处理都该加 `enabled = LocalTabActive.current`。
 */
val LocalTabActive = androidx.compose.runtime.compositionLocalOf { true }

/**
 * 悬浮玻璃底栏实际遮住的高度（v6.1）。
 *
 * 底栏是悬浮在内容之上的玻璃条，内容必须能滑到它下面，玻璃背后才有东西可透（见 MainActivity 里
 * 对 Scaffold body 只吃顶部 inset 的说明）。代价是 Scaffold 不再替内容留出底部空间 ——
 * 列表滚到最底下时，最后一项会正好藏在玻璃条后面。
 *
 * 这个值由 MainActivity 在**底栏最外层**量出来（含导航栏 inset、含面板外留白），
 * 所以它是「从屏幕底边到玻璃面板上沿」的真实高度，不同导航方式（手势条 / 三键导航）自动不同。
 *
 * v6.2：页面不要再自己写 `16.dp + LocalBottomBarInset.current`，统一用 [bottomBarPadding]。
 * 呼吸间距只有一处定义，且底栏高度始终是量出来的 —— 任何机型都不靠猜。
 */
val LocalBottomBarInset = androidx.compose.runtime.compositionLocalOf { androidx.compose.ui.unit.Dp(0f) }

/** 内容与玻璃面板之间留的呼吸距离（全应用唯一一处，别在页面里再写数字） */
private val BottomBarBreath = androidx.compose.ui.unit.Dp(16f)

/**
 * 可滚动容器的底部内边距（v6.2）。
 *
 * 用法：`contentPadding = PaddingValues(bottom = bottomBarPadding)`，
 * 或 `Modifier.verticalScroll(...).padding(bottom = bottomBarPadding)`。
 * 滚动到底时最后一行正好落在玻璃面板上方，任何机型、任何导航方式都成立。
 */
val bottomBarPadding: androidx.compose.ui.unit.Dp
    @Composable get() = LocalBottomBarInset.current + BottomBarBreath

/** 默认令牌（无 Provider 时的兜底，等价于「标准」档） */
val DefaultMotionSpec: MotionSpec = buildMotionSpec()

/** 全局动效令牌；由 `rememberMotionSpec()` 在 App 根部提供 */
val LocalMotion = staticCompositionLocalOf { DefaultMotionSpec }

/** 取当前令牌（等价于 LocalMotion.current，语义更顺） */
@Composable
fun motionSpec(): MotionSpec = LocalMotion.current

/** 读用户偏好并构造令牌；偏好一变就重算，整个界面立刻跟着变 */
@Composable
fun rememberMotionSpec(): MotionSpec {
    val speed = MotionPrefs.speed.value.factor
    val press = MotionPrefs.press.value.strength
    val tabFade = MotionPrefs.tabStyle.value == MotionPrefs.TabStyle.FADE
    val reduce = MotionPrefs.reduceMotion.value
    return remember(speed, press, tabFade, reduce) {
        buildMotionSpec(speed, press, tabFade, reduce)
    }
}

/**
 * 可点区域统一手感：按下立即缩到 [pressedScale]（强度受设置页「按压反馈」调节），
 * 松手用弹簧弹回。
 *
 * 替代裸 `Modifier.clickable`：有按下去"有反应"的确认感，但不会像缩放动画那样拖沓
 * （按下用短 tween 跟手，松手才上弹簧）。按压反馈关闭时自动退化为纯 ripple。
 *
 * ⚠️ [onClick] 必须保持**最后一个参数**：否则 `.pressable(0.93f) { tab = t }` 的尾随
 * lambda 会绑到 [onClickLabel] 上（v5.5 改造时实际踩到过，编译器报
 * "No value passed for parameter 'onClick'"）。
 */
@Composable
fun Modifier.pressable(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val motion = LocalMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val strength = motion.pressStrength
    // 强度 1.0 时等于入参；1.8 时缩得更狠；0（关闭）时不动
    val targetScale = if (motion.pressEnabled && pressed && enabled) {
        (1f - (1f - pressedScale) * strength).coerceIn(0.80f, 1f)
    } else {
        1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (targetScale != 1f) {
            tween(durationMillis = dur(90, 1f), easing = FastOutSlowInEasing)
        } else {
            motion.press
        },
        label = "pressScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
}
