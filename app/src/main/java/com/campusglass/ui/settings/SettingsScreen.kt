package com.campusglass.ui.settings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import com.campusglass.ui.motion.MotionPrefs
import com.campusglass.ui.motion.motionSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import com.campusglass.ui.motion.bottomBarPadding
import com.campusglass.ui.motion.pressable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.campusglass.BuildConfig
import com.campusglass.update.UpdateCheck
import com.campusglass.update.UpdatePolicy
import com.campusglass.update.checkUpdate
import com.campusglass.schedule.PeriodTable
import com.campusglass.schedule.ScheduleStore
import com.campusglass.ui.glass.AcrylicCard
import com.campusglass.ui.theme.ThemePrefs
import com.campusglass.ui.widgets.ScreenHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

private data class Credit(val name: String, val author: String, val url: String, val license: String, val usage: String)

private val credits = listOf(
    Credit("QuickJump（应用内页面互跳合集）", "chuhe0719", "https://github.com/chuhe0719/QuickJump", "MIT", "直接参考：取件身份码入口表与多级回退的打开顺序"),
    Credit("pickup-code-launcher（取件码直达）", "EidenLiu", "https://github.com/EidenLiu/pickup-code-launcher", "MIT", "直接参考：各 App 身份码内部页面地址与打开方式"),
    Credit("建阳公交线路通告", "武夷发展集团·建阳区公交公司（大武夷新闻网）", "https://www.greatwuyi.com/guangg/content/202508/27/c1555764.html", "公开资讯 / 合理引用", "公交数据：103/105/107 路站点与时刻"),
    Credit("无敌电动公交数据", "modiauto.com.cn", "https://www.modiauto.com.cn/cx/bus_142302.html", "公开资讯 / 合理引用", "公交发车时刻核实（2026-08/09）"),
    Credit("Haze（亚克力模糊）", "Chris Banes", "https://github.com/chrisbanes/haze", "Apache-2.0", "直接依赖：亚克力模糊材质"),
    Credit("一言 Hitokoto", "hitokoto.cn", "https://hitokoto.cn", "CC BY-NC 4.0 等（随句来源）", "每日一句诗词/文学接口（首页与小部件）"),
    Credit("Jetpack Compose / AndroidX", "Google & AOSP", "https://android.googlesource.com/platform/frameworks/support", "Apache-2.0", "直接依赖：Material 3 UI、原生动画"),
    Credit("Kotlin", "JetBrains", "https://github.com/JetBrains/kotlin", "Apache-2.0", "直接依赖：开发语言"),
)

