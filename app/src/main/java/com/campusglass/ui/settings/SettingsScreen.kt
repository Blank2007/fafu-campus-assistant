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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Widgets
import com.campusglass.BuildConfig
import com.campusglass.update.UpdateCheck
import com.campusglass.update.UpdatePolicy
import com.campusglass.update.checkUpdate
import com.campusglass.update.directInstallBlocker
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

/** 更新日志页只列最近这么多个版本；更早的去仓库 CHANGELOG.md 看，页面底部有入口（v6.7.3 起） */
private const val CHANGELOG_SHOWN = 5
private const val CHANGELOG_URL = "https://github.com/Blank2007/fafu-campus-assistant/blob/main/CHANGELOG.md"

private val changelog = listOf(
    "v6.7.7 · 2026-12-15" to "换周不再空一页：① 以前左右滑动换周，松手后是两段串行动画——先把旧表整张滑出屏幕，滑完才切到新表、新表再从另一侧滑进来；两段之间屏幕上没有表，中间必然空一页（滑得慢时最明显）；② 现在改成三页同时在场：上一周在左、下一周在右、当前周居中，拖动时三页一起跟手走，松手后整体收拢到相邻那页，任何时刻屏里都有内容，不会再闪空白；③ 换周与归零放在同一次快照里提交，不会出现「先闪回旧表一帧再变新表」；④ 边界阻尼（第 1 周往右、最后一周往左）、松手阈值（64dp 或 600dp/s）、拖得越远收得越快都不变，「减少动效」仍是直接换表不滑动；⑤ 单测 198 条全绿。",
    "v6.7.6 · 2026-12-15" to "换周只留位移：① 课表左右滑动换周时那层交叉淡入淡出撤掉了 —— 旧表整张滑走、新表从另一侧滑进来，全程只有位移，不再叠一层透明度（两层叠上去看着像画面糊了一下）；② 滑出的时长按手指已经拖过的距离给，拖得越远收得越快，不会松手后还慢慢走完；③ 点周次芯片切换直接换表，不做转场动画；④ 本版功能等于 v6.7.5 全部（考试备注、课表备份搬家、滑动换周、校历可展开、更新来源与下载地址自选、返回键回到「更多」），v6.7.5 因这处动效已撤回 —— 装过 6.7.5 的直接覆盖装这版即可；⑤ 单测 198 条全绿。",
    "v6.7.5 · 2026-12-14" to "考试备注 + 课表备份搬家 + 左右滑动换周 + 校历可展开 + 更新来源与下载地址自选：① 考试可以加备注——教务排的考试和自建考试都能点开详情、里面新增备注栏，四六级准考证号、考场提醒这类「教务不排但自己要知道」的信息随手记，考试列表卡片和首页「最近考试」都会显示，重启不丢（只存本机，不写进任何联网请求）；② 课表备份搬到同步页——以前「从备份恢复」条幅挂在课表页，现在撤了，改在同步页右上角「备份」：打开就看得到当前课表多少个时段、上次备份是什么时候（手动备份 / 数据损坏备份）、多少时段，一键备份当前课表、一键从备份恢复；同步不再自动覆盖前备份（回滚靠你自己认可的那份备份），所以本机课表非空而从来没备份过时，点「同步」会先问一句「先备份课表再同步？」，可先备份 / 取消 / 直接同步；从没备份过时「从备份恢复」是灰的；③ 课表左右滑动换周——手指在课表上左滑下一周、右滑上一周，带阻尼与阈值（滑不够会弹回原位），点周次芯片、点课程编辑照旧；④ 首页校历卡可展开——以前只显示最近三条，现在默认折叠成「进行中 + 最近三条未开始」，点「展开全部」看整学期，已经过去的条目降透明度并标「已结束」，再点「收起」；⑤ 检查更新写明下载来源——弹窗里标出「📡 下载来源：Gitee 主通道 / GitHub 备用通道」，一眼知道这次是问哪家拿到的信息；⑥ 「浏览器下载」地址自己选——不再替你决定，点开后列出「Gitee（主通道）」和「GitHub（备用地址）」两个安装包直链，哪家打得开点哪家；⑦ 返回键不再直接退出——学业页从「更多」点进某个模块后按返回，回到「更多」列表而不是退出 App，二级页左上角也补了看得见的返回箭头；⑧ 单测 198 条全绿。",
    "v6.7.4 · 2026-12-06" to "「浏览器下载」直接下安装包：① 检查更新弹窗里那个按钮以前打开的是这一版的发布页，还得自己再点一次资产链接；现在直接给安装包直链，点了就开始下载（Gitee / GitHub 各用各的地址）；② 直链缺失或不安全（非 https、长得离谱）时自动退回发布页，不会给个点不开的地址；③ Gitee 的下载服务器把 .apk 标成了 zip 类型，Chromium 系浏览器会存成 .apk.zip —— 这时弹一句提醒「下载完把后缀改回 .apk 就能装」，GitHub 通道不会弹；④ 单测 183 条全绿。",
    "v6.7.3 · 2026-12-05" to "学业页模块化 + 三个新模块 + 评教拦截提示 + 关于页重做：① 学业页的切换条已经 6 段，再加「学分进度 / 往年成绩 / 个人信息」就是 9 段、标签必被截断，所以把模块抽成一层：默认只在切换条里放「课表」和「考试」，其余收进最后一格「更多」（每行带一句当前数据，如「成绩 5 条」「已修 20 学分」），右上角「调节」按钮自己勾选常驻（最多 4 个，全不选回到默认）；② 新增学分进度：已修 / 计划学分 + 完成度进度条、「还差的必修课」逐门列出、每学期绩点；③ 新增往年成绩：成绩页按「学年=全部 / 学期=全部」读一次，按学期分组给学分合计与加权绩点；④ 新增个人信息：学院 / 专业 / 行政班 / 入学日期 / 宿舍号 / 学制六项，手机号、家庭住址、父母信息、籍贯、出生日期、证件照一概不读不存；成绩页被评教挡住时，学院这三项改从个人信息页兜底；⑤ 修掉一个误会：学期没做评教时，教务会把成绩 / 班级课表 / 培养计划 / 等级考试 / 个人信息统一换成一个 214 字节的提示页（HTTP 还是 200），App 以前当成「页面结构变了」，现在认出来后在结果页顶部弹红卡，直接告诉你「先去教务完成教学评价」，不再堆五条失败；⑥ 抓取失败的页面不再补一句「可能被重定向到登录页」的糊话，失败原因只说一遍；⑦ 学业页标题改成「早上好，XXX 同学」这种问候（5~8 / 9~10 / 11~12 / 13~17 / 18~22 / 其余 六档），姓名只在同步时从教务首页读、只存本机、只用于问候，每分钟走一次表；⑧ 设置页一级只剩 5 行（外观 / 课表 / 动效 / 桌面小部件 / 关于），关于页重做：最上面是推荐卡片（含 iOS 版「爱发福」ifafu.cn），版本卡头像换成本应用图标，致谢默认收起；⑨ 隐私政策补第 7 条；⑩ 单测 181 条全绿（新增评教页识别、空页沉默、问候、学分与往年成绩归类）；⑪ 发布当轮实测发现 Gitee 主通道的「直接下载安装」被 sha256 门槛挡住（Gitee 资产没有 digest，等于主通道装不了），准入判断改成只卡 Ed25519 签名、sha256 有才校验，模拟器上 Gitee 直接安装已走通。已知限制：评教没做完时那五页教务一律拦着，App 侧绕不过去；补考页仍是教务自己报错；空教室查询还没接。",
    "v6.7 · 2026-12-02" to "检查更新换主通道：① 以前 App 只问 GitHub 拿最新发布，国内经常连不上接口、装包也下不动，结果就是一句「检查失败」；现在按「Gitee 优先、GitHub 备用」的顺序试，Gitee 拿到「安装包 + 签名文件」就用它，拿不到再自动落回 GitHub，失败时把两边的原因一起告诉你（域名解析失败 / 连接超时 / 接口限流 / 还没发布）；② GitHub 通道保留不删 —— v6.6 及更早的装机里检查更新写死了 GitHub 地址，只能靠它拿到更新；③ 「浏览器下载」跟着走：哪个渠道查到的就打开哪家的这一版发布页；④ Gitee 的「最新版」接口会把预发布当最新、资产也不带哈希，所以 Gitee 侧自己挑正式版，完整性照旧靠 .apk.sig 验签，缺签名的发布一律跳过；⑤ 单测 165 条全绿。",
    "v6.6 · 2026-12-01" to "设置页重做 + 桌面小部件 + 自建考试 + 课表字号可调 + 动效修复：① 设置页原来是一整页长列表，主题、动效、课表、小部件、关于全堆在一起，现在拆成子页面，一级列表每项直接显示当前值（如「12 sp · 课名+地点 · 含周末」「速度 标准」）：外观（主题模式、亚克力、液态玻璃、主题色预设 + 自定义取色 + 色系色温）、动效（速度、按压反馈、切页样式、减少动效、一键恢复默认）、课表（字号滑杆、格子显示内容、显示周末）、桌面小部件（两张卡片）、关于；② 课表格子里的字以前写死三档小字号，长课名被裁成「网络课程（在…」，教师地点也常显示不全——现在字号 8~16sp 自己调（默认 10sp），行高按字号派生，格子装不下就按 0.5sp 步进自动缩字（下限 6sp），副行按主字号 0.92 倍、行距 1.22 倍，长课名和地点都能看全；③ 格子内容三档：全部 / 只课名 / 课名 + 地点，另可开关是否显示周末；④ 新增「自建考试」：教务只排期末考试，四六级、计算机等级、教资这类系统里根本不显示，现在考试段顶部可添加（名称/日期/开始/结束/地点/备注），列表、首页最近考试卡、倒计时全部复用同一套渲染与排序，可编辑可删除；关掉「保存学号和密码」也不影响，它存在本机、同步不会冲掉；⑤ 桌面小部件两张：今日课表 2x1（今天第几周、今天有哪些课）、取件身份码 2x1（左半边淘宝、右半边拼多多，各自直达取件码）；⑥「添加到桌面」在部分定制系统/第三方桌面上点了完全没反应——那类桌面明明支持系统接口，调用后却什么都不弹，App 侧感知不到，现在失败时不再只给一闪而过的 Toast，改成弹出手动添加三步（设置页、课表页提示条、取件页提示条三处都改），设置页卡片里也常驻一行「没弹出确认框？按手动添加三步走」；⑦ 取件小部件在个别桌面报「无法加载微件」，根因是中间那条分隔线用了裸 View（RemoteViews 不允许），改成 1dp 的 TextView 画线；竖长格子里自动改成淘宝在上、拼多多在下（新增竖版布局，按桌面给的格子宽高比切换），横格子仍是左淘宝右拼多多；⑧ 学业页点「课表」段以前是硬切、没有过渡（课表段是 if 早退、根本没进过场动画），现在课表常驻、按 180ms 淡入 + 36px 上浮显隐，其余段仍交叉淡入；课表切周以前只叠了透明度、看着像没动效，现在淡入 + 轻微上浮，看得出「换了一张表」，减少动效开启时直接换表；⑨ 课表页与取件页那张占小半屏的小部件提示大卡改成一行（图标 + 一句话 + 添加 + ×），关掉后不再出现，两页各自记；⑩ Manifest 补 queries（淘宝、拼多多及其 scheme）与透明中转 Activity，否则 Android 11+ 查不到这些包、取件直达失效；⑪ 单测 159 条全绿（新增自建考试 5 条、课表排版 8 条）",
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
    // v6.6 方案 A：主页面只留「分组 + 当前值摘要」，具体开关都收进二级页。
    // v6.8.1：版本信息 / 自动更新 / 隐私政策 / 更新日志 / 联系方式 / 致谢 全部收进「关于」二级页，
    // 主页面现在就是 5 行入口，一屏放得下。
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    var showSchedulePage by rememberSaveable { mutableStateOf(false) }
    var showMotionPage by rememberSaveable { mutableStateOf(false) }
    var showWidgetPage by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }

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

        // ---- 五个二级页入口（各行的摘要读的是当前状态，改完返回会自动跟着变）----
        item {
            AcrylicCard(Modifier.fillMaxWidth()) {
                Column {
                    SettingNavRow(
                        icon = Icons.Filled.Palette,
                        title = "外观",
                        summary = appearanceSummary(),
                    ) { showAppearance = true }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingNavRow(
                        icon = Icons.Filled.School,
                        title = "课表",
                        summary = scheduleSummary(),
                    ) { showSchedulePage = true }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingNavRow(
                        icon = Icons.Filled.Animation,
                        title = "动效",
                        summary = motionSummary(),
                    ) { showMotionPage = true }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingNavRow(
                        icon = Icons.Filled.Widgets,
                        title = "桌面小部件",
                        summary = "今日课表 · 取件身份码 · 一键添加",
                    ) { showWidgetPage = true }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingNavRow(
                        icon = Icons.Filled.Info,
                        title = "关于",
                        summary = "农小助 v" + BuildConfig.VERSION_NAME + " · 更新 · 隐私 · 致谢",
                    ) { showAbout = true }
                }
            }
        }
    }

    if (showAppearance) AppearancePage(onClose = { showAppearance = false })
    if (showSchedulePage) ScheduleSettingPage(onClose = { showSchedulePage = false })
    if (showMotionPage) MotionSettingPage(onClose = { showMotionPage = false })
    if (showWidgetPage) WidgetSettingPage(onClose = { showWidgetPage = false })
    if (showAbout) AboutPage(onClose = { showAbout = false })
}

