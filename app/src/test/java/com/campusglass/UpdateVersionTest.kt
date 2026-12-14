package com.campusglass

import com.campusglass.update.CHANNEL_GITHUB
import com.campusglass.update.CHANNEL_GITEE
import com.campusglass.update.REPO_WEB
import com.campusglass.update.UpdateCheck
import com.campusglass.update.ChannelUnavailable
import com.campusglass.update.RawAsset
import com.campusglass.update.RawRelease
import com.campusglass.update.browserDownloadChoices
import com.campusglass.update.browserDownloadHint
import com.campusglass.update.browserDownloadHintFor
import com.campusglass.update.browserDownloadUrl
import com.campusglass.update.chooseRelease
import com.campusglass.update.directInstallBlocker
import com.campusglass.update.compareVersion
import com.campusglass.update.decideUpdate
import com.campusglass.update.plainNotes
import com.campusglass.update.releasePageUrl
import com.campusglass.update.updateSourceLabel
import com.campusglass.update.verParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v4.18：版本比较逻辑单测。
 *
 * 这段逻辑原先内联在 SettingsScreen.checkUpdate() 里，v4.18 抽到 update/UpdateCheck.kt，
 * 供「设置页手动检查」与「启动自动检查」共用 —— 抽出来后必须锁住行为，避免以后改坏导致
 * 自动检查误报（把旧版当新版弹窗，或把新版当旧版漏报）。
 */
class UpdateVersionTest {

    private fun cmp(latest: String, current: String) = compareVersion(verParts(latest), verParts(current))

    @Test
    fun plainVersions() {
        assertTrue(cmp("4.18", "4.17") > 0)
        assertTrue(cmp("4.17", "4.18") < 0)
        assertEquals(0, cmp("4.17", "4.17"))
    }

    @Test
    fun suffixStyles_areIgnored() {
        // 兼容 3.2 / v3.2.0 / 3.2.zilyf / 4.17.sljzy 等写法：非数字后缀不参与比较
        assertEquals(0, cmp("4.17.sljzy", "4.17"))
        assertEquals(0, cmp("4.17", "4.17.0"))
        assertTrue(cmp("4.18.sljzy", "4.17.sljzy") > 0)
        assertTrue(cmp("4.17.1", "4.17.sljzy") > 0)
    }

    @Test
    fun multipleDigitSegments_notLexicographic() {
        // 关键回归点：不能按字符串比大小（"4.9" > "4.10" 会是错的）
        assertTrue(cmp("4.10", "4.9") > 0)
        assertTrue(cmp("4.100", "4.99") > 0)
        assertTrue(cmp("10.0", "9.9") > 0)
    }

    @Test
    fun differentLengths_padWithZero() {
        assertTrue(cmp("5", "4.17") > 0)
        assertTrue(cmp("4.17.1", "4.17") > 0)
        assertEquals(0, cmp("4.17.0.0", "4.17"))
    }

    /** v6.2：发布说明的 markdown 去标记（检查更新弹窗里直接显示，带符号像乱码） */
    @Test
    fun plainNotes_stripsMarkdownButKeepsText() {
        val md = """
            # 农小助 v6.1 发布日志

            - 版本：**v6.1**（versionCode 95）
            - 签名证书 SHA-256：`2ee0d89844de3ab277b9d22928f6b793fc4d08436dfd8d915ebe44bc69bcbbb9`

            ---

            ## v6.1（2026-11-30）

            **重要**：滚到底不被底栏挡住。

            - 底部留白改成量出来的
            - 密码框拉起系统安全键盘

            | 项目 | 说明 |
            | --- | --- |
            | 版本 | 6.0 → 6.1 |
        """.trimIndent()
        val p = plainNotes(md)
        // 用户要求：只留日志正文，版本号/日期/签名指纹这些元信息不要出现在弹窗里
        assertTrue("got:[$p]", p.startsWith("v6.1（2026-11-30）"))
        assertTrue("got:[$p]", !p.contains("versionCode") && !p.contains("签名证书"))
        assertTrue(p.contains("重要：滚到底不被底栏挡住"))       // 加粗星号去掉
        assertTrue(p.contains("· 底部留白改成量出来的"))          // 无序列表变中点
        assertTrue("got:[$p]", p.contains("6.0 → 6.1") && p.contains("版本"))   // 表格竖线变空格，文字不丢
        assertTrue(!p.contains("**") && !p.contains("#") && !p.contains("|"))
        assertTrue(!p.contains("\n\n\n"))                     // 多余空行合并
    }