private val changelog = listOf(
    "v6.5 · 2026-12-01" to "「浏览器下载」直达这一版：① 检查更新弹窗里那个按钮以前写死打开 /releases —— 那是所有历史版本的列表页，点开还得自己在一长串里找最新那条；现在按检查到的版本号落到 /releases/tag/vX.Y（说明与两个资产直接在这一页），实在不知道版本（检查失败/限流/已是最新）就退到 /releases/latest，GitHub 自己会跳到最新那一版，同样不是列表页；② 新增 releasePageUrl() 统一拼地址，tag 做白名单净化（只留字母数字 ._‑、最多 32 字符，防注入），与下载地址同级别；③ 单测 143 → 146 条全绿（版本页拼接 6.5/v6.5/5.5.nmyx、空值退 latest、净化后不会拼出列表页）；④ 版号 6.4 → 6.5（v6.4 已撤销，改为同内容重发）",
    "v6.4 · 2026-12-01" to "课表不再漏课：判定条件放宽（同学反馈「缺少体育课」）：① 根因不是没抓到，是解析器判定太死——体育那一格只有「体育1（乒乓球）/ {第3-19周|2节/周} / 朱有源 / 砺志田径场」，没有「周二第6,7节」这种上课时间行，而主路径以上课时间行为锚点（没有就跳过）、按列推算的兜底路径只在整页一条都解析不出来时才启动，于是这种课在有其它正常课的页面里被静默丢弃，不报错也不告警；② 补上第三条路：按 rowspan/colspan 展开主网格，列→星期、行→节次，对没有上课时间行的段落按位置解析，跨行数即连上的节次（同学这页 41 → 42 个时段，多的就是体育）；③ 判定整体放宽——格子行序不再写死（老版「课名/教师/周次/地点」与体育「课名/周次/教师/地点」都认，判据是周次行后面还剩几行），课名不要求在第一行（`（调0190）` 这类残留会被跳过），一格多门课混排不再因「整格有时间行」而丢课（改为按段落切分），周次行不要求带「周」字（`第3-19` 也认，但排除 `第5-6节`），表格里完全没有「第N节」文字时按「表头后第 n 行 = 第 n 节」推而不是整页放弃，判重键补上教师与地点（同名同节次不同教室的两门课以前会被合并成一条）；④ 单测 131 → 143 条全绿，新增两条真实页面回归（本人 41 时段/8 门课、同学 42 时段含体育，学号姓名已脱敏随仓库当 fixture）与 4 条构造用例；⑤ 版号 6.3 → 6.4",
    "v6.3 · 2026-11-30" to "教务数据补全：培养计划 / 等级考试 / 补考安排：① 学业页新增第 6 个分段「培养」——计划课程、计划总学分、学期数三格统计，按建议修读学期分组列出全部课程（学分、性质、考核方式、周学时、起止周）；这一页教务默认只给第 1 学期，必须 POST 一次表单（学期与课程性质放开到「全部」）才能拿到完整的 21 门，所以同步链路为它单开了一条 GET 取表单令牌 → POST 回填的通道；② 等级考试（名称/总分/听力阅读写作分项/准考证/日期）与补考安排（复用考试卡片样式）并进「考试」段，两者都只在有数据时出现，不再常驻空白小节；③ 修掉一句误导人的报错：补考页原本提示「没找到考试表（可能被重定向到登录页）」，实际是教务这一页自己 302 到 ERROR - 系统繁忙的路由，而错误页正文里并没有 aspxerrorpath 字样、HTTP 客户端又自动跟随了跳转，于是错误页被当成正常页交给解析器；现按正方错误页模板特征（content_no + ERROR）识别并明确报「教务这个页面暂时打不开」，同时把补考页降级为可选页——失败不再写进失败清单；④ 单测 112 → 131 条全绿（培养计划 4 + 等级考试/补考 6 + 错误页 2），CI 新增第 6 条守卫：验签实现不得再用系统 KeyFactory.getInstance(Ed25519)、内置公钥必须是合法 Ed25519 SPKI；⑤ 版号 6.2 → 6.3",
    "v6.2 · 2026-11-30" to "修好 App 内「直接下载安装」+ 断点续传 + 更新日志只说人话：① 这条是真 bug——App 内自动更新从 v4.11 起其实是坏的，下载完成后永远提示「签名验证没通过」，根因是旧代码用系统的 Ed25519 KeyFactory 从公钥字节造公钥，而 Android 上这个 KeyFactory 只有 AndroidKeyStore 一家实现、不接受外部公钥，必抛异常；现改为 App 自带的纯 Kotlin 验签（逻辑与 RFC 8032 一致），发布密钥与 .apk.sig 格式都没变；② 下载中断可以接着下（按 Range 续传，最多重试 3 次，已下完整的包只补下签名），不再从 0% 重来；③ 更新日志只取「更新内容」部分并去掉 markdown 标记，网络失败原因分开提示，弹窗按钮不再重复；④ 版号 6.1 → 6.2",
    "v6.1 · 2026-11-30" to "滚动到底不再被底栏挡住 + 教务密码拉起系统安全键盘：① 底部留白改成「量出来的」——底栏把自己的实际高度（含手机底部手势条）报给页面，各页面滚到底的最后一行都完整露在玻璃条上方（v6.0 为了让内容从玻璃下面穿过去去掉了预留高度，结果设置页的致谢永远被压住，这版补上）；② 登录教务时的密码框声明了密码输入类型，点上去由系统接管输入（小米/华为/vivo 的安全键盘只认这个标志位，之前弹出来的是普通文本键盘）；③ 版号 6.0 → 6.1，其余功能与 v6.0 相同",
    "v6.0 · 2026-11-30" to "改名「农小助」+ 换成真正的正式签名 + 新增学业页 + 底栏液态玻璃返工 + 切页面不再卡：① 应用改名「农小助」（包名不变，仍是 com.campusglass），桌面图标下的名字终于能显示全；② APK 签名从「复用 debug 密钥」换成专门生成的正式密钥（RSA 4096、有效期 30 年），所以这一版必须卸载旧版再装（Android 不允许签名不同的包覆盖安装），卸载会清空本机课表等数据——这是补上技术债 A-1 的代价，之后就能正常覆盖升级；App 内自动更新的 Ed25519 验签密钥没动，以后仍可一键更新；③ 新增「学业」页：一次登录教务，同步考试安排（含考场座位与倒计时）、成绩与绩点（加权绩点/已修学分，等级制成绩也计学分）、实践课（军训等没有固定节次的课）、调停补课通知，全部离线可看；验证码放大显示，账号密码默认不保存；④ 课表并进「学业」成为第一个分段，底栏改成 首页/学业/日常/设置 四项，页面状态切走再回来还在；⑤ 首页学业卡按当前时间智能显示「下一节课」（含还有多久上课）和「最近考试」，每 30 秒自己走表；⑥ 删掉不稳定的快递查询，改成淘宝/菜鸟/拼多多取件身份码直达；公交与取件合成「日常」模块；⑦ 液态玻璃返工：内容区不再给底栏预留高度，滚动内容真的从玻璃下面穿过去（旧版是假玻璃，背后永远纯色）；选中胶囊加大到 50dp 并加深，按住时再放大 12%；⑧ 切页面卡顿根治：页面切过一次就常驻内存，不再每次重建（99 分位帧时 113ms→26ms，慢帧 22%→1.7%），看不见的页面也不再抢返回键；⑨ 整体动效放慢一档（切页 440ms、弹簧更软），「减少动效」仍可压回 110ms 级别",
    "v5.8.nmyx · 2026-11-23" to "教务课表导入修对了：① 默认作息换成学校官方那张表——45 分钟一节、一天 12 节（旧版是按 40 分钟估的 11 节，且漏了第 2、3 节之间 09:35-09:55 的课间），老用户若没自己改过作息会自动换新；② 上课时段不再错位——旧解析器按表头列号猜星期、按行序猜节次，而正方课表页大量用 rowspan/colspan 合并单元格、列号与星期对不上，现改为以「周四第1,2节{第7-8周}」这一行为锚解析，实测本校课表 41 时段 / 8 门课全对（旧版错报成 60 / 25）；③ 验证码按整数倍放大显示、保留原色不二值化（二值化会把 6 看成 J、k 看成 x），输入框也不再吞掉符号；④ 登录失败原因会显示在按钮下方（旧版换验证码时把提示一起清空了），并修掉金山学院地址少一个斜杠的拼接 bug。",
    "v5.7.nmyx · 2026-11-20" to "从教务系统导入课表：① 课表页新增「从教务系统导入课表」入口，登录教务（默认金山学院，可切校本部）就能整份拉下本学期课表，落库前先给你看前几条核对星期与节次；② 两条登录路——「网页登录」在 App 内开教务网页自己登录后一键抓当前页（App 不接触密码，验证码在网页输），「账号登录」直接填学号密码+验证码，勾「记住账号」用 Android Keystore 加密存储；③ 兼容旧版正方四行组与新版花括号两种课表格式，支持单双周与按周列表；④ 落库规则与分享码导入一致：合并去重、替换先备份；⑤ 新增 ZfsoftClient/ZfsoftParser/ZfCredentials 三个纯 Kotlin 模块与 14 条单测，总单测 78 → 92",
    "v5.6.nmyx · 2026-11-16" to "底栏液态玻璃：① 底栏改成真的玻璃面板——背后页面内容实时模糊透下来，圆角处做了透镜折射（带极淡色散），配顶部高光/亮描边/内侧暗影，看起来是凸起的一片玻璃而不是半透明色板；② 选中页签变成会滑动的玻璃胶囊，切页面时连续滑过去、胶囊自身也折射；③ 按住底栏整条轻微鼓起、手指处浮起光斑（减少动效时自动关）；④ 深色主题+无壁纸时在页面底部补了一层极淡主题色柔光，否则玻璃没有可折射的材料；⑤ 设置页新增「底栏液态玻璃」开关，默认开，关掉退回纯色面板；⑥ 引入 io.github.kyant0:backdrop:2.0.1（Apache-2.0）",
    "v5.5.nmyx · 2026-10-31" to "动效全面返工 + 可自定义：① 切 Tab 从「横滑 1/4 屏」改成淡入淡出（fade-through），并修掉一个真 bug——从首页上滑把底栏藏起来后切到别的页面，底栏仍是藏着的，等于没有导航入口；② 底栏隐藏阈值从单帧 12px 改成累计 28dp（不再一蹭就藏），当前页高亮块改为按 tab 序号插值滑动、图标放大 7%；③ 卡片/按钮/色点统一按压缩放与弹性回弹，快递页支持清单展开带动画与箭头旋转，课表切周 Crossfade、FAB 缩放淡入，设置页致谢展开带动画；④ 设置页新增「✨ 动效」卡片，五个旋钮自己调——动画速度（很慢/慢/标准/快，时长按倍率、弹簧刚度按平方）、按压反馈（关闭/标准/明显）、Tab 切换（淡入淡出/无动画）、减少动效（无障碍：去掉位移缩放只留短淡入淡出）、底栏随滑动隐藏（可关），底部有实时预览与「恢复默认动效」；⑤ 动效令牌重构成 MotionSpec + buildMotionSpec() 纯函数，档位存 SharedPreferences（存枚举下标，以后加档位不会错位老配置），新增 8 条单测，总单测 70 → 78",
    "v5.4.nmyx · 2026-10-25" to "公交模块整体重写：① 数据重新联网核对，修正多处错误——103 路首末班此前搞反（把万达的 7:30 当成新岭总站的）、107 路仍是 2026-08-01 前的旧走向（已改走兴业路林后村，取消滨江壹号/崇阳北路/实业集团/广信街/嘉禾北路）、105 路站点只录了一半（实际 25 站）、K2/K3 末班应为 23:50、K3 站名「明德里」应为「崇和里」；② 界面按目的地分组（万达/市区/高铁站/建发悦城/火车站/新区），每张卡直接给票价、几站、几分钟一班、从校区上车的首末班；③ 显示下一班大概几点（估算），末班已过会提示明日首班；④ 不经校区的 K3/K1/建阳1路 保留但标灰并写明怎么换乘；⑤ 详情页改全屏，站点用竖向时间轴、校区站高亮，还能切换「从校区出发/回校区」两个方向；⑥ 新增 28 条单测锁住核对结果",
    "v5.3.nmyx · 2026-10-18" to "设置页瘦身与更新日志改版：① 致谢列表默认收起（原来 9 张卡片平铺，把设置页拉得很长，现在点一下才展开，展开/收起带撑开与淡入淡出动画、箭头同步旋转）；② 设置页底部原有的「版本修改日志」区块已移除，改为独立的全屏更新日志页面（从「关于」卡片的按钮或检查更新弹窗进入，当前版本高亮并标注「当前版本」）；③ 检查更新时如果已是最新版本，弹窗内会直接显示本版更新内容，不用再翻日志",
    "v5.2.nmyx · 2026-10-16" to "课表配色改进：修复「同一门课在不同时段颜色不一样」——此前配色把星期与节次也混进了计算，现已改为只按课程名分配；12 色调色板内每门不同的课各占一色、尽量不撞色（超过 12 门才回绕）；按名字而非出现顺序分配，因此增删课、切换周次都不会让已有课程换色；桌面小部件的课程色条同步采用同一套逻辑，两处颜色一致",
    "v5.1.nmyx · 2026-10-16" to "撤回上一版改错的底栏改动：v5.0 为修「滚到底最后一项被底栏压住」而在内容区统一预留了底栏高度，结果把内容视口缩短、反而让底栏像固定挡在下面，比改之前更糟——本版把内容区与课表页布局完全还原（与 v4.20 一致）。底栏是悬浮图层，滚动内容从下方穿过是预期表现，不再给它留白；同时保留 v5.0 的校历文字修复（运动会条目不再重复念标题与日期）",
    "v5.0.nmyx · 2026-10-15" to "修复真机实测发现的两处瑕疵：① 校历「南平校区运动会」条目文字重复（标题与备注拼接后变成「南平校区运动会（南平校区运动会（11/9-11/10）。运动会期间…）」，已去掉备注里重复的标题与日期，两条调休上课备注同步精简，查看课程调整通知的提醒完整保留）；② 曾在内容区统一预留底栏高度以修滚动遮挡，但因会缩短视口、造成底栏固定遮挡的观感，已于 v5.1 撤回",
    "v4.20.sljzy · 2026-10-15" to "修复静默模式「发现新版本」提示被状态栏挡住的问题：v4.18 把提示条画在屏幕顶部，而本 App 是 edge-to-edge 全屏，顶部内容会被状态栏覆盖——现改为参照 Chrome/Telegram 的**底部横幅**，从底部滑出并显式加导航栏 inset，不遮内容也不被手势条挡住；可点「去更新」或「忽略」",
    "v4.19.sljzy · 2026-10-15" to "校历新增「南平校区运动会」（11/9-11/10，新增🏅校级活动类型，课表校历提示栏与首页校历卡片同步展示，并提醒课程作息可能有调整请查看学院/教务通知）；修复「启动时自动检查更新」开关点击后不即时刷新（v4.18 用普通变量存模式，Compose 读一次就缓存，现改为可观察状态）；「清除已跳过版本记录」按钮同样修复即时刷新",
    "v4.18.sljzy · 2026-10-15" to "启动时自动检查更新改为用户可决定：设置页新增「从不 / 每次打开·弹窗 / 每次打开·静默」三选一；静默模式只在顶部出提示条不打断；忽略的版本不再重复提示且可清除记录；10 分钟节流避免频繁请求被限流；自动检查失败静默处理不报错",
    "v4.17.sljzy · 2026-10-15" to "快递查询修好「查不到」：根因是免费接口概率性返回（实测同一单号连发 15 次只有 2 次给数据）而旧版每个公司只试一次——现改为同一公司自动重试最多 5 次；改用 m.kuaidi100.com（www 实测连续 12 次全空）；不再用 condition 判空（存在 condition=F00 却带 17 条真实轨迹的响应）；剔除「查无结果」占位条目；总时限放宽到 25s；状态补「已投递」",
    "v4.16.sljzy · 2026-10-15" to "快递查询体验修正：新增「支持哪些快递」清单（写在说明旁边，可展开）；失败原因分类说清楚——接口正常但数据源没收录时明确提示「快递100 免费数据源里没有这条记录」并列出三种常见原因，与网络异常/限流分开；新增「去快递100 网页查」浏览器兜底入口；请求参数与快递100 网页端对齐",
    "v4.15.sljzy · 2026-10-14" to "快递功能完善：查询历史升级为「单号+快递公司+状态+时间」并可只看未签收；长轨迹默认折叠为最近 3 条可展开；结果卡支持一键复制单号、失败可直接重试；输入时离线识别快递公司；修掉「取消上一个查询后正在查询状态被旧任务抹掉」的竞态。署名补接棒方模型名",
    "v4.14.sljzy · 2026-10-14" to "校历事件同步到课表：课表「假期提示栏」升级为「校历提示栏」，按周展示全部校历事件（师生报到/老生上课/学生补考/新生报到/新生上课/中秋/国庆/两次调休上课/新生军训/元旦/寒假/春节/元宵），假期高亮其余分类图标标注，并提示当天事件；校历数据统一为 HolidayData 单一数据源，首页校历卡片与课表提示栏同源渲染",
    "v4.13.sljzy · 2026-10-14 00:40" to "接棒维护版：更新验签支持密钥轮换过渡（公钥列表，保证老用户始终能一键直接安装）；修复 ContextWrapper 解包（系统栏图标深浅静默失效）；清理死代码与未必要断言、恒假判断；注释/文档勘误（targetSdk、陈旧注释、Release 资产名）；补齐 gradlew 与可移植 build-apk.sh；作者署名补接棒方并保留前手 Xiaomi-Mimo-V2.6-Pro 贡献",
    "v4.12.sljzy · 2026-10-12 22:25" to "删除失效的课表微信链接，改为标注：下方教务系统可查课表、微信「教务系统」公众号也可查",
    "v4.11.sljzy · 2026-10-12 00:25" to "DeepSeek-v4.10安全审查修复：隐私政策上线(首次同意+关于页入口+PRIVACY.md)；更新信任链加固(Ed25519验签+tag净化+校验信息强制)；小部件广播来源校验；targetSdk 36；包体清理；lint重开；queries合并；个人文件移除",
    "v4.10.sljzy · 2026-10-11 23:15" to "简化公交时刻展示（撤掉推算时刻表）；界面明确标注：时刻表包含往返（去程/返程）不同发车时刻，两方向首末班/班次不同请认准方向",
    "v4.9.sljzy · 2026-10-11 22:45" to "全方向推算时刻表生成(所有线路去/返程都有完整时刻表)；复核纠错3处：K3返程07:40-23:00+站点、工业园区专线恢复武夷智谷终端与固定班次06:50/07:55/14:30/18:05、K3间隔约24-27分钟",
    "v4.8.sljzy · 2026-10-11 00:55" to "公交数据全量重核(掌上公交/官方通告多源交叉)：时刻表去程/返程彻底分开；新增定制公交(校区⇄高铁南平市站直达)与K3路参考；修正107双向首班/107延伸电商园区/K2票价8元与末班随高铁调整/园区专线走向",
    "v4.7.sljzy · 2026-10-10 23:35" to "校历正式上线：数字FAFU 板块新增本学期校历文本+查看原图按钮；假期数据补寒假(31天)；课表页调休上课提示（9/20、10/10）",
    "v4.6.sljzy · 2026-10-10 23:25" to "课表周选择器：选中周精确居中+标注当前周+查看其他周时一键回到当前周；官网模块新增官方公众号文本标注（4个）",
    "v4.5.sljzy · 2026-10-09 23:55" to "小部件不可用根治（RemoteViews 白名单违规视图修复，A15/A17 均适用）；小部件尺寸回退不再放大；数字FAFU 新增课表链接（复制到微信打开）",
    "v4.4.sljzy · 2026-10-09 22:55" to "数字FAFU拉起根治（Android11+包可见性 queries + 三级兜底：launcher/查活动/scheme）；小部件UI整体重写（卡片式课程行+彩色竖条+单行时间段+日期胶囊+统一风格）",
    "v4.3.sljzy · 2026-10-08 23:55" to "数字FAFU区分下载地址与快捷打开App（cn.edu.fafu.iportal，未装引导下载）；小部件显示比例调整；首页诗词提示去重；小部件诗词不再带刷新",
    "v4.2.sljzy · 2026-10-08 23:45" to "首页改三行布局：每日一句→数字FAFU→常用官网；新增数字FAFU模块（打卡签到提醒/换绑主设备警示/请假模板点击复制/销假提醒）",
    "v4.1.sljzy · 2026-10-08 23:30" to "【复核报告修复】备份可恢复入口；替换导入二次确认；开机刷新权限修复；分享码长度自洽；损坏检测到条级；下载真取消；容器色+对比度派生；周次上限按学期；小部件读设置；位图内存优化；单元测试上线（共 27 项）",
    "v4.0.sljzy · 2026-10-07 22:40" to "【DeepSeek 两份审查报告全量修复】77 项问题逐条推进：完全达成 58 项（P0 崩溃丢数据 / P1 体验正确性 / P2 工程稳健——proguard 清理、夜间主题、签名机制预留【当前仍 debug 签名】）；19 项部分达成已于 v4.1 复核补齐",
    "v3.18.zilyf · 2026-10-06 01:40" to "小部件自查修复：诗词兜底显示上一条（不再误报获取失败）；清理废弃计算与遗留动作；点击区防撞车",
    "v3.17.zilyf · 2026-10-04 00:40" to "检查更新改为弹窗内检查+下载一体化（日志/进度/安装/浏览器二选一）；诗词获取失败显示旧句或明确提示",
    "v3.16.zilyf · 2026-10-04 00:30" to "快递查询模块重写（同一单号多结果根治：单号+公司交叉校验、确定性候选、3 分钟缓存）；全库死代码清理",
    "v3.15.zilyf · 2026-10-04 00:05" to "物流结果抬头显示运单号+轨迹条数；检查更新支持直接下载安装（带进度、装完自动删包）与浏览器下载二选一",
    "v3.14.zilyf · 2026-10-03 23:45" to "修复重复查询失败（快递接口 WAF 限流）：90 秒结果缓存 + 403 自动重试 + 请求限速；限流提示更明确",
    "v3.13.zilyf · 2026-10-03 01:40" to "修复长按强制刷新失效（v3.12 回归）；今/明切换与换一句搭车系统标准动作（部分系统丢弃自定义广播的根治，仍非透明 Activity）",
    "v3.12.zilyf · 2026-10-03 01:25" to "小部件课程列表改可滚动 ListView（课程多不再显示不全）；周次日期与标题同行",
    "v3.11.zilyf · 2026-10-03 01:15" to "撤销透明 Activity 中转（恢复广播方案）；课表页加小部件刷新提示；上课+下课时间全标注（课表与小部件）",
    "v3.10.zilyf · 2026-10-03 01:05" to "小部件点击改走透明 Activity（今/明切换、换一句、进课表页即时生效，根治点击不刷新）",
    "v3.9.zilyf · 2026-10-03 00:55" to "每日一句每次打开真刷新（时间戳破接口缓存+三连拉防重复）；首页板块垂直居中；诗句排版（正文靠左/来源靠右/提示居中）；致谢清理（移除未用、新增一言）",
    "v3.8.zilyf · 2026-10-03 00:35" to "明日无课文案修正；诗词点击换句修复（防重复+立即反馈）；首页诗词独立卡片（点击复制+每次打开自动刷新）；检查更新显示更新日志",
    "v3.7.zilyf · 2026-10-03 00:25" to "小部件无课居中显示「今日无课」；接入一言每日诗句（小部件底部+首页显示，点小部件诗句可换一句）",
    "v3.6.zilyf · 2026-10-02 01:35" to "小部件：深/浅双背景（跟随系统深色模式）；右上角箭头一键切换今日/明日课表",
    "v3.5.zilyf · 2026-10-02 01:25" to "小部件点击直达课表页；分享码压缩+紧凑编码（缩短一半以上）；导入改弹窗输入框（可编辑，不再强制读剪贴板）",
    "v3.4.zilyf · 2026-10-02 01:05" to "课表分享码（FAFUSCH1: 开头，同学复制后一键合并/替换导入）；桌面小部件「今日课表」（课表保存即时刷新+半小时自动刷新）",
    "v3.3.zilyf · 2026-10-02 00:40" to "【DeepSeek 审查报告修复】P0 全修：查无结果误判已签收、主题色透明/重启丢失/二次应用；快递状态码补全+网络故障区分+单号归一；课表多时段编辑/单双周冲突/周次上限/单条容错/删除确认；公交末班车入表+文案修正；键盘遮挡/状态栏图标跟随主题/弹窗横屏不裁/开关行可点/输入校验反馈；移除冗余敏感权限+关闭云备份",
    "v3.2.zilyf · 2026-10-01 01:15" to "APP 图标重新设计（渐变+学士帽自适应图标）；官网加小图标；关于页 GitHub 头像（点击可访问）；全量盘查：周次编辑格式修复、越界课程保护、安全性检查",
    "v3.1.zilyf · 2026-10-01 00:35" to "首页保留「首页」标题；官网卡片整体居中；版本号 v3.1.zilyf",
    "v3.0.zhy · 2026-10-01 00:25" to "【稳定版】首页精简：仅保留常用官网并整体居中",
    "v2.24 · 2026-10-01 00:15" to "节数输入框修复（文本与状态分离）：可删空重输、即时刷新，节数 24 可随意调回；点芯片同步文本框",
    "v2.23 · 2026-09-30 23:55" to "亚克力背板圆角修复（模糊层纳入圆角裁切）；每天上课节数真自定义 1-24（根治超 12/11 被自动截断、设置无效的上限 bug）；作息行数跟随节数",
    "v2.22 · 2026-09-30 00:55" to "底栏整体重建（自定义胶囊模型，描边内嵌绘制不断边）；底部黑块根治（系统导航栏对比度遮罩）；每天节数可自定义到 24；七彩推荐色修偏色（标准零漂移）+ 改滑动不截断",
    "v2.21 · 2026-09-30 00:35" to "课程可编辑；连上多节跨行占满多格（冲突左右分栏）；每天上课节数可自定义（选项改为滑动不受截断）；主题色新增小米「色彩风格」（标准/鲜艳/柔和）+ 色温；底栏边框重构（消除模糊毛边+发丝描边）",
    "v2.20 · 2026-09-29 23:55" to "修复添加课程里周几/节次无法选择的 bug（状态不刷新 + 芯片溢出）：改为可观察状态 + 横向滑动选择",
    "v2.19 · 2026-09-29 22:55" to "课表从零重写（修复周几错位等全部旧问题，间距优化）；深色模式黑字问题全局根治（文字颜色统一切题）；检查更新修复（GitHub API 需 User-Agent 导致 403）",
    "v2.18 · 2026-09-29 00:35" to "深色三态（跟随系统/浅色/深色）；课表 bug 修复（周几映射错位/节假日标记找回/学期起始入口）；底栏下拉自动隐藏；检查更新；背景按屏幕尺寸裁切（居中/顶部/底部/适应宽度）并即时刷新；全局亚克力开关；主题色 7 推荐+系统+调色盘自定义；「取件」更名「快递」并与课表换位",
    "v2.17 · 2026-09-28 23:59" to "课表大改版：周日起算、一节一行、教师行、分段周次、多时段、高对比色块、添加界面重做；节次时间/每天节数自定义；全局亚克力；安全区适配；拼多多入口精简",
    "v2.16 · 2026-09-28 23:35" to "深色模式开关；悬浮亚克力底栏；异形屏适配；公交站点竖排；快递多公司兼容；微信身份码自动进入；背景只留自定义；个性化；日志精确到分钟",
    "v2.15 · 2026-09-28 23:00" to "路线图改地图截图；首页农大常用网站；设置页（自定义背景/主题色）",
    "v2.14 · 2026-09-28 00:29" to "公交路线图内置；发车时刻分时段排版；保留邮箱仅不公开 QQ 号",
    "v2.13 · 2026-09-28 00:16" to "移除 QQ 号与 QQ 邮箱（隐私）；含 v2.12 全部更新",
    "v2.12 · 2026-09-27 23:56" to "拼多多身份码微信入口；课表学期校准；公交时刻核实补齐",
    "v2.11 · 2026-09-27 00:16" to "快递查询历史记录；关于页作者信息与代码归属",
    "v2.10 · 2026-09-27 00:00" to "快递查询 API 直出物流轨迹",
    "v2.9 · 2026-09-26 23:30" to "快递 App 内显示；读取剪贴板填单号",
    "v2.8 · 2026-09-26 23:22" to "公交去高德；UI 过渡动画；版本日志折叠",
    "v2.7 · 2026-09-26 23:11" to "关于页精简；电商只留菜鸟/拼多多；快递查询上线",
    "v2.2-v2.6 · 2026-09-26 21:45~23:05" to "底部功能栏/公交筛选/课表手动模式/检测权限化等（详见 CHANGELOG.md）",
    "v1.x-v2.1 · 2026-09-25 23:45 起" to "初版到原生 Material 化（历史版本，详见 CHANGELOG.md）",
)