/**
 * 「关于」二级页（v6.8.1）。
 *
 * 设置主页面原本是「4 个二级页入口 + 关于大卡 + 联系卡 + 致谢」，关于那张卡里又塞了
 * 版本信息、自动检查更新、隐私政策、更新日志四件事，滑两屏才看得完。现在主页面只剩 5 行入口，
 * 剩下全部收进这一页：版本与致谢署名、自动更新策略、检查更新、隐私政策、更新日志、联系方式。
 */
@Composable
internal fun AboutPage(onClose: () -> Unit) {
    val context = LocalContext.current
    var creditsExpanded by rememberSaveable { mutableStateOf(false) }   // 🙏 致谢默认收起
    var showChangelog by rememberSaveable { mutableStateOf(false) }     // 📋 更新日志二级页
    var showUpdate by rememberSaveable { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }               // B-4：隐私政策

    SettingPage(
        title = "关于",
        subtitle = "农小助 v" + BuildConfig.VERSION_NAME,
        onClose = onClose,
    ) {
        // ---- 推荐给同学 / 苹果用户（v6.8.2，用户提供文案）----
        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🌱 好用的话，帮忙推荐给身边同学", style = MaterialTheme.typography.titleMedium)
                Text(
                    "这个 App 没有推广预算，也没打算靠它赚钱，全靠同学之间口口相传。" +
                        "觉得顺手就顺手转给班群 —— 能让人少跑一趟教务、少翻几次淘宝，它就值了。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
                HorizontalDivider(Modifier.padding(vertical = 2.dp))
                Text("🍎 用苹果的同学", style = MaterialTheme.typography.titleSmall)
                Text(
                    "可以装学长之前做过的 iOS 版「爱发福」（原名 ifafu），App Store 搜得到，官网 ifafu.cn。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ifafu.cn")))
                    }
                }) {
                    Text("打开 ifafu.cn", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        // ---- 版本信息 ----
        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // v6.8：这里原来放 GitHub 头像，用户要求换成软件自己的图标
                    // （用 drawable-nodpi 里的圆版 launcher 位图，不直接用 mipmap ic_launcher：
                    //  自适应图标是 AdaptiveIconDrawable，Compose 的 painterResource 画不出来）
                    Image(
                        painter = painterResource(com.campusglass.R.drawable.ic_app_logo),
                        contentDescription = "农小助图标",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(64.dp).clip(CircleShape),
                    )
                    Column {
                        Text(
                            "农小助 v" + BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            "GitHub · Void_Blank（点这里访问）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Blank2007"))
                                    )
                                }
                            },
                        )
                    }
                }
                Text(
                    "取件身份码直达 · 教务同步（课表 / 考试 / 成绩 / 学分进度 / 历年成绩 / 培养计划）· 南平校区公交",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "全部代码由 AI 助手独立编写；需求设计、提示词与测试反馈由 Void_Blank 提供。人出想法，AI 写代码。\n" +
                        "代码编写：Xiaomi-Mimo-V2.6-Pro（v1.0~v4.12）· WorkBuddy AI(DeepSeek-V4.1-Flash)（v4.13 起接棒维护）· DeepSeek Harness(deepseek-v4.1-flash-1017)（v5.5 起接棒维护）",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // ---- 自动检查更新 ----
        AcrylicCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🔔 启动时自动检查更新", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "打开 App 时是否自动去 Gitee / GitHub 看有没有新版本（只读版本号与更新日志，不上传任何数据）。" +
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { UpdatePolicy.clearSkipped(context) }) {
                        Text("清除「已跳过版本」记录", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (UpdatePolicy.skippedTag.isNotBlank()) {
                    Text(
                        "当前已跳过：v" + UpdatePolicy.skippedTag + "（该版本不再提示，发新版本仍会提示）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
                Button(onClick = { showUpdate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("🔄 检查更新 · 下载更新")
                }
            }
        }

        // ---- 隐私政策 / 更新日志 ----
        OutlinedButton(onClick = { showPrivacy = true }, modifier = Modifier.fillMaxWidth()) {
            Text("📜 隐私政策与数据使用协议")
        }
        OutlinedButton(onClick = { showChangelog = true }, modifier = Modifier.fillMaxWidth()) {
            Text("📋 更新日志（最近 $CHANGELOG_SHOWN 个版本）")
        }

        // ---- 联系 ----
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

        // ---- 致谢（默认收起 + 展开动画）----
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
                    else "🙏 致谢（开源项目与数据来源 · " + credits.size + " 项）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp).rotate(arrowRot),
                )
            }
            AnimatedVisibility(visible = creditsExpanded, enter = m.revealEnter, exit = m.revealExit) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    credits.forEach { c ->
                        AcrylicCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(c.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "作者：" + c.author + " · 许可：" + c.license,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(c.usage, style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url)))
                                    }
                                }) {
                                    Text(c.url, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUpdate) UpdateDialog(onDismiss = { showUpdate = false })
    if (showPrivacy) PrivacyPolicyDialog(onClose = { showPrivacy = false })
    if (showChangelog) ChangelogPage(onClose = { showChangelog = false })
}
/** 主页面「外观」那一行的当前值摘要（改完二级页返回时自动跟着变，因为读的是状态） */
private fun appearanceSummary(): String {
    val mode = when (ThemePrefs.themeMode.value) {
        ThemePrefs.ThemeMode.SYSTEM -> "跟随系统"
        ThemePrefs.ThemeMode.LIGHT -> "浅色"
        ThemePrefs.ThemeMode.DARK -> "深色"
    }
    val bg = if (ThemePrefs.bgImagePath.value.isBlank()) "默认背景" else "自定义背景"
    val glass = if (ThemePrefs.liquidGlassEnabled.value) "液态玻璃底栏" else "普通底栏"
    return mode + " · " + bg + " · " + glass
}

