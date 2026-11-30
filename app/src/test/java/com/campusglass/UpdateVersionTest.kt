package com.campusglass

import com.campusglass.update.compareVersion
import com.campusglass.update.plainNotes
import com.campusglass.update.releasePageUrl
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
}