/**
 * 当前版本对应的日志条目。
 *
 * 按 [BuildConfig.VERSION_NAME] 去匹配 `changelog` 的键（键形如 `v5.2.nmyx · 2026-10-16`），
 * 这样**忘记同步**时也不会把旧版本的日志当成当前版本展示；
 * 万一真的匹配不到（例如打了临时包），退回第一条（约定第一条永远是最新）。
 */
private fun currentChangelog(): Pair<String, String> {
    val v = BuildConfig.VERSION_NAME
    return changelog.firstOrNull { it.first.startsWith("v$v") } ?: changelog.first()
}

/** 设置页 */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var creditsExpanded by rememberSaveable { mutableStateOf(false) }   // 🙏 致谢默认收起
    var showChangelog by rememberSaveable { mutableStateOf(false) }     // 📋 更新日志二级页面
    var showTimeDialog by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showUpdate by rememberSaveable { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }   // B-4：隐私政策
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
                    ThemePrefs.setBgImage(context, file.absolutePath)   // nonce+1，立即刷新
                    Toast.makeText(context, "背景已更换 ✅（可选裁切方式）", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(context, "背景设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        // v6.1：底栏是悬浮玻璃条，内容会从它下面滑过 —— 底部必须自己留出它的高度，
        // 否则最后一张卡（关于/致谢）永远藏在玻璃后面。
        contentPadding = PaddingValues(bottom = bottomBarPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader("设置") }

        // ---- 主题模式（三态）----
        item {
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
                        Modifier
                            .fillMaxWidth()
                            .clickable { ThemePrefs.setAcrylic(context, !ThemePrefs.acrylicEnabled.value) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("全局亚克力效果（需自定义背景）", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = ThemePrefs.acrylicEnabled.value,
                            onCheckedChange = { ThemePrefs.setAcrylic(context, it) },
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { ThemePrefs.setLiquidGlass(context, !ThemePrefs.liquidGlassEnabled.value) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("底栏液态玻璃（实时模糊 / 边缘折射 / 选中胶囊）", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = ThemePrefs.liquidGlassEnabled.value,
                            onCheckedChange = { ThemePrefs.setLiquidGlass(context, it) },
                        )
                    }
                }
            }
        }

        // ---- 背景 + 裁切 ----
        item {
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
                            onClick = { showResetBg = true },   // T8：先弹确认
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

        // ---- 主题色：推荐 + 系统 + 调色盘 ----
        item {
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
                        // 7 推荐色（显示色=实际生效色，防偏色）
                        items(ThemePrefs.THEME_COLORS.size) { i ->
                            val (label, color) = ThemePrefs.THEME_COLORS[i]
                            ColorDot(
                                color = com.campusglass.ui.theme.adjustColorStyle(color),
                                label = label,
                                selected = ThemePrefs.themeColorIndex.value == i + 1,
                            ) { ThemePrefs.setColorIndex(context, i + 1) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showColorPicker = true }) {
                            Text("🎨 调色盘自定义" + if (ThemePrefs.themeColorIndex.value == 8) "（当前生效）" else "")
                        }
                    }
                }
            }
        }

        // ---- ✨ 动效（v5.5：手感交给用户自己调，改完立刻生效）----
        item {
            AcrylicCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("✨ 动效", style = MaterialTheme.typography.titleMedium)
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

                    // 实时预览：不用退出去别的页面试手感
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
                            AnimatedVisibility(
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

        // ---- 个性化 ----
        item {
            AcrylicCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("⚙️ 个性化", style = MaterialTheme.typography.titleMedium)
                    Text("课表字号", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("小", "中", "大").withIndex().toList()) { (i, t) ->
                            FilterChip(
                                selected = ThemePrefs.scheduleFontScale.value == i,
                                onClick = { ThemePrefs.setFontScale(context, i) },
                                label = { Text(t) },
                            )
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { ThemePrefs.setShowWeekend(context, !ThemePrefs.showWeekend.value) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("课表显示周六/周日", style = MaterialTheme.typography.bodySmall)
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

        // ---- 关于 + 检查更新 ----
        item {
            AcrylicCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            painter = painterResource(com.campusglass.R.drawable.github_avatar),
                            contentDescription = "GitHub 头像",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Blank2007"))
                                        )
                                    }
                                },
                        )
                        Column {
                            Text(
                                "农小助 v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                "GitHub · Void_Blank（点击头像可访问）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Text(
                        "取件身份码直达 · 课表与教务同步（考试/成绩/实践课/调停课）· 南平校区公交",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "全部代码由 AI 助手独立编写；需求设计、提示词与测试反馈由 Void_Blank 提供。人出想法，AI 写代码。\n" +
                            "代码编写：Xiaomi-Mimo-V2.6-Pro（v1.0~v4.12）· WorkBuddy AI(DeepSeek-V4.1-Flash)（v4.13 起接棒维护）· DeepSeek Harness(deepseek-v4.1-flash-1017)（v5.5 起接棒维护）",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (showUpdate) {
                        UpdateDialog(onDismiss = { showUpdate = false })
                    }
                    if (showResetBg) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showResetBg = false },
                            title = { Text("恢复默认背景？") },
                            text = { Text("将移除自定义背景图并删除本机图片文件，确定吗？") },
                            confirmButton = {
                                TextButton(onClick = {
                                    val oldPath = ThemePrefs.bgImagePath.value
                                    ThemePrefs.setBgImage(context, "")
                                    runCatching { if (oldPath.isNotBlank()) java.io.File(oldPath).delete() }
                                    showResetBg = false
                                    Toast.makeText(context, "已恢复默认背景并清理图片", Toast.LENGTH_SHORT).show()
                                }) { Text("确定") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showResetBg = false }) { Text("取消") }
                            },
                        )
                    }
                    Text("🔔 启动时自动检查更新", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "打开 App 时是否自动去 GitHub 看有没有新版本（只读版本号与更新日志，不上传任何数据）。" +
                            "选「从不」后仍可随时用下面的按钮手动检查。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(UpdatePolicy.Mode.entries.toList()) { m ->
                            FilterChip(
                                selected = UpdatePolicy.mode == m,
                                onClick = { UpdatePolicy.setMode(context, m) },
                                label = {
                                    Text(
                                        when (m) {
                                            UpdatePolicy.Mode.OFF -> "从不"
                                            UpdatePolicy.Mode.WHEN_OPEN -> "每次打开·弹窗"
                                            UpdatePolicy.Mode.SILENT -> "每次打开·静默"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { UpdatePolicy.clearSkipped(context) }) {
                            Text("清除「已跳过版本」记录", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (UpdatePolicy.skippedTag.isNotBlank()) {
                        Text(
                            "当前已跳过：v${UpdatePolicy.skippedTag}（该版本不再提示，发新版本仍会提示）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                    Button(
                        onClick = { showUpdate = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("🔄 检查更新 · 下载更新") }
                    OutlinedButton(
                        onClick = { showPrivacy = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("📜 隐私政策与数据使用协议") }
                    OutlinedButton(
                        onClick = { showChangelog = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("📋 更新日志（全部版本）") }
                    if (showPrivacy) {
                        PrivacyPolicyDialog(onClose = { showPrivacy = false })
                    }
                }
            }
        }

        // ---- 联系 ----
        item {
            AcrylicCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("📮 联系 · 交流 · 反馈", style = MaterialTheme.typography.titleMedium)
                    Text("GitHub：Void_Blank（Blank2007）", style = MaterialTheme.typography.bodyMedium)
                    Text("邮箱：1553008865@qq.com", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "非常欢迎交流与反馈！不管是发现 Bug、想要新功能，还是想聊聊实现，" +
                            "都欢迎通过 GitHub 或邮件找我。你的每条建议都可能出现在下一个版本里 🚀",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // ---- 致谢（默认收起 + 展开/收起动画）----
        // 设置页底部原本平铺 9 张致谢卡片，把页面拉得很长；改为默认折叠，
        // 想看的人点一下展开，不影响正常设置流程。
        //
        // 整块塞进**一个 item**：AnimatedVisibility 没法在 LazyListScope 里包住 items，
        // 而 9 张卡片本来也不需要懒加载。
        // 展开 = 从上往下撑开 + 淡入；收起 = 向上收拢 + 淡出；箭头旋转 180°（比直接换 ▾/▴ 字符顺滑）。
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val m = motionSpec()
                val arrowRot by animateFloatAsState(
                    targetValue = if (creditsExpanded) 180f else 0f,
                    animationSpec = m.fluid,
                    label = "creditArrow",
                )
                TextButton(
                    onClick = { creditsExpanded = !creditsExpanded },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (creditsExpanded) "🙏 致谢 · 收起"
                        else "🙏 致谢（开源项目与数据来源 · ${credits.size} 项）",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "▾",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .rotate(arrowRot),
                    )
                }
                // 展开/收起统一走 Motion 令牌：展开带一点回弹（内容"弹"出来），收起走高阻尼快速收拢。
                // 手写 tween 的问题是中段匀速感明显，和底栏、Tab 切换的手感割裂。
                AnimatedVisibility(
                    visible = creditsExpanded,
                    enter = m.revealEnter,
                    exit = m.revealExit,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        credits.forEach { c ->
                            AcrylicCard(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(c.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "作者：${c.author} · 许可：${c.license}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(c.usage, style = MaterialTheme.typography.bodySmall)
                                    OutlinedButton(onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url)))
                                        }
                                    }) {
                                        Text(
                                            c.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTimeDialog) {
        PeriodTimesDialog(onDismiss = { showTimeDialog = false })
    }
    if (showColorPicker) {
        ColorPickerDialog(onDismiss = { showColorPicker = false })
    }
    if (showChangelog) {
        ChangelogPage(onClose = { showChangelog = false })
    }
}

/** 动效卡片里「标题 + 说明 + 开关」的一行（两块开关共用，省得重复写 Row） */
@Composable
private fun MotionSwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Text(
                desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ColorDot(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    // 选中态动画：色点放大 6% + 描一圈边。原来只有文字变粗，选中的是哪个圈很不明显。
    val m = motionSpec()
    val sel by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (m.reduceMotion) {
            androidx.compose.animation.core.tween(0)
        } else {
            m.fluid
        },
        label = "colorDotSel",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pressable(pressedScale = 0.9f, onClick = onClick),
    ) {
        Box(
            Modifier
                .size(34.dp)
                .graphicsLayer {
                    val s = 1f + 0.06f * sel
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(color)
                .then(
                    if (sel > 0.01f) {
                        Modifier.border(
                            width = (1.5f + 1f * sel).dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f * sel),
                            shape = CircleShape,
                        )
                    } else Modifier
                )
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** 调色盘：色彩风格（小米风格）+ 色温 + RGB 自定义 */
@Composable
private fun ColorPickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val base = ThemePrefs.customColor.value
    var r by remember { mutableFloatStateOf(base.red * 255f) }
    var g by remember { mutableFloatStateOf(base.green * 255f) }
    var b by remember { mutableFloatStateOf(base.blue * 255f) }
    var styleState by remember { mutableIntStateOf(ThemePrefs.colorStyle.value) }
    var tempState by remember { mutableFloatStateOf(ThemePrefs.colorTemp.value) }
    val raw = Color(r.toInt(), g.toInt(), b.toInt())   // P0-2：三分量构造，不靠 Int 重载
    val preview = com.campusglass.ui.theme.adjustColorStyle(raw, style = styleState, temp = tempState)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🎨 调色盘") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 480.dp)          // UI-5：横屏/大字号不截断
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(CircleShape)
                        .background(preview)
                )
                Text("色彩风格（像小米色彩风格）", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("标准", "鲜艳", "柔和").forEachIndexed { i, t ->
                        FilterChip(
                            selected = styleState == i,
                            onClick = { styleState = i },   // SET-1：仅预览，确认才写盘
                            label = { Text(t) },
                        )
                    }
                }
                Text("色温（冷 ${if (tempState < 0) "❄" else if (tempState > 0) "🔥" else "—"} 暖）", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = tempState,
                    onValueChange = { tempState = it },   // SET-1：仅预览，确认才写盘
                    valueRange = -20f..20f,
                )
                HorizontalDivider()
                Text("红 ${r.toInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = r, onValueChange = { r = it }, valueRange = 0f..255f)
                Text("绿 ${g.toInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = g, onValueChange = { g = it }, valueRange = 0f..255f)
                Text("蓝 ${b.toInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = b, onValueChange = { b = it }, valueRange = 0f..255f)
                Text(
                    "预览色：#" + preview.toArgb().toUInt().toString(16).uppercase().takeLast(6),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                ThemePrefs.setColorStyle(context, styleState)
                ThemePrefs.setColorTemp(context, tempState)
                ThemePrefs.setCustomColor(context, raw)      // P0-4：存原始色，主题只应用一次 adjust
                onDismiss()
            }) { Text("使用此色") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 节次时间 / 每天节数 / 学期起始日 */
@Composable
private fun PeriodTimesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val times = remember { mutableStateOf(PeriodTable.all(context)) }
    var perDayState by remember { mutableIntStateOf(PeriodTable.periodsPerDay(context)) }
    var perDayText by remember { mutableStateOf(PeriodTable.periodsPerDay(context).toString()) }   // 文本与状态分离，支持清空重输
    var termStartText by remember { mutableStateOf(ScheduleStore.termStart(context).toString()) }
    var dateError by remember { mutableStateOf("") }   // SET-3

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("⏰ 节次与学期设置") },
        text = {
            Column(
                Modifier
                    .height(460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("每天上课节数（最多 24，可自定义）", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items((4..12).toList()) { n ->
                        FilterChip(
                            selected = perDayState == n,
                            onClick = {
                                perDayState = n
                                perDayText = n.toString()
                            },
                            label = { Text("$n") },
                        )
                    }
                }
                OutlinedTextField(
                    value = perDayText,
                    onValueChange = { v ->
                        perDayText = v.filter { it.isDigit() }.take(3)   // 可删空、可重输，即时刷新
                        perDayText.toIntOrNull()?.let { perDayState = it.coerceIn(1, 24) }
                    },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("自定义每天节数（1-24，可清空后输 13、15 等）") },
                )
                if (perDayText.isNotBlank() && perDayText.toIntOrNull()?.let { it !in 1..24 } == true) {
                    Text("输入超出 1-24 范围，已按边界调整为 $perDayState",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall)
                }
                OutlinedTextField(
                    termStartText, { termStartText = it },
                    Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("学期起始日（第一周的周日，如 2026-08-30）") },
                )
                if (dateError.isNotBlank()) {
                    Text(dateError, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                times.value.take(perDayState).forEachIndexed { i, t ->
                    val start = remember(t) { mutableStateOf(t.substringBefore("-")) }
                    val end = remember(t) { mutableStateOf(t.substringAfter("-")) }
                    Text("第${i + 1}节", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(start.value, { v: String ->
                            // SET-2：只允许数字和冒号，防止逗号/横杠破坏存储格式
                            val nv = v.filter { ch -> ch.isDigit() || ch == ':' }.take(5)
                            start.value = nv
                            times.value = times.value.toMutableList().also { it[i] = "${start.value}-${end.value}" }
                        }, Modifier.weight(1f), singleLine = true, label = { Text("上课") })
                        OutlinedTextField(end.value, { v: String ->
                            val nv = v.filter { ch -> ch.isDigit() || ch == ':' }.take(5)
                            end.value = nv
                            times.value = times.value.toMutableList().also { it[i] = "${start.value}-${end.value}" }
                        }, Modifier.weight(1f), singleLine = true, label = { Text("下课") })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                // SET-3：日期校验反馈，不再静默吞异常
                val d = runCatching { java.time.LocalDate.parse(termStartText) }.getOrNull()
                if (d == null) {
                    dateError = "日期格式不对，应为 2026-08-30（横杠分隔）"
                    return@Button
                }
                if (!ScheduleStore.setTermStart(context, d)) {
                    dateError = "学期起始日需在 2000-2100 年之间"
                    return@Button
                }
                dateError = ""
                // T2：节次时间格式校验（HH:mm）
                val timeRe = Regex("^\\d{1,2}:\\d{2}$")
                var badRow = -1
                times.value.forEachIndexed { i, t ->        // V4-13：校验全部（=保存范围）
                        val a = t.substringBefore("-"); val b = t.substringAfter("-")
                        val okA = a == "未设置" || (timeRe.matches(a) && runCatching {
                            a.split(":")[0].toInt() < 24 && a.split(":")[1].toInt() < 60
                        }.getOrDefault(false))
                        val okB = b == "未设置" || (timeRe.matches(b) && runCatching {
                            b.split(":")[0].toInt() < 24 && b.split(":")[1].toInt() < 60
                        }.getOrDefault(false))
                        if ((!okA || !okB) && badRow < 0) badRow = i + 1
                    }
                if (badRow > 0) {
                    dateError = "第 $badRow 节时间格式不对，请用 08:00 这种 HH:mm 格式"
                    return@Button
                }
                PeriodTable.save(context, times.value)
                PeriodTable.setPeriodsPerDay(
                    context,
                    perDayText.toIntOrNull()?.coerceIn(1, 24) ?: perDayState,
                )
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    PeriodTable.reset(context)          // T8：恢复默认作息
                    times.value = PeriodTable.all(context)
                    perDayState = PeriodTable.periodsPerDay(context)
                    perDayText = perDayState.toString()
                    Toast.makeText(context, "已恢复默认作息", Toast.LENGTH_SHORT).show()
                }) { Text("恢复默认作息") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}



/**
 * 📋 更新日志二级页面（全屏）。
 *
 * 入口：「检查更新」弹窗（发现新版本 / 已是最新都能进）与设置页「关于」卡片。
 * 列出 [changelog] 全部条目，当前版本置顶高亮并标注「当前版本」。
 *
 * 为什么用全屏 Dialog 而不是导航目的地：本 App 是单 Activity + 底栏 tab 状态切换
 * （`MainActivity` 里没有 NavHost），为单独一个只读页面引入导航栈不划算 ——
 * 全屏 Dialog 视觉等价，退出即关闭，不会干扰底栏与返回逻辑。
 */
@Composable
fun ChangelogPage(onClose: () -> Unit) {
    val currentVer = currentChangelog().first
    Dialog(
        onDismissRequest = onClose,
        // usePlatformDefaultWidth=false → 铺满屏幕；decorFitsSystemWindows=false → 自己处理 inset，
        // 让背景色能铺到状态栏/导航栏后面（与 App 的 edge-to-edge 观感一致）
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("📋 更新日志", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "当前 v${BuildConfig.VERSION_NAME} · 共 ${changelog.size} 个版本",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                    TextButton(onClick = onClose) { Text("关闭") }
                }
                HorizontalDivider()
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 12.dp,
                        bottom = bottomBarPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(changelog) { (ver, desc) ->
                        val isCurrent = ver == currentVer
                        AcrylicCard(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        ver,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (isCurrent) {
                                        Text(
                                            "当前版本",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Text(desc, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 检查更新弹窗 v4（审查 U1-U7 修复）：sha256/包名校验 · 可取消 · 旋转不丢 · 安装预检 · 残包清理。
 *
 * v4.18：改为 public 并支持 [prefetched]——启动时自动检查已拿到结果，直接复用，不再重复请求 GitHub。
 * v5.3：已是最新版本时在弹窗内补显本版更新内容，并提供「📋 全部日志」进入 [ChangelogPage]。
 */
@Composable
fun UpdateDialog(onDismiss: () -> Unit, prefetched: UpdateCheck? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(prefetched == null) }
    var info by remember { mutableStateOf<String?>(prefetched?.message) }
    var check by remember { mutableStateOf<UpdateCheck?>(prefetched) }
    var dlInfo by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf(false) }
    var dlJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var showAllLog by remember { mutableStateOf(false) }      // 📋 全部更新日志二级页面
    val prefs = remember { context.getSharedPreferences("update", android.content.Context.MODE_PRIVATE) }

    // U6：打开弹窗即清理历史残包（保留正在安装的）
    LaunchedEffect(Unit) {
        runCatching {
            val dir = java.io.File(context.getExternalFilesDir(null), "updates")
            val keep = prefs.getString("ready_path", "") ?: ""
            dir.listFiles()?.forEach { if (it.absolutePath != keep) it.delete() }
        }
        if (prefetched != null) return@LaunchedEffect          // v4.18：启动时已查过，直接复用
        val r = withContext(Dispatchers.IO) { checkUpdate() }
        info = r.message
        check = r
        checking = false
    }

    // U5：已有下载完成的安装包 → 提供「继续安装」
    val readyPath = prefs.getString("ready_path", "") ?: ""
    val readyFile = if (readyPath.isNotBlank()) java.io.File(readyPath) else null
    val hasReady = readyFile != null && readyFile.exists()

    fun launchInstall(apk: java.io.File) {
        dlInfo = "调起安装（安装完成后自动删除安装包）"
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", apk,
        )
        val it = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(it) }.onFailure {
            dlInfo = "无法调起安装：请允许本应用安装应用，或点「浏览器下载」"
        }
    }

    // 「确认已是最新」才补显本版日志；检查失败（网络/限流）时不显示，避免看起来像版本信息
    val isUpToDate = !checking && check?.newTag == null && (info ?: "").contains("已是最新版本")

    AlertDialog(
        onDismissRequest = {
            if (!downloading) { dlJob?.cancel(); onDismiss() }     // U4：下载中可取消而非被困
        },
        title = { Text("🔄 检查更新") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (checking) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            Modifier.size(20.dp), strokeWidth = 2.dp,
                        )
                        Text("正在检查更新…", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(info ?: "", style = MaterialTheme.typography.bodySmall)
                    if (dlInfo.isNotBlank()) {
                        Text(dlInfo, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    // 已是最新 → 顺手把**当前版本**改了什么显示出来，不用再翻日志
                    if (isUpToDate) {
                        val (ver, desc) = currentChangelog()
                        HorizontalDivider(Modifier.padding(vertical = 2.dp))
                        Text(
                            "本版更新内容（$ver）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(desc, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            val c = check
            when {
                downloading -> {
                    TextButton(onClick = {                                   // U4/V4-6：取消下载（真打断+清半成品）
                        dlJob?.cancel()
                        downloading = false
                        dlInfo = "已取消下载"
                        runCatching {
                            java.io.File(context.getExternalFilesDir(null), "updates")
                                .listFiles()?.forEach { it.delete() }
                        }
                    }) { Text("取消下载") }
                }
                hasReady -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { launchInstall(readyFile) }) { Text("继续安装已下载的更新") }
                        TextButton(onClick = {
                            readyFile.delete()
                            prefs.edit().remove("ready_path").apply()
                            dlInfo = "已删除下载的安装包"
                        }) { Text("删除") }
                    }
                }
                !checking && c?.newTag != null -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                // U3：安装未知应用预检 + 去设置
                                if (!context.packageManager.canRequestPackageInstalls()) {
                                    dlInfo = "请先允许本应用安装应用（点「去设置」开启后回来重试）"
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                android.net.Uri.parse("package:" + context.packageName),
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                    return@Button
                                }
                                // B-2：无完整性校验信息（sha256 / Ed25519 签名）时禁用直接安装
                                if (c.sha256 == null || c.sigUrl == null) {
                                    dlInfo = "⛔ 该版本发布方未提供完整校验信息（SHA-256 / Ed25519 签名），" +
                                        "已禁用直接安装，请用「浏览器下载」"
                                    return@Button
                                }
                                downloading = true
                                dlInfo = "正在下载 v${c.newTag}…"
                                dlJob = scope.launch {
                                    // B-2：tag 白名单净化（防注入 URL）
                                    val tag = c.newTag.replace(Regex("[^A-Za-z0-9._-]"), "").take(32)
                                    val url = c.downloadUrl
                                        ?: "https://github.com/Blank2007/fafu-campus-assistant/releases/" +
                                        "download/v$tag/FAFU-Campus-Assistant-v$tag.apk"
                                    val name = c.fileName ?: "FAFU-Campus-Assistant-v$tag.apk"
                                    val res = try {
                                    withContext(Dispatchers.IO) {
                                      kotlinx.coroutines.runInterruptible {
                                        runCatching {
                                            val dir = java.io.File(
                                                context.getExternalFilesDir(null), "updates"
                                            ).apply { mkdirs() }
                                            val file = java.io.File(dir, name)
                                            // U1：sha256 + 包名校验（B-2：无指纹一律拒绝）
                                            // 说明：c.sha256 已由上方「无校验信息则禁用直接安装」的守卫保证非空，
                                            //       此处不再重复判空（原 `expect == null ||` 恒为 false，编译器已告警）
                                            val expect = c.sha256
                                            // v6.2：不再每次清空整个目录 —— 同名包留着，断线后重试可以续传。
                                            // （原来一次超时就把 2MB 半成品扔掉、下次从头再来，国内直连 GitHub
                                            //   几乎必然在同一进度再次断掉，用户看到的是"永远下不完"。）
                                            dir.listFiles()?.forEach { if (it.name != name) it.delete() }
                                            // v6.2：本地已是完整的同一个包（上次下载成功、只卡在签名）→ 不重下
                                            val complete = file.exists() && file.length() > 0 &&
                                                sha256Of(file).equals(expect, ignoreCase = true)
                                            if (complete) {
                                                dlInfo = "安装包已在本地，正在校验…"
                                            } else {
                                                downloadWithResume(url, file) { done, total ->
                                                    dlInfo = if (total > 0) {
                                                        "正在下载 v$tag… ${(done * 100 / total).toInt()}%"
                                                    } else {
                                                        "正在下载 v$tag…（已下 ${done / 1024} KB，正在续传）"
                                                    }
                                                }
                                            }
                                            if (!sha256Of(file).equals(expect, ignoreCase = true)) {
                                                file.delete()
                                                return@runCatching null to "校验失败：文件指纹不匹配，已删除（可去浏览器下载）"
                                            }
                                            // B-2：Ed25519 验签（信任根=应用内置公钥，防发布渠道被篡改）
                                            // v6.2：签名要单独下一次。下不到 ≠ 验不过 —— 网络失败保留安装包，
                                            //        下次点「直接下载安装」会跳过下载、只补下签名。
                                            dlInfo = "安装包校验通过，正在下载签名…"
                                            val sigBytes = fetchSigBytes(c.sigUrl)
                                            if (sigBytes == null) {
                                                return@runCatching null to
                                                    "签名文件没下下来（网络不畅），安装包已保存 —— 再点一次「直接下载安装」只补下签名"
                                            }
                                            val sigOk = runCatching { UpdateVerify.verifyEd25519(file, sigBytes) }
                                                .getOrDefault(false)
                                            if (!sigOk) {
                                                file.delete()
                                                return@runCatching null to
                                                    "签名验证没通过（安装包可能在下载途中损坏），已删除，请重下一次或走浏览器下载"
                                            }
                                            val pkgOk = runCatching {
                                                @Suppress("DEPRECATION")
                                                val pi = context.packageManager
                                                    .getPackageArchiveInfo(file.absolutePath, 0)
                                                pi?.packageName == context.packageName
                                            }.getOrDefault(false)
                                            if (!pkgOk) {
                                                file.delete()
                                                return@runCatching null to "校验失败：安装包不是本应用，已删除"
                                            }
                                            file to ""
                                        }.getOrElse {
                                            null to "下载失败：${it.message ?: "网络异常"}（再点一次会接着已下载的部分续传）"
                                        }
                                      }
                                    }
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e     // V4-6：取消必须冒泡（不当网络异常）
                                    }
                                    downloading = false
                                    val (apk, err) = res
                                    if (apk == null) {
                                        dlInfo = err.ifBlank { "下载失败，可点「浏览器下载」试试" }
                                    } else {
                                        prefs.edit().putString("ready_path", apk.absolutePath).apply()   // U5
                                        dlInfo = "下载完成，已通过 SHA-256 + Ed25519 签名校验 ✅"
                                        launchInstall(apk)
                                    }
                                }
                            },
                            enabled = !downloading,
                        ) { Text("⬇️ 直接下载安装") }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    // v6.5：落到这一版的发布页（/releases/tag/vX.Y）；实在不知道版本
                                    // 才退回 /releases/latest。原来写死 /releases —— 用户点开看到的
                                    // 是所有版本的列表，还得自己在里面找最新那条。
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(com.campusglass.update.releasePageUrl(c?.newTag)),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                        ) { Text("🌐 浏览器下载") }
                    }
                }
                !checking -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { showAllLog = true }) { Text("📋 全部日志") }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
            }
        },
        dismissButton = {
            // v6.2：只在「正在检查」时给取消。原来这里无条件显示「取消」，
            // 而 confirmButton 在「已是最新」分支里已有「关闭」、「发现新版」分支里已有「以后再说」——
            // 三个按钮并排出现「取消 / 全部日志 / 关闭」，取消和关闭是同义重复。
            // v6.2：「发现新版」态把关闭入口放在 dismissButton —— 挤在 confirmButton 的 Row 里
            // 三个按钮会横向溢出（模拟器实测「以后再说」被压成竖排单字、几乎点不到）。
            when {
                checking -> TextButton(onClick = onDismiss) { Text("取消") }
                !downloading && check?.newTag != null ->
                    TextButton(onClick = onDismiss) { Text("以后再说") }
            }
        },
    )

    // 二级页面：叠在检查更新弹窗之上（后声明 → 后加入窗口 → 显示在上层），
    // 关掉后仍回到弹窗，不会丢失刚才的检查结果
    if (showAllLog) ChangelogPage(onClose = { showAllLog = false })
}

/**
 * v6.2：带断点续传与自动重试的下载。
 *
 * 起因（模拟器实测）：国内直连 GitHub 的资产 CDN 很不稳，3.2MB 的包下到 67% 就 readTimeout；
 * 旧实现一次失败即作废、重试从头开始，于是每次都在同一个位置断，用户以为「检查更新坏了」。
 *
 * 现在失败最多重试 3 次，每次用 Range 从已有字节处续传；服务端不支持 Range（返回 200）时
 * 自动退回整包重下。文件完整性交给上层的 SHA-256 + Ed25519 校验兜底 —— 残缺包过不了校验
 * 会被删掉，所以这里不追求下载本身"看起来正确"。
 *
 * 阻塞函数，调用点已经在 Dispatchers.IO 里。
 */
private fun downloadWithResume(
    url: String,
    file: java.io.File,
    onProgress: (done: Long, total: Long) -> Unit,
) {
    var lastErr: Throwable? = null
    for (attempt in 0 until 3) {
        try {
            val have = if (file.exists()) file.length() else 0L
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 25_000
            if (have > 0) conn.setRequestProperty("Range", "bytes=$have-")
            val code = conn.responseCode
            if (code == 416) {
                // 本地文件的字节数已经不小于服务端（上次其实下完了、只是没校验过），
                // 续传点越界会被服务端拒绝，这里清空重来
                conn.disconnect()
                file.delete()
                throw java.io.IOException("续传点越界，已清空重下")
            }
            if (code != 200 && code != 206) {
                conn.disconnect()
                throw java.io.IOException("HTTP $code")
            }
            // 206 = 服务端接受 Range，从 have 处接着写；200 = 从头给，已下的部分作废
            val resume = code == 206 && have > 0
            val already = if (resume) have else 0L
            val bodyLen = conn.contentLengthLong          // 206 时是剩余长度
            val total = if (resume && bodyLen > 0) already + bodyLen else bodyLen
            java.io.FileOutputStream(file, resume).use { out ->
                conn.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    var done = already
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
            conn.disconnect()
            // 总量已知但拿到的字节不够：当作中断，交给下一轮续传
            if (total > 0 && file.length() < total) {
                throw java.io.IOException("连接中断，已下载 ${file.length()}/$total")
            }
            return
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e                                       // 用户点了「取消下载」，必须冒泡
        } catch (e: Throwable) {
            lastErr = e
            if (attempt < 2) onProgress(file.length(), -1L)   // 负数总量 = 上层显示「正在续传」
        }
    }
    throw lastErr ?: java.io.IOException("网络异常")
}

/**
 * v6.2：下载签名文件（.sig，64 字节）。
 *
 * 国内直连 GitHub 的 release 资产 CDN 握手极慢，模拟器实测 15 秒超时不够；这里 30 秒 + 两次重试，
 * 并且**把「下不到」和「验不过」分开报** —— 旧实现把网络失败也吞成 false，
 * 用户看到的是「Ed25519 签名验证未通过」，等于告诉他安装包被篡改了。
 * 返回 null 表示网络没拿到（调用方保留已下载的安装包，下次点重试只补下签名）。
 */
private fun fetchSigBytes(url: String, attempts: Int = 2): ByteArray? {
    repeat(attempts) {
        try {
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 30_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "CampusGlass-Update")
            val code = conn.responseCode
            val bytes = if (code == 200) conn.inputStream.use { it.readBytes() } else null
            conn.disconnect()
            if (bytes != null && bytes.isNotEmpty()) return bytes
        } catch (_: Throwable) {
            // 网络问题：留给下一次重试，最终返回 null 由调用方给出「签名没下下来」的提示
        }
    }
    return null
}

/** U1：文件 sha256 */
private fun sha256Of(file: java.io.File): String {
    val md = java.security.MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}
