<p align="center">
  <a href="https://github.com/Blank2007/fafu-campus-assistant/actions/workflows/ci.yml"><img src="https://github.com/Blank2007/fafu-campus-assistant/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="License: MIT"></a>
  <a href="https://github.com/Blank2007/fafu-campus-assistant/releases/latest"><img src="https://img.shields.io/github/v/release/Blank2007/fafu-campus-assistant" alt="最新版本"></a>
</p>

# 农小助 🎒

> 🗓 **本项目全程在 AI 助手的免费时长内完成开发**（需求 → 设计 → 开发 → 多轮迭代 → 开源发布，均为对话内完成）
>
> 全部代码由 AI 助手独立编写，需求设计、提示词（Prompt）与测试反馈由 **Void_Blank** 提供。
>
> **代码编写分工**：**v1.0 ~ v4.12** 由 **Xiaomi-Mimo-V2.6-Pro**（Mimo v2.6-Pro / OpenClaw 编程助手）完成；**v4.13 ~ v5.8** 由 **WorkBuddy AI(DeepSeek-V4.1-Flash)** 接棒维护；**v6.0 起**由 **DeepSeek Harness(deepseek-v4.1-flash-1017)** 接棒。前手的架构设计与逐行实现是后续一切迭代的基础，谨此致谢。

**农小助**是福建农林大学（含金山学院）同学的校园日常工具：课表、教务（考试 / 成绩 / 实践课 / 调停课）、南平校区公交、取件身份码，一个 App 全包，**数据只存本机、不上传、无广告无统计**。

**系统要求**：Android 15+（兼容 Android 12~17，优先适配小米澎湃 OS 4）· 安装包约 3 MB

## ✨ 功能

| 模块 | 说明 |
|---|---|
| 🏠 首页 | **智能学业卡**：按当前时间自动显示「下一节课」（课程 / 时间 / 地点 / 还有多久上课）与「最近一场考试」及倒计时，每 30 秒自己走表；每日一句、校历卡片；桌面小部件（今日课表 + 每日一句，支持今/明切换） |
| 🎓 学业 | 五段合一，打开默认课表：**课表**（WakeUp 风格周网格，手动添加 / 从教务导入 / 节假日与校历标记）· **考试安排**（时间、考场、座位号、校区、倒计时）· **成绩与绩点**（按学期，加权绩点 / 已修学分）· **实践课**（军训等无固定节次的课）· **调停补课**（原时间地点 → 现时间地点） |
| 🚌 日常 | **南平校区公交**：按目的地场景（去万达 / 市区 / 动车站…）分组，9 条线路（103 / 105 / 107 / K2 / K3 / 定制公交等）的站点、首末班与发车间隔，不经校区的线路标灰并给换乘提示；**取件身份码**：淘宝（身份码 / 待取快递）、菜鸟、拼多多一键直达，多级回退（直达链接 → 打开 App → 网页兜底），长按可改写链接并只存本机 |
| ⚙️ 设置 | 主题与自定义背景、作息时间、动效速度（含减少动效）、校园站点、隐私政策、检查更新、致谢 |

**教务同步说明**：学业页的考试 / 成绩 / 实践课 / 调停课来自学校正方教务系统，需要你**手动点「同步」**，App 不会后台自动登录。
验证码在 App 内显示，勾「同意保存学号和密码」（默认不勾）才会用 Android Keystore 加密存在本机。
同步一次后离线可看；验证码有效期很短，**换一张要马上提交**，否则会出现「登录成功但会话没保住」。

## 📱 安装

