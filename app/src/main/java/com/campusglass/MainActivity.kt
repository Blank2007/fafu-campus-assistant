package com.campusglass
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.border
import androidx.compose.ui.unit.dp
import com.campusglass.ui.edu.EduNav
import com.campusglass.ui.edu.EduScreen
import com.campusglass.ui.daily.DailyNav
import com.campusglass.ui.daily.DailyScreen
import com.campusglass.ui.glass.LocalGlass
import com.campusglass.ui.glass.acrylic
import com.campusglass.ui.glass.glassBackground
import com.campusglass.ui.glass.rememberGlassState
import com.campusglass.ui.home.HomeScreen
import com.campusglass.ui.motion.LocalMotion
import com.campusglass.ui.motion.LocalBottomBarInset
import com.campusglass.ui.motion.LocalTabActive
import com.campusglass.ui.motion.dur
import com.campusglass.ui.motion.MotionPrefs
import com.campusglass.ui.motion.motionSpec
import com.campusglass.ui.motion.rememberMotionSpec
import com.campusglass.ui.motion.pressable
import com.campusglass.ui.settings.SettingsScreen
import com.campusglass.ui.theme.CampusGlassTheme
import com.campusglass.ui.theme.ThemePrefs
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        // 消除底部黑块：系统栏透明交给 enableEdgeToEdge；关闭系统强制对比度遮罩（V4-23）
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            window.isStatusBarContrastEnforced = false
            @Suppress("DEPRECATION")
            window.isNavigationBarContrastEnforced = false
        }
        // V4-22：App 内强制深/浅色时，启动主题同步（防冷启动闪相反底色）
        runCatching {
            val forcedDark = ThemePrefs.themeMode.value == ThemePrefs.ThemeMode.DARK
            val forcedLight = ThemePrefs.themeMode.value == ThemePrefs.ThemeMode.LIGHT
            val sysDark = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val darkNow = forcedDark || (sysDark && !forcedLight)
            setTheme(if (darkNow) R.style.Theme_CampusGlass_Dark else R.style.Theme_CampusGlass)
        }
        super.onCreate(savedInstanceState)
        WidgetNav.pendingTab.value = intent?.getStringExtra("openTab")   // 小部件带参直达
        intent?.removeExtra("openTab")                                  // A1：消费后移除，旋转不再弹回
        ThemePrefs.load(this)
        MotionPrefs.load(this)                             // v5.5：动效偏好（设置页可调）
        com.campusglass.update.UpdatePolicy.load(this)     // v4.18：启动自动检查更新的用户偏好
        setContent {
            CampusGlassTheme {
                // B-4：首次启动强制同意隐私政策（未同意不可使用）
                val activity = this
                var privacyAgreed by androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(
                        com.campusglass.ui.settings.PrivacyPrefs.agreed(activity)
                    )
                }
                if (!privacyAgreed) {
                    com.campusglass.ui.settings.PrivacyConsentDialog(
                        onAgree = {
                            com.campusglass.ui.settings.PrivacyPrefs.setAgreed(activity)
                            privacyAgreed = true
                        },
                        onExit = { finish() },
                    )
                }
                // v5.5：把用户调好的动效令牌注入整棵树（含 AutoUpdateHost 的更新横幅）
                CompositionLocalProvider(LocalMotion provides rememberMotionSpec()) {
                    CampusGlassApp()
                    // v4.18：启动时按用户偏好自动检查更新（OFF 时不联网）
                    com.campusglass.update.AutoUpdateHost()
                }
            }
        }
    }
}

/** 小部件 → App 页面跳转信号 */
object WidgetNav {
    val pendingTab = androidx.compose.runtime.mutableStateOf<String?>(null)
}

/**
 * 逐层解包 ContextWrapper 找到宿主 Activity。
 * Compose 的 LocalContext 通常就是 Activity，但在被包装的场景下（部分 ROM / 宿主容器）
 * 直接强转会失败，导致系统栏图标深浅设置静默失效（V4-23 的原始意图）。
 */