/** 主页面「课表」那一行：字号 + 格子内容 + 周末 */
private fun scheduleSummary(): String {
    val sp = ThemePrefs.scheduleFontSp.value
    val spText = if (sp % 1f == 0f) sp.toInt().toString() + " sp" else sp.toString() + " sp"
    val content = when (ThemePrefs.cellContent.value) {
        ThemePrefs.CellContent.All -> "课名+地点+教师"
        ThemePrefs.CellContent.NameLocation -> "课名+地点"
        ThemePrefs.CellContent.NameOnly -> "只显示课名"
    }
    val weekend = if (ThemePrefs.showWeekend.value) "含周末" else "工作日"
    return spText + " · " + content + " · " + weekend
}

/** 主页面「动效」那一行 */
private fun motionSummary(): String {
    val parts = mutableListOf(
        "速度 " + MotionPrefs.speed.value.label,
        "按压 " + MotionPrefs.press.value.label,
    )
    if (MotionPrefs.reduceMotion.value) parts.add("减少动效")
    return parts.joinToString(" · ")
}

/** 动效卡片里「标题 + 说明 + 开关」的一行（两块开关共用，省得重复写 Row） */
@Composable
internal fun MotionSwitchRow(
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
internal fun ColorDot(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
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
internal fun ColorPickerDialog(onDismiss: () -> Unit) {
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
internal fun PeriodTimesDialog(onDismiss: () -> Unit) {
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
                            "当前 v${BuildConfig.VERSION_NAME} · 这里列最近 $CHANGELOG_SHOWN 个版本（历史共 ${changelog.size} 个）",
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
                    items(changelog.take(CHANGELOG_SHOWN)) { (ver, desc) ->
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
                    if (changelog.size > CHANGELOG_SHOWN) {
                        item {
                            OlderVersionsCard(
                                olderHeader = changelog[CHANGELOG_SHOWN].first,
                                olderCount = changelog.size - CHANGELOG_SHOWN,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 更新日志页底部：App 里只列最近 [CHANGELOG_SHOWN] 个版本，更早的指向仓库里的 CHANGELOG.md。
 *
 * 不把 78 个版本全塞进 App：一份历史日志在 dex 里只是字符串，但页面越拉越长，
 * 而真正会往回翻的只有极少数人，给他们一个确切去处比无限加长列表更有用。
 */
@Composable
private fun OlderVersionsCard(olderHeader: String, olderCount: Int) {
    val context = LocalContext.current
    AcrylicCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("更早的 $olderCount 个版本", style = MaterialTheme.typography.titleSmall)
            Text(
                "App 里只列最近 $CHANGELOG_SHOWN 个版本。$olderHeader 及以前（一直到最初的版本）的完整记录都在仓库的 CHANGELOG.md 里，" +
                    "按版本号从新到旧排好，改了什么、为什么改、怎么验的都在。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            )
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CHANGELOG_URL)))
                }
            }) {
                Text("在浏览器打开 CHANGELOG.md", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/**
 * 检查更新弹窗 v4（审查 U1-U7 修复）：sha256/包名校验 · 可取消 · 旋转不丢 · 安装预检 · 残包清理。
 *
 * v4.18：改为 public 并支持 [prefetched]——启动时自动检查已拿到结果，直接复用，不再重复请求 GitHub。
 * v5.3：已是最新版本时在弹窗内补显本版更新内容，并提供「📋 更新日志」进入 [ChangelogPage]。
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
    var showDlChoice by remember { mutableStateOf(false) }    // v6.7.5：浏览器下载地址二选一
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
                    // v6.7.5：写明这次更新的下载来源（用户要求）—— Gitee 主通道 / GitHub 备用通道
                    com.campusglass.update.updateSourceLabel(check?.channel)?.let { src ->
                        Text(
                            "📡 下载来源：" + src,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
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
                                // B-2：没有 Ed25519 签名就不能直接装（信任根 = 内置公钥）。
                                // v6.7.1：原来这里还要求 sha256 非空，可 Gitee 的资产对象没有 digest 字段，
                                //          于是首选通道 Gitee 永远点不动「直接下载安装」（模拟器实测报「未提供
                                //          完整校验信息」）。准入判断已抽到 directInstallBlocker()，sha256 变成
                                //          「有就校验、没有就跳过」，完整性交给 Ed25519 验签兜底。
                                directInstallBlocker(c)?.let {
                                    dlInfo = it
                                    return@Button
                                }
                                // 准入检查已保证签名地址非空，这里取出来给下载线程用（字段本身是 nullable）
                                val sigUrl = c.sigUrl ?: return@Button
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
                                            // U1：sha256（有才算）+ 包名校验
                                            // v6.7.1：c.sha256 可能是 null —— Gitee 渠道没有 digest，
                                            //          这类情况跳过指纹比对，完整性只靠下面的 Ed25519 验签
                                            val expect = c.sha256
                                            // v6.2：不再每次清空整个目录 —— 同名包留着，断线后重试可以续传。
                                            // （原来一次超时就把 2MB 半成品扔掉、下次从头再来，国内直连 GitHub
                                            //   几乎必然在同一进度再次断掉，用户看到的是"永远下不完"。）
                                            dir.listFiles()?.forEach { if (it.name != name) it.delete() }
                                            // v6.2：本地已是完整的同一个包（上次下载成功、只卡在签名）→ 不重下
                                            // 没有 sha256（Gitee）时无法判断本地这份是否完整，
                                            // 一律重下 3MB 更省心，也比把半截包当完整的强
                                            val complete = expect != null && file.exists() && file.length() > 0 &&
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
                                            if (expect != null && !sha256Of(file).equals(expect, ignoreCase = true)) {
                                                file.delete()
                                                return@runCatching null to "校验失败：文件指纹不匹配，已删除（可去浏览器下载）"
                                            }
                                            // B-2：Ed25519 验签（信任根=应用内置公钥，防发布渠道被篡改）
                                            // v6.2：签名要单独下一次。下不到 ≠ 验不过 —— 网络失败保留安装包，
                                            //        下次点「直接下载安装」会跳过下载、只补下签名。
                                            dlInfo = "安装包校验通过，正在下载签名…"
                                            val sigBytes = fetchSigBytes(sigUrl)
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
                                        dlInfo = if (c.sha256 != null) {
                                            "下载完成，已通过 SHA-256 + Ed25519 签名校验 ✅"
                                        } else {
                                            // Gitee 渠道没有 SHA-256 指纹，只有签名可验
                                            "下载完成，已通过 Ed25519 签名校验 ✅"
                                        }
                                        launchInstall(apk)
                                    }
                                }
                            },
                            enabled = !downloading,
                        ) { Text("⬇️ 直接下载安装") }
                        OutlinedButton(
                            onClick = {
                                // v6.7.5：不再替用户决定下载地址 —— 先弹选择框，
                                // 里面列 Gitee（主通道）与 GitHub（备用地址）两个直链。
                                showDlChoice = true
                            },
                        ) { Text("🌐 浏览器下载") }
                    }
                }
                !checking -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { showAllLog = true }) { Text("📋 更新日志") }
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
    // v6.7.5：浏览器下载地址二选一（叠在检查更新弹窗之上，关掉后仍回到弹窗）
    if (showDlChoice && check?.newTag != null) {
        val choices = com.campusglass.update.browserDownloadChoices(check!!)
        AlertDialog(
            onDismissRequest = { showDlChoice = false },
            title = { Text("🌐 选择下载地址") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Gitee 国内打开快；Gitee 打不开时用 GitHub 备用地址。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    choices.forEach { ch ->
                        OutlinedButton(
                            onClick = {
                                showDlChoice = false
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(ch.url))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                    // Gitee 的 .apk 被服务器标成 zip，浏览器会存成 .apk.zip —— 提一句
                                    com.campusglass.update.browserDownloadHintFor(ch.url)?.let {
                                        Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(ch.label) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDlChoice = false }) { Text("取消") }
            },
        )
    }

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