    /**
     * v6.2：发布说明里写了「## 更新内容」区块时，只取这一段。
     * 发版说明的前后都是给开发者看的细节（文件级改动、性能数字），用户看不进去。
     */
    @Test
    fun plainNotes_prefersUserFacingBlock() {
        val md = """
            # 农小助 v6.2 发布日志

            - 版本：**v6.2**（versionCode 96）

            ## 更新内容

            - 修好了页面滑到最底时最后一行被底栏挡住的问题
            - 登录教务系统时密码框会调起系统的密码键盘

            ## 开发备注

            - bottomBarPadding 改成量出来的高度
            - LocalBottomBarInset 由 MainActivity 下发
        """.trimIndent()
        val p = plainNotes(md)
        assertTrue("got:[$p]", p.contains("修好了页面滑到最底时最后一行被底栏挡住的问题"))
        assertTrue("got:[$p]", p.contains("密码框会调起系统的密码键盘"))
        assertTrue("got:[$p]", !p.contains("bottomBarPadding"))
        assertTrue("got:[$p]", !p.contains("LocalBottomBarInset"))
        assertTrue("got:[$p]", !p.contains("versionCode"))
    }

    /** 空串与纯符号不能崩，也不能变成一串空白 */
    @Test
    fun plainNotes_handlesEmptyAndSymbolsOnly() {
        assertEquals("", plainNotes(""))
        assertEquals("", plainNotes("   \n\n  ").trim())
    }