到 [Releases](https://github.com/Blank2007/fafu-campus-assistant/releases) 下载最新 `FAFU-Campus-Assistant-vX.Y.apk`，允许"未知来源"安装即可。

更新包内会附一份 `.apk.sig`（Ed25519 签名），App 内「直接下载安装」会校验它，校验不过会拒绝安装。

> ⚠️ **从 v5.x 升级到 v6.0 及以后，必须先卸载旧版再安装**：
> v6.0 起换用了全新的正式签名密钥，而 Android 不允许签名不同的包覆盖安装。
> 卸载会清空本机数据（课表、作息、偏好都在本机，没有云端备份）。
> 换签名是为了把"重用 debug 密钥"这笔技术债补上（详见 [CHANGELOG.md](CHANGELOG.md) v6.0）。
> **v6.0 之后的版本可以正常覆盖升级**——更新验签用的 Ed25519 密钥没有变。

## 🔑 签名

正式签名密钥为 RSA 4096 / 有效期 30 年，证书 SHA-256：

```
2ee0d89844de3ab277b9d22928f6b793fc4d08436dfd8d915ebe44bc69bcbbb9
```

密钥库与口令**不进仓库**（`keystore.properties` 已被 `.gitignore` 排除；缺失时构建会退回 debug 签名并给出警告）。
仓库里的 `check-signing` 脚本用上面这个指纹校验产物。
App 内自动更新另走一套 Ed25519 密钥（`.apk.sig`），与 APK 签名互不影响。

## 🛠 从源码构建

**前置要求**：JDK 21 · Android SDK `platforms;android-37.0` + `build-tools;37.0.0` · Gradle 9.8.0

```bash
# Android Studio 打开本目录，或命令行：
./gradlew :app:assembleRelease --no-daemon   # 产物：app/build/outputs/apk/release/app-arm64-v8a-release.apk
./gradlew :app:testDebugUnitTest --no-daemon # 纯逻辑单元测试（110+ 条，含课表/公交/教务解析/取件/动效/更新校验）
```

- `local.properties` 需指向本机 SDK：`sdk.dir=/你的/Android/sdk`
- ⚠️ API 37 采用**小版本命名**：平台包是 `platforms;android-37.0`，安装目录为 `platforms/android-37.0`（不是 `android-37`）
- ⚠️ `assembleRelease` 与 `lint` **不要同时跑**（低内存构建机会 OOM），分开 `--no-daemon` 执行
- `build-apk.sh` 是等价的一键脚本（自动探测工具链）：`bash build-apk.sh`
- 每次推送到 `main` 会自动跑 GitHub Actions：单元测试 + 静态守卫（版本号三处一致、签名配置未被破坏、无写死开发机路径、`gradlew` 行尾与可执行位、LICENSE 存在），配置见 [`.github/workflows/ci.yml`](.github/workflows/ci.yml)
- 发版需额外生成 Ed25519 签名资产 `.apk.sig`，否则 App 内「直接下载安装」会被拒绝（见 [CHANGELOG.md](CHANGELOG.md) 与发布流程说明）

技术栈：Kotlin · Jetpack Compose (Material 3) · AGP 9 · compileSdk 37 / targetSdk 36 / minSdk 31

## ✍️ 作者与代码归属

- **代码编写**：AI 助手 —— 从架构设计到每一行代码全部由 AI 独立完成
  - **Xiaomi-Mimo-V2.6-Pro**（Mimo v2.6-Pro / OpenClaw 编程助手）：v1.0 ~ v4.12，完成项目从零到 v4.12 的全部实现与多轮审查修复
  - **WorkBuddy AI(DeepSeek-V4.1-Flash)**：v4.13 ~ v5.8 接棒维护
  - **DeepSeek Harness(deepseek-v4.1-flash-1017)**：v6.0 起接棒维护
- **需求与提示词**：[Void_Blank](https://github.com/Blank2007) —— 功能构想、界面意见、逐轮测试反馈
- 简单说：**人出想法，AI 写代码**

## 🔒 隐私

应用尊重你的隐私：课表、教务快照、偏好等数据**只存本机**，不上传服务器；取件身份码只在本机发起跳转（不读取剪贴板、不读账号、不上传）；无广告无统计 SDK。
联网只用于：每日一句（hitokoto.cn）、检查更新（GitHub API）、公交/校历数据的静态资料、以及你自己点「同步」时访问学校教务系统。
教务账号密码默认不保存，选择保存时用 Android Keystore 加密存在本机。
完整说明见 [PRIVACY.md](PRIVACY.md)；应用内「设置 → 关于 → 📜 隐私政策与数据使用协议」可随时查看，首次启动需同意后使用。

## 📮 联系 · 交流 · 反馈

- GitHub：[Blank2007](https://github.com/Blank2007)（Void_Blank）
- 邮箱：**1553008865@qq.com**
- （QQ 号不公开；交流欢迎 GitHub Issues / 邮件）

**非常欢迎交流与反馈！** 不管是发现 Bug、想要新功能、对实现好奇想聊聊，还是想一起折腾点别的好玩的，都欢迎通过 GitHub 找我。你提的每一条建议，都可能出现在下一个版本的更新日志里 🚀

## 📋 版本修改日志

见 [CHANGELOG.md](CHANGELOG.md)（App 内「关于」页同步展示）。

## 🙏 致谢

| 项目 / 数据 | 作者 | 地址 | 许可 | 用途 |
|---|---|---|---|---|
| WakeUp 课程表 | YZune | https://github.com/YZune/WakeUpSchedule | Apache-2.0 | 间接参考：周课表格 UI 思路 |
| QuickJump | chuhe0719 | https://github.com/chuhe0719/QuickJump | MIT | 直接参考：取件身份码入口表与多级回退打开顺序 |
| pickup-code-launcher | EidenLiu | https://github.com/EidenLiu/pickup-code-launcher | MIT | 直接参考：各 App 身份码内部页面地址 |
| 拼多多 Scheme 公开资料 | CSDN 社区整理 | https://blog.csdn.net/weixin_48141487/article/details/140077257 | 公开资料 | 间接参考：页面拉起路径 |
| Haze（亚克力/IOS 玻璃材质） | Chris Banes | https://github.com/chrisbanes/haze | Apache-2.0 | 直接依赖：底栏液态玻璃材质 |
| 一言 Hitokoto | hitokoto.cn | https://hitokoto.cn | CC BY-NC 4.0 等（随句来源） | 每日一句接口 |
| 建阳公交线路通告 | 建阳区公交公司 | https://www.greatwuyi.com/guangg/content/202508/27/c1555764.html | 公开资讯 | 公交站点与时刻数据 |
| Jetpack Compose / AndroidX | Google & AOSP | https://android.googlesource.com/platform/frameworks/support | Apache-2.0 | 直接依赖：UI/动画 |
| Kotlin | JetBrains | https://github.com/JetBrains/kotlin | Apache-2.0 | 直接依赖：语言 |

**致谢声明**：直接依赖的开源库版权归其作者所有，随分发保留原始许可证与署名；标注"间接参考"的仅借鉴公开思路、未复制源码；公交数据引自官方公开通告（时刻以站牌为准）；取件身份码跳转借用了上述开源项目整理的内部页面地址。本项目免费开源，仅供学习交流。若有侵权，请尽快联系我。

## 📄 License

本项目代码以 **[MIT 协议](LICENSE)** 开源（第三方依赖遵循其各自许可证）。

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

## ⚠️ 已知问题（如实声明）

- 公交发车时刻中的**发车间隔为估算值**（官方只公布首末班），App 内已标注；首末班时间是起点站的发车时刻
- 教务系统是校内页面，**改版即可能失效**；解析失败时 App 会明确提示"结构变了"而不是默默给空数据
- 南平校区公交 K2 路的站点序列与发车间隔尚未拿到官方公告，现有数据来自公开资讯整理
- `lint` 发布前检查在低内存构建机上关闭（`checkReleaseBuilds = false`），单测（110+ 条）已上线兜底纯逻辑