private fun findActivity(context: android.content.Context): android.app.Activity? {
    var ctx: android.content.Context? = context
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * v5.7：公交与快递合成「日常」一页（页内分段切换），两者都不是每天必看，
 * 但都是"出门前后随手查一下"的内容，放一起才不会把底栏挤成功能清单。
 * v5.9：课表并入「学业」当第一段（同样页内分段），底栏回到 4 项：
 * 首页 / 学业 / 日常 / 设置。课表是学期内天天要看的，也放进学业不丢可及性。
 */
private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Filled.Home),
    // 学业（v5.9）：考试/成绩/实践课/调停课。原来挂在首页当二级页，
    // 用户要求提到导航栏第二位 —— 教务数据是学期内高频要看的，藏在首页卡片后面太深。
    EDU("学业", Icons.AutoMirrored.Filled.Assignment),
    DAILY("日常", Icons.Filled.Apps),
    SETTINGS("设置", Icons.Filled.Settings),
}

/**
 * 悬浮亚克力底栏（下拉滚动时自动隐藏）+ 全屏背景（异形屏铺满、按屏幕尺寸裁切）。
 */
@Composable
fun CampusGlassApp() {
    // 动效令牌按用户偏好现取（设置页一改，这里立刻重组）
    val m = motionSpec()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    // 选中位置用一个连续浮点插值（0..4）：底栏指示块在 Tab 之间"滑过去"，
    // 而不是瞬间换色 —— 手指点哪，高亮就从上一个位置跑过去，方向感最直观。
    val selPos by animateFloatAsState(
        targetValue = tab.ordinal.toFloat(),
        animationSpec = m.fluid,
        label = "tabSelPos",
    )
    // 小部件点击直达课表页
    androidx.compose.runtime.LaunchedEffect(WidgetNav.pendingTab.value) {
        WidgetNav.pendingTab.value?.let { k ->
            tab = homeTabOf(k)
            WidgetNav.pendingTab.value = null
        }
    }
    val glass = rememberGlassState()
    // ---- 液态玻璃采样源（v5.6）----
    // drawBackdrop 需要「被采样的背景」是一个真实的 GraphicsLayer：
    //   bgBackdrop      ← 背景（纯色 / 壁纸），全屏
    //   contentBackdrop ← 页面内容（卡片、列表）
    // 两者合成后喂给底栏。底栏自己绝不能落在记录层里，否则会采到上一帧的自己（无限镜 / 拖影），
    // 所以这里只记录「背景 + 内容区」，与底栏（Scaffold 内 bottomBar）同级但互不包含。
    val bgBackdrop = rememberLayerBackdrop()
    val contentBackdrop = rememberLayerBackdrop()
    val barBackdrop = rememberCombinedBackdrop(bgBackdrop, contentBackdrop)
    val dark = when (ThemePrefs.themeMode.value) {
        ThemePrefs.ThemeMode.DARK -> true
        ThemePrefs.ThemeMode.LIGHT -> false
        ThemePrefs.ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val acrylicOn = ThemePrefs.acrylicEnabled.value

    // v5.9.4：底栏常驻，不再随下滑收起。
    // 它是液态玻璃悬浮条 —— 半透明、能看见背后内容滚过去，本来就不该"藏起来"；
    // 而且真收起时导航入口跟着消失，用户第一反应是找不到 Tab。

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bgBackdrop)) {
            AppBackground(glass)
        }

        CompositionLocalProvider(
            LocalGlass provides glass,
            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
            // UI-1：系统栏图标深浅跟随 App 主题（而非系统设置）
            val winCtx = androidx.compose.ui.platform.LocalContext.current
            // V4-23：ContextWrapper 逐层解包找 Activity（不再静默失效）
            androidx.compose.runtime.SideEffect {
                val act = findActivity(winCtx) ?: return@SideEffect
                val controller = androidx.core.view.WindowInsetsControllerCompat(act.window, act.window.decorView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            // v6.1：底栏实际占多高（含导航栏 inset），量出来传给各页面做底部留白。
            // 页面滚到最底下时最后一项不能藏在玻璃条后面。
            var barHeightPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            val barInset = with(LocalDensity.current) { barHeightPx.toDp() }
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    Box(
                            Modifier
                                .fillMaxWidth()
                                // v6.2：量高度必须挂在**最外层**。原来挂在 padding/windowInsetsPadding 之后，
                                // 量到的是玻璃面板自身的高度（约 66dp），漏掉外层 10dp 与导航栏 inset，
                                // 三键导航的真机上少算近 60dp，滚到底最后一行照样被盖住。
                                .onSizeChanged { barHeightPx = it.height }
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                                .padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            // v5.6：液态玻璃底栏（Kyant0/AndroidLiquidGlass，酷安同款）
                            // 面板不自己画渐变/描边：模糊、边缘折射、色散、内外阴影全部由库的
                            // drawBackdrop 完成 —— 它真的去采样背后的图层，而不是"假装透明"。
                            val barShape = RoundedCornerShape(26.dp)
                            // 面板底色：真实模糊 + 折射已经给了玻璃感，这层只留极淡的一层，
                            // 用于保住图标/文字的对比度；压太重会把背后的内容整块抹平。
                            // 深色主题下页面背景本身就是深棕黑，若再压一层深色 tint，面板与背景几乎同色，
                            // 玻璃感全靠不存在——所以深色用"提亮"策略（一层淡白），浅色用主题色淡染。
                            // v5.9.2：tint 从 0.14/0.50 降到 0.055/0.20。
                            // 液态玻璃的重点就是「背后的内容能透过来看到」，原来那层 tint 太厚，
                            // 底下滚过去的课表/卡片被压成一片均匀的灰蓝，等于又变回不透明面板。
                            val glassTint =
                                if (dark) Color.White.copy(alpha = 0.09f)
                                else androidx.compose.ui.graphics.lerp(
                                    Color.White,
                                    MaterialTheme.colorScheme.primary,
                                    0.05f,
                                ).copy(alpha = 0.20f)
                            val reduce = MotionPrefs.reduceMotion.value
                            var pressing by remember { mutableStateOf(false) }
                            // 液态形变：按下时整条栏极轻微鼓起，强度跟随「按压反馈」设置
                            val pressScale by animateFloatAsState(
                                targetValue = if (pressing) {
                                    1f + 0.012f * MotionPrefs.press.value.strength
                                } else 1f,
                                animationSpec = m.fluid,
                                label = "lgScale",
                            )
                            // 只「观察」按下状态，绝不消费事件 —— 否则底栏 Tab 就点不动了
                            val pressObserver = Modifier.pointerInput(reduce) {
                                if (reduce) return@pointerInput
                                awaitPointerEventScope {
                                    while (true) {
                                        val e = awaitPointerEvent(
                                            androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                        )
                                        if (e.changes.any { it.pressed }) {
                                            pressing = true
                                        } else if (e.changes.isNotEmpty()) {
                                            pressing = false
                                        }
                                    }
                                }
                            }
                            // 设置里关掉液态玻璃时退回纯色面板（默认开）
                            val liquidOn = ThemePrefs.liquidGlassEnabled.value
                            val barSurface: Modifier = if (liquidOn) {
                                Modifier.drawBackdrop(
                                    backdrop = barBackdrop,
                                    shape = { barShape },
                                    effects = {
                                        vibrancy()                            // 提亮背景色彩，玻璃才"透"
                                        // v5.9.2：模糊半径 6dp → 2.5dp → 4dp。
                                        // 6dp 把背后内容糊成一片、2.5dp 又太清楚（背后文字碎成一片彩点），
                                        // 4dp 是"看得出后面有东西、但读不清上面的字"的磨砂档位。
                                        blur(4.dp.toPx())                     // 背后真实模糊
                                        // v5.9.3：面板不再用 lens()。折射的采样半径一旦贴近图层边缘就会越界，
                                        // 把远处的内容卷进来 —— 实测底栏最右侧（设置那一格）凭空出现一块蓝色玻璃，
                                        // 里面还带着模糊的图标副本。玻璃感靠 vibrancy + blur + 高光/内阴影已经够了。
                                    },
                                    highlight = {
                                        // v5.9.1：面板自身的高光压到 0.75/0.85。
                                        // 原来 0.9/1.0 的面板高光 + 胶囊高光会叠成两条平行的白线，看着很脏。
                                        Highlight.Default.copy(alpha = if (dark) 0.75f else 0.85f)
                                    },
                                    shadow = { Shadow(alpha = if (dark) 0.6f else 0.45f) },
                                    innerShadow = {
                                        // v5.9.2：内阴影也压薄，边缘不能糊掉背后的内容
                                        InnerShadow(radius = 5.dp, alpha = if (dark) 0.22f else 0.14f)
                                    },
                                    onDrawSurface = { drawRect(glassTint) },
                                )
                            } else {
                                Modifier
                                    .clip(barShape)
                                    .background(MaterialTheme.colorScheme.surface)
                            }
                            BoxWithConstraints(
                                Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = pressScale
                                        scaleY = pressScale
                                    }
                            ) {
                                val tabW = maxWidth / Tab.entries.size
                                // 把整条底栏（面板 + 图标文字）录成一层，胶囊用这层做 backdrop —— 否则胶囊的 backdrop
                                // 只有页面背景，会把压在上面的图标整块不透明地盖掉（实测首页 tab 直接消失）。
                                val barLayer = rememberLayerBackdrop()
                                // v5.9：面板单独铺一层（不含图标文字），专门给选中胶囊当 backdrop。
                                // 之前胶囊的 backdrop 是「面板 + 图标文字」这一整层，折射会把图标和标签再画一份副本，
                                // 压在真图标上 —— 放大截图能看到图标发虚、边缘长毛刺、选中项文字下面多一条残影。
                                // 现在胶囊只折射面板（即页面的模糊背景），图标文字最后画在最上层，永远清晰。
                                Row(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .then(barSurface)
                                        .layerBackdrop(barLayer),
                                ) {}
                                // 滑动玻璃胶囊（酷安同款）：选中项不是一块死色块，而是一片真的会折射背后内容的凸透镜，
                                // 位置随 selPos 连续滑动；半透明，所以图标/文字照样透得出来。
                                // 选中胶囊用主题色淡染，玻璃底 + 一点品牌色（酷安的配色思路）。
                                // v5.9.1：胶囊原来是 52dp 高 (tabW-12dp 宽)，实测面板只有 ~66dp 高，
                                // 上下只剩 7dp、左右只剩 6dp —— 胶囊几乎贴着面板边缘，两层的高光互相打架，
                                // 看起来像"塞不进去"。收成 44dp x (tabW-20dp)，四周留出等量的呼吸位。
                                // v5.9.2：选中胶囊的染色同样减半（0.20/0.18 → 0.10/0.09），
                                // 否则选中项那块比其他地方更不透明，整条栏只有它"不漏光"。
                                // v5.9.3：胶囊染色从 0.10/0.09 提到 0.17/0.14。
                                // 之前那档太淡，胶囊几乎只剩一圈描边，看不出"选中"这件事；
                                // 0.17 在深色上仍然半透明，背后内容照样透得出来。
                                val capsuleTint =
                                    MaterialTheme.colorScheme.primary.copy(
                                        alpha = if (dark) 0.17f else 0.14f
                                    )
                                if (liquidOn) {
                                    Box(
                                        Modifier
                                            .align(Alignment.CenterStart)
                                            .offset(x = tabW * selPos + 6.dp)
                                            .width(tabW - 12.dp)
                                            .height(50.dp)
                                            .drawBackdrop(
                                                backdrop = barLayer,
                                                shape = { RoundedCornerShape(18.dp) },
                                                // v5.9.3：胶囊不再用 lens()。折射在边缘只会把邻近内容拉出一份模糊副本，
                                                // 肉眼看到的是重影（选中项文字下面多一条残影）。玻璃感靠模糊 + 高光 + 内阴影即可。
                                                effects = {},
                                                // v5.9.1：胶囊高光换成 Plain（沿轮廓均匀一圈），比 Default 的「左上最亮、
                                                // 右下几乎没线」干净 —— Default 那种斜向衰减在厚胶囊上会显得一边白一边脏。
                                                highlight = {
                                                    Highlight.Plain.copy(alpha = if (dark) 0.55f else 0.65f)
                                                },
                                                shadow = { Shadow(alpha = if (dark) 0.40f else 0.28f) },
                                                innerShadow = {
                                                    InnerShadow(radius = 3.dp, alpha = if (dark) 0.36f else 0.20f)
                                                },
                                                onDrawSurface = {
                                                    // 选中胶囊用主题色淡染，酷安那种「玻璃底 + 一点品牌色」
                                                    drawRect(capsuleTint)
                                                },
                                            )
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(pressObserver),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                Tab.entries.forEach { t ->
                                    // 高亮强度 = 1 - 距离（选中项 1，相邻项随插值连续衰减）
                                    val sel = (1f - kotlin.math.abs(t.ordinal - selPos)).coerceIn(0f, 1f)
                                    val tint = androidx.compose.ui.graphics.lerp(
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                        MaterialTheme.colorScheme.primary,
                                        sel,
                                    )
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            // v5.9.4：tab 的点击热区形状从 18dp 圆角改成胶囊（50%）。
                                            // 152x54dp 的格子配 18dp 圆角，按下时那圈 ripple 看着就是个圆角方块，
                                            // 和底下的胶囊对不上；改成 50% 后 ripple 跟选中胶囊同形。
                                            .clip(RoundedCornerShape(percent = 50))
                                            .pressable(pressedScale = 0.93f) { tab = t }
                                            .padding(vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(
                                            Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    t.icon,
                                                    contentDescription = t.label,
                                                    tint = tint,
                                                    modifier = Modifier.graphicsLayer {
                                                        // 选中图标轻轻放大一点点（1.0 → 1.07）
                                                        val s = 1f + 0.07f * sel
                                                        scaleX = s
                                                        scaleY = s
                                                    },
                                                )
                                                Text(
                                                    t.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    color = tint,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        }
                },
            ) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                        // v5.9.2：只吃掉顶部（状态栏/AppBar）那部分 inset，底部不再为底栏留白。
                        // 底栏是悬浮玻璃条，内容应该从它下面滑过去 —— 玻璃背后没东西，液态玻璃就只剩一块灰板。
                        .padding(top = padding.calculateTopPadding())
                        .layerBackdrop(contentBackdrop)
                ) {
                    // v5.9.5：底栏 Tab 的内容改成「访问过就常驻」，不再每次切页都重新组合。
                    // 原来用 AnimatedContent：目标页在切换那一帧才开始组合，课表 8×12 网格 + 学业
                    // 五段列表要 60~100ms，正好压在切页动画里，看着就是「一卡一卡、等动画播完才出内容」。
                    // 现在组合只付一次，之后切回来只是 alpha 交叉；滚动位置、选中的分段也顺带保住了。
                    // 没访问过的页面不预先组合，避免拖慢冷启动。
                    val visitedTabs = remember { mutableStateListOf(Tab.HOME) }
                    LaunchedEffect(tab) { if (tab !in visitedTabs) visitedTabs.add(tab) }
                    // v5.9.5 保留原 AnimatedContent 的观感：淡入 + 从 0.97 放大 + 微微上浮 10dp，
                    // 但把「40ms 延迟、220ms 淡入、缩放/位移三段叠一起」压成一段 200ms 同时跑 ——
                    // 内容第一帧就在，动画只是给眼睛一个交接，不会再有「等动画播完才出内容」。
                    // 「减少动效」时只留淡入淡出；设置里选「无动画」时 duration 为 0，硬切。
                    val tabAnimated = MotionPrefs.tabStyle.value == MotionPrefs.TabStyle.FADE
                    val tabReduced = MotionPrefs.reduceMotion.value
                    // 时长跟着设置里的「动画速度」走；切页比其它淡入淡出再慢一档（440ms 基准），
                    // 让「旧页淡出、新页放大淡入」这两层能看清。选了「无动画」就 0ms 硬切。
                    val tabSpec = if (tabAnimated) {
                        tween(dur(440, MotionPrefs.speed.value.factor))
                    } else {
                        tween<Float>(0)
                    }
                    val liftPx = with(LocalDensity.current) { 10.dp.toPx() }
                    Box(Modifier.fillMaxSize()) {
                        Tab.entries.forEach { t ->
                            if (t !in visitedTabs) return@forEach
                            val active = t == tab
                            key(t) {
                                val pageProgress by animateFloatAsState(
                                    targetValue = if (active) 1f else 0f,
                                    animationSpec = tabSpec,
                                    label = "tabPage",
                                )
                                TabBackScope(active = active, barInset = barInset) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .zIndex(if (active) 1f else 0f)
                                            .graphicsLayer {
                                                alpha = pageProgress
                                                val p = pageProgress
                                                if (!tabReduced) {
                                                    val sc = 0.97f + 0.03f * p
                                                    scaleX = sc
                                                    scaleY = sc
                                                    translationY = (1f - p) * liftPx
                                                }
                                                // 淡出走完才把页面挪出视口：graphicsLayer 的位移会进命中测试的
                                                // 逆变换，屏幕上任何一点都落不进它的布局范围，不会误触。
                                                // 淡出途中留在原位，否则会「瞬间消失」而不是渐变。
                                                if (!active && p <= 0.01f) translationY = 200_000f
                                            },
                                    ) {
                                        when (t) {
                                            Tab.HOME -> HomeScreen(onGoto = { k -> tab = homeTabOf(k) })
                                            Tab.EDU -> EduScreen()
                                            Tab.DAILY -> DailyScreen()
                                            Tab.SETTINGS -> SettingsScreen()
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
 * v5.9.5：Tab 页面常驻后，藏在后台的页面不能再抢返回键。
 * 页面内部可能注册了 BackHandler（比如学业页开着同步页），真实返回键只该由当前页处理，
 * 所以非活跃页拿一个自己的空 dispatcher —— 注册照常成功，但永远没人触发。
 */
@Composable
private fun TabBackScope(
    active: Boolean,
    barInset: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    val real = LocalOnBackPressedDispatcherOwner.current
    val dummy = remember(real) { DummyBackOwner(real?.lifecycle) }
    CompositionLocalProvider(
        // 双保险：既把活跃状态告诉页面（页面自己 enabled = LocalTabActive.current），
        // 也给隐藏页一个空 dispatcher —— 万一哪里漏了判断，注册进去的 BackHandler 也不会被触发。
        LocalOnBackPressedDispatcherOwner provides (if (active) real ?: dummy else dummy),
        LocalTabActive provides active,
        // v6.1：把底栏遮挡高度带进每个页面，页面底部留白用它，滚到底不会被玻璃条盖住。
        LocalBottomBarInset provides barInset,
        content = content,
    )
}

private class DummyBackOwner(private val life: Lifecycle?) : OnBackPressedDispatcherOwner {
    override val onBackPressedDispatcher = OnBackPressedDispatcher()
    override val lifecycle: Lifecycle
        get() = life ?: throw IllegalStateException("LifecycleOwner 未提供")
}

/** 软件背景：自定义图片（按屏幕尺寸裁切）或默认纯色 */
@Composable
private fun AppBackground(glass: dev.chrisbanes.haze.HazeState) {
    val context = LocalContext.current
    val path = ThemePrefs.bgImagePath.value
    val nonce = ThemePrefs.bgNonce.value
    val crop = ThemePrefs.bgCropMode.value
    val screen = remember { screenSizePx(context) }

    // A3：异步 + 降采样 + EXIF 方向（不再主线程整图解码）
    val bitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(
        initialValue = null, path, nonce, crop, screen,
    ) {
        value = null
        if (path.isNotBlank() && File(path).exists()) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val decoded = decodeBgBitmap(path, screen.first, screen.second)
                decoded?.let { runCatching { cropToScreen(it, screen.first, screen.second, crop) }.getOrNull() }
            }
        }
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .glassBackground(glass),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .glassBackground(glass)
        ) {
            // 液态玻璃底栏需要「背后有东西」才能显出玻璃感。无壁纸时整屏是一块纯色，
            // 玻璃条模糊/折射的都是一模一样的像素 —— 结果就是与背景彻底融为一体，
            // 只剩一圈描边。这里在屏幕下缘铺一层极淡的主题色柔光，
            // 给玻璃提供可折射的层次，同时让悬浮底栏与背景自然拉开一档。
            if (ThemePrefs.liquidGlassEnabled.value) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.52f to Color.Transparent,
                                0.84f to MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                1f to MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                            )
                        )
                )
            }
        }
    }
}

/** 读取设备屏幕像素尺寸 */
private fun screenSizePx(context: Context): Pair<Int, Int> {
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val b = wm.currentWindowMetrics.bounds
    return b.width() to b.height()
}

/** 按屏幕比例裁切（居中/顶部/底部/适应宽度） */
/** A3：降采样 + EXIF 方向的背景解码（IO 线程调用） */
private fun decodeBgBitmap(path: String, reqW: Int, reqH: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    // V4-17：按总像素上限采样（大图短边也降），避免一次性 48MB 分配
    var sample = 1
    while (bounds.outWidth * bounds.outHeight / (sample * sample) > 4_000_000) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
    val rot = runCatching {
        val exif = androidx.exifinterface.media.ExifInterface(path)
        when (exif.getAttributeInt(
            androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL,
        )) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)
    if (rot == 0f) bmp else {
        val m = android.graphics.Matrix().apply { postRotate(rot) }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (rotated !== bmp) bmp.recycle()          // V4-17：回收原图
        rotated
    }
}.getOrNull()

private fun cropToScreen(src: Bitmap, sw: Int, sh: Int, mode: ThemePrefs.BgCrop): Bitmap {
    if (sw <= 0 || sh <= 0) return src
    val target = sw.toFloat() / sh
    val srcRatio = src.width.toFloat() / src.height
    var w = src.width
    var h = src.height
    var x = 0
    var y = 0
    if (mode == ThemePrefs.BgCrop.FIT_WIDTH) {
        // 适应宽度铺满，多出的高度从顶部裁掉
        h = (src.width / target).toInt().coerceAtMost(src.height)
        w = src.width
        y = 0
    } else if (srcRatio > target) {
        w = (src.height * target).toInt()
        x = when (mode) {
            ThemePrefs.BgCrop.TOP -> 0
            ThemePrefs.BgCrop.BOTTOM -> src.width - w
            else -> (src.width - w) / 2
        }
    } else {
        h = (src.width / target).toInt()
        y = when (mode) {
            ThemePrefs.BgCrop.TOP -> 0
            ThemePrefs.BgCrop.BOTTOM -> src.height - h
            else -> (src.height - h) / 2
        }
    }
    return runCatching { Bitmap.createBitmap(src, x, y, w.coerceAtLeast(1), h.coerceAtLeast(1)) }
        .getOrDefault(src)
}

private fun homeTabOf(name: String): Tab = when (name) {
    // "edu" 不指定段：用户点首页学业卡进来时，默认落在课表段（v5.9 的默认段）
    "edu" -> { EduNav.pendingSegment = null; Tab.EDU }
    // 旧小部件的 "schedule" 深链还能用：课表已经是学业页的第一段
    "schedule" -> { EduNav.pendingSegment = EduNav.SEG_SCHEDULE; Tab.EDU }
    // 旧小部件的 "bus"/"pickup" 深链继续有效：都落到日常页，并指定进入时先显示哪一段
    "bus" -> { DailyNav.pendingSegment = DailyNav.SEG_BUS; Tab.DAILY }
    "pickup" -> { DailyNav.pendingSegment = DailyNav.SEG_PICKUP; Tab.DAILY }
    "daily" -> { DailyNav.pendingSegment = null; Tab.DAILY }
    else -> Tab.SETTINGS
}