    @Test
    fun malformedInput_doesNotCrash() {
        assertEquals(0, cmp("", ""))
        assertEquals(emptyList<Int>(), verParts("abc"))
        assertTrue(cmp("v4.18", "4.17") > 0)   // 前缀 v 在调用方剥离，这里兜底不影响
    }
    /**
     * v6.5：「浏览器下载」必须落到具体版本页，不能是 /releases 列表页。
     *
     * 回归点：tag 名在 GitHub 上带 v（v6.5），而 API 的 tag_name 已去掉 v（6.5），
     * 拼接时漏补或补两次都会得到一个 404 页面。
     */
    @Test
    fun releasePageUrl_pointsAtThatVersion() {
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v6.5",
            releasePageUrl("6.5"),
        )
        // 万一上游又带上了 v，也不能拼成 vv6.5
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v6.5",
            releasePageUrl("v6.5"),
        )
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v5.5.nmyx",
            releasePageUrl("5.5.nmyx"),
        )
    }

    @Test
    fun releasePageUrl_fallsBackToLatestInsteadOfTheList() {
        val latest = "https://github.com/Blank2007/fafu-campus-assistant/releases/latest"
        assertEquals(latest, releasePageUrl(null))
        assertEquals(latest, releasePageUrl(""))
        assertEquals(latest, releasePageUrl("   "))
        // 净化后什么都不剩 → 也走 latest
        assertEquals(latest, releasePageUrl("//../"))
        // 任何情况下都不允许拼出所有版本列表页
        assertTrue(!releasePageUrl(null).endsWith("/releases"))
        assertTrue(!releasePageUrl("6.5").endsWith("/releases"))
    }

    @Test
    fun releasePageUrl_sanitizesTagForUrl() {
        // 与下载地址同级别的白名单：只留字母数字 . _ -，且最多 32 字符
        // （"6.5?x=1#frag" 里的 ? = # 会被剔除，剩下 6.5x1frag）
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v6.5x1frag",
            releasePageUrl("6.5?x=1#frag"),
        )
        assertTrue(releasePageUrl("../../etc/passwd").startsWith(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v"))
        assertTrue(releasePageUrl("1".repeat(80)).length < 140)
    }

    // ---------- v6.7：多渠道（Gitee 主 / GitHub 备）的挑选与决策 ----------

    private fun asset(name: String, url: String? = "https://e/" + name, sha: String? = null) =
        RawAsset(name = name, url = url, sha256 = sha)

    private fun release(
        tag: String,
        prerelease: Boolean = false,
        body: String = "",
        assets: List<RawAsset> = listOf(
            asset("FAFU-Campus-Assistant-" + tag + ".apk"),
            asset("FAFU-Campus-Assistant-" + tag + ".apk.sig"),
        ),
    ) = RawRelease(tag = tag, body = body, prerelease = prerelease, assets = assets)

    /** 断言抛 ChannelUnavailable，并返回原因文案 */
    private fun unavailable(block: () -> Unit): String {
        try {
            block()
        } catch (e: ChannelUnavailable) {
            return e.reason
        }
        throw AssertionError("预期抛 ChannelUnavailable，实际没有")
    }

    @Test
    fun chooseRelease_skipsPrereleaseAndIncompleteAssets() {
        // Gitee 的 /releases/latest 会把 beta 当最新（实测），而且发布到一半的版本可能缺 .apk.sig，
        // 这两类都必须跳过，否则用户点更新装不上
        val list = listOf(
            release("v6.9", prerelease = true),
            release("v6.8", assets = listOf(asset("a.apk"))),
            release("v6.7"),
            release("v6.6"),
        )
        assertEquals("v6.7", chooseRelease(list).tag)
    }

    @Test
    fun chooseRelease_throwsWhenNoUsableRelease() {
        val r = unavailable { chooseRelease(listOf(release("v6.9", prerelease = true))) }
        assertTrue("got:[" + r + "]", r.contains("还没有可用的正式版"))
        val r2 = unavailable { chooseRelease(emptyList()) }
        assertTrue("got:[" + r2 + "]", r2.contains("还没有可用的正式版"))
        // 只有 apk、没有签名文件也不算
        val r3 = unavailable { chooseRelease(listOf(release("v6.7", assets = listOf(asset("x.apk"))))) }
        assertTrue("got:[" + r3 + "]", r3.contains("还没有可用的正式版"))
    }

    @Test
    fun decideUpdate_sameVersionSaysUpToDate() {
        val ch = CHANNEL_GITEE
        val c = decideUpdate(ch, release("v6.6"), "6.6")
        assertEquals(null, c.newTag)
        assertTrue("got:[" + c.message + "]", c.message.contains("已是最新版本"))
        assertEquals("Gitee", c.channel)
        assertEquals(ch.webRepo, c.webRepo)
        // 老版本（当前版本更高）同样走这句，不能提示降级
        val older = decideUpdate(ch, release("v6.5"), "6.6")
        assertEquals(null, older.newTag)
    }

    @Test
    fun decideUpdate_newerVersionCarriesBothAssetUrls() {
        val ch = CHANNEL_GITHUB
        val body = "## 更新内容" + "\n" + "\n" + "- 修好了 A" + "\n" + "- 新增 B"
        val c = decideUpdate(ch, release("v6.7", body = body), "6.6")
        assertEquals("6.7", c.newTag)
        assertEquals("FAFU-Campus-Assistant-v6.7.apk", c.fileName)
        assertEquals("https://e/FAFU-Campus-Assistant-v6.7.apk", c.downloadUrl)
        assertEquals("https://e/FAFU-Campus-Assistant-v6.7.apk.sig", c.sigUrl)
        assertEquals("GitHub", c.channel)
        assertEquals(ch.webRepo, c.webRepo)
        assertTrue("got:[" + c.message + "]", c.message.contains("发现新版本 v6.7"))
        assertTrue("got:[" + c.message + "]", c.message.contains("更新日志"))
        assertTrue("got:[" + c.message + "]", c.message.contains("修好了 A"))
        assertTrue("got:[" + c.message + "]", !c.message.contains("##"))
    }

    @Test
    fun decideUpdate_throwsWhenSignatureAssetMissing() {
        // 只有 apk 没有 .apk.sig：老版本 App 会拒绝安装，宁可不提示更新
        val r = unavailable {
            decideUpdate(CHANNEL_GITEE, release("v6.7", assets = listOf(asset("a.apk"))), "6.6")
        }
        assertTrue("got:[" + r + "]", r.contains("没传齐"))
        // 资产网址为 null（被删掉的附件）同样不算
        val r2 = unavailable {
            decideUpdate(
                CHANNEL_GITEE,
                release("v6.7", assets = listOf(asset("a.apk"), asset("a.apk.sig", url = null))),
                "6.6",
            )
        }
        assertTrue("got:[" + r2 + "]", r2.contains("没传齐"))
    }

    @Test
    fun releasePageUrl_usesTheChannelThatAnswered() {
        // 结果来自 Gitee 就落到 Gitee 的发布页（国内打开快）
        assertEquals(
            "https://gitee.com/Void_Blank2007/fafu-campus-assistant/releases/tag/v6.7",
            releasePageUrl("6.7", CHANNEL_GITEE.webRepo),
        )
        assertEquals(
            "https://gitee.com/Void_Blank2007/fafu-campus-assistant/releases/latest",
            releasePageUrl(null, CHANNEL_GITEE.webRepo),
        )
        // 传 null 时保持老行为 → GitHub
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v6.7",
            releasePageUrl("6.7", null),
        )
        // 只接受 https：http:// 或空串都退回 GitHub，防止被塞进别的地址
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v6.7",
            releasePageUrl("6.7", "http://evil.example.com"),
        )
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/tag/v6.7",
            releasePageUrl("6.7", "   "),
        )
    }
    /**
     * v6.7.1：Gitee 的资产对象没有 digest 字段，所以 Gitee 出来的 [UpdateCheck] 里 sha256 恒为 null。
     * 准入判断不能把 sha256 当门槛，否则首选通道上「直接下载安装」永远点不动（模拟器实测报
     * 「该版本发布方未提供完整校验信息」）。这里锁住：只有签名是硬门槛。
     */
    @Test
    fun directInstall_onlyRequiresSignature() {
        // Gitee 那种「有 apk + .apk.sig、没有 sha256」的结果：允许直接安装
        val gitee = decideUpdate(
            CHANNEL_GITEE,
            release("v6.7.3", assets = listOf(asset("a.apk"), asset("a.apk.sig"))),
            "6.7.2",
        )
        assertEquals(null, gitee.sha256)
        assertTrue(gitee.sigUrl != null)
        assertEquals(null, directInstallBlocker(gitee))

        // GitHub 那种带 digest 的结果：照样允许，而且 sha256 会被带着走
        val github = decideUpdate(
            CHANNEL_GITHUB,
            release("v6.7.3", assets = listOf(asset("a.apk", sha = "abc"), asset("a.apk.sig"))),
            "6.7.2",
        )
        assertEquals("abc", github.sha256)
        assertEquals(null, directInstallBlocker(github))

        // 没有签名文件（发布方只传了 apk）：禁止直接安装，文案要指路「浏览器下载」
        val onlyApk = gitee.copy(sigUrl = null)
        val blocked = directInstallBlocker(onlyApk)
        assertTrue("got:[" + blocked + "]", blocked != null && blocked!!.contains("Ed25519"))
        assertTrue("got:[" + blocked + "]", blocked!!.contains("浏览器下载"))
    }

    /**
     * v6.8：「浏览器下载」给的是安装包直链（点开就下载），不是发布页。
     * 直链缺失或不安全时退回那一版的发布页 —— 宁多一步，也不给点不开的地址。
     */
    @Test
    fun browserDownload_prefersApkAssetUrl() {
        val gitee = decideUpdate(
            CHANNEL_GITEE,
            release("v6.7.3", assets = listOf(asset("a.apk"), asset("a.apk.sig"))),
            "6.7.2",
        )
        assertEquals("https://e/a.apk", browserDownloadUrl(gitee))

        val page = "https://gitee.com/Void_Blank2007/fafu-campus-assistant/releases/tag/v6.7.3"
        assertEquals(page, browserDownloadUrl(gitee.copy(downloadUrl = null)))
        assertEquals(page, browserDownloadUrl(gitee.copy(downloadUrl = "   ")))
        // 非 https（http 明文 / 数据地址）一律不认
        assertEquals(page, browserDownloadUrl(gitee.copy(downloadUrl = "http://evil.example.com/a.apk")))
        assertEquals(page, browserDownloadUrl(gitee.copy(downloadUrl = "javascript:alert(1)")))
        // 长得离谱的地址同样退回发布页（防止渠道返回被篡改的内容）
        assertEquals(page, browserDownloadUrl(gitee.copy(downloadUrl = "https://e/" + "a".repeat(400))))
    }

    /**
     * v6.8：只有「最终打开的是 Gitee 资产直链」才提示 .apk.zip，GitHub 与退回发布页都不提示。
     */
    @Test
    fun browserDownloadHint_onlyForGiteeAsset() {
        val gitee = decideUpdate(
            CHANNEL_GITEE,
            release("v6.7.3", assets = listOf(asset("a.apk", "https://gitee.com/o/r/releases/download/v6.7.3/a.apk"), asset("a.apk.sig"))),
            "6.7.2",
        )
        val hint = browserDownloadHint(gitee)
        assertTrue(hint != null && hint.contains(".apk.zip"))

        // GitHub 的资产是正确处理过的 Android 包类型，不需要提醒
        val github = decideUpdate(
            CHANNEL_GITHUB,
            release("v6.7.3", assets = listOf(asset("a.apk", "https://github.com/o/r/releases/download/v6.7.3/a.apk"), asset("a.apk.sig"))),
            "6.7.2",
        )
        assertEquals(null, browserDownloadHint(github))

        // 退回发布页时也不提示（那不是下载链接）
        assertEquals(null, browserDownloadHint(gitee.copy(downloadUrl = null)))
    }

    // 备注：Gitee 真实 JSON（assets 里没有 digest 字段）没法在这里测 —— parseChannelBody 要走
    // org.json，而本地单测里的 org.json 是 Android 的桩实现（调用即抛 "not mocked"）。
    // 这段「Gitee 返回没有 digest」的实际行为靠上面那条 + 模拟器实测（v6.7.1 已验证直接安装可用）。

    /**
     * v6.7.5：浏览器下载地址由用户自己选 —— 两家都给，Gitee 在前（主通道），GitHub 明确标备用。
     * 地址是资产直链（点开即下），不是发布页。
     */
    @Test
    fun browserDownloadChoices_offersGiteeThenGithubBackup() {
        val c = UpdateCheck(
            message = "发现新版本 v6.7.5（当前 v6.7.4）",
            newTag = "6.7.5",
            downloadUrl = "https://gitee.com/o/r/releases/download/v6.7.5/x.apk",
            fileName = "FAFU-Campus-Assistant-v6.7.5.apk",
            sha256 = null,
            sigUrl = "https://gitee.com/o/r/releases/download/v6.7.5/x.apk.sig",
            channel = "Gitee",
            webRepo = CHANNEL_GITEE.webRepo,
        )
        val choices = browserDownloadChoices(c)
        assertEquals(2, choices.size)
        assertEquals("Gitee（主通道）", choices[0].label)
        assertEquals(
            "https://gitee.com/Void_Blank2007/fafu-campus-assistant/releases/download/v6.7.5/" +
                "FAFU-Campus-Assistant-v6.7.5.apk",
            choices[0].url,
        )
        assertEquals("GitHub（备用地址）", choices[1].label)
        assertEquals(
            "https://github.com/Blank2007/fafu-campus-assistant/releases/download/v6.7.5/" +
                "FAFU-Campus-Assistant-v6.7.5.apk",
            choices[1].url,
        )
        // .apk.zip 提示只看「最终打开的地址」：Gitee 那条提醒，GitHub 那条不提醒
        assertTrue(browserDownloadHintFor(choices[0].url)!!.contains(".apk.zip"))
        assertEquals(null, browserDownloadHintFor(choices[1].url))
    }

    @Test
    fun browserDownloadChoices_withoutTagFallsBackToReleasePages() {
        val c = UpdateCheck("检查失败：网络不畅，可直接点「浏览器下载」查看", null)
        val choices = browserDownloadChoices(c)
        assertEquals(2, choices.size)
        assertEquals(CHANNEL_GITEE.webRepo + "/releases/latest", choices[0].url)
        assertEquals(REPO_WEB + "/releases/latest", choices[1].url)

        // tag 被塞了路径/查询串也不能带进地址（防注入）
        val evil = c.copy(newTag = "../6.7.5?x=1")
        val urls = browserDownloadChoices(evil).map { it.url }
        assertTrue("got:$urls", urls.none { it.contains("?") || it.contains("/../") })
    }

    /** v6.7.5：弹窗里写明的下载来源 */
    @Test
    fun updateSourceLabel_namesTheChannel() {
        assertEquals("Gitee 主通道", updateSourceLabel("Gitee"))
        assertEquals("GitHub 备用通道", updateSourceLabel("GitHub"))
        assertEquals(null, updateSourceLabel(null))
        assertEquals(null, updateSourceLabel("Somewhere"))
    }
}

