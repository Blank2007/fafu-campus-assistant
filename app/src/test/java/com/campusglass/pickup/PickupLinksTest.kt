package com.campusglass.pickup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

/**
 * 取件身份码入口表的纯逻辑单测（JVM，无 Android 依赖）。
 *
 * 锁住三类容易悄悄坏掉的东西：
 * 1. 入口表自身完整性（key 不重复、每条都有链接和包名）；
 * 2. 淘宝身份码的 h5Url 必须整体 urlencode——手工"修"链接时最容易被解码成裸参数；
 * 3. 自定义链接的解析/合并规则（排最前、按行拆、空串回退默认）。
 */
class PickupLinksTest {

    // ---------------- 入口表完整性 ----------------

    @Test
    fun entryKeys_areUniqueAndNonBlank() {
        val keys = PickupLinks.entries.map { it.key }
        assertTrue("入口不能为空", keys.isNotEmpty())
        assertEquals("入口 key 不能重复", keys.size, keys.distinct().size)
        keys.forEach { assertTrue("key 不能是空白: '"+it+"'", it.isNotBlank()) }
        assertEquals(
            setOf("taobao_code", "taobao_pending", "cainiao_code", "pdd_code"),
            keys.toSet(),
        )
    }

    @Test
    fun everyEntry_hasUriAndPackage() {
        PickupLinks.entries.forEach { e ->
            assertTrue(""+e.key+" 至少要有 1 条候选 uri", e.uris.isNotEmpty())
            e.uris.forEach { assertTrue(""+e.key+" 的 uri 不能是空白", it.isNotBlank()) }
            assertTrue(""+e.key+" 的包名不能为空", e.pkg.isNotBlank())
            assertTrue(""+e.key+" 的标题不能为空", e.title.isNotBlank())
            assertTrue(""+e.key+" 的副标题不能为空", e.subtitle.isNotBlank())
            assertTrue(""+e.key+" 要有 http(s) 网页兜底", e.webFallback.startsWith("https://"))
        }
    }

    @Test
    fun entryOf_returnsEntryOrNull() {
        assertEquals("com.taobao.taobao", PickupLinks.entryOf("taobao_code")?.pkg)
        assertEquals("com.cainiao.wireless", PickupLinks.entryOf("cainiao_code")?.pkg)
        assertEquals("com.xunmeng.pinduoduo", PickupLinks.entryOf("pdd_code")?.pkg)
        assertEquals(null, PickupLinks.entryOf("no_such_entry"))
    }

    // ---------------- 淘宝 h5Url 编码 ----------------

    /** 取 uri 里 h5Url= 之后那段（后面的内容都是它的值，不带其它参数） */
    private fun h5UrlOf(uri: String): String {
        val idx = uri.indexOf("h5Url=")
        assertTrue("链接里必须有 h5Url 参数: "+uri, idx >= 0)
        return uri.substring(idx + "h5Url=".length)
    }

    @Test
    fun taobaoCode_h5UrlIsFullyEncoded() {
        val e = PickupLinks.entryOf("taobao_code")!!
        assertTrue("至少一条 taobao:// 链接", e.uris.any { it.startsWith("taobao://") })
        assertTrue("至少一条 tbopen:// 链接", e.uris.any { it.startsWith("tbopen://") })
        e.uris.forEach { uri ->
            val h5 = h5UrlOf(uri)
            assertFalse("h5Url 里不能有裸 & : "+h5, h5.contains("&"))
            assertFalse("h5Url 里不能有裸 :// : "+h5, h5.contains("://"))
            assertTrue("h5Url 里的 : 必须编码成 %3A", h5.contains("%3A"))
            assertTrue("h5Url 里的 / 必须编码成 %2F", h5.contains("%2F"))
            assertEquals(
                "解码后应回到淘宝身份码页",
                "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/" +
                    "end-collect-platform/identity-code?x-ssr=true",
                URLDecoder.decode(h5, "UTF-8"),
            )
        }
    }

    @Test
    fun taobaoPending_h5UrlIsFullyEncoded() {
        val e = PickupLinks.entryOf("taobao_pending")!!
        e.uris.forEach { uri ->
            val h5 = h5UrlOf(uri)
            assertFalse("h5Url 里不能有裸 & : "+h5, h5.contains("&"))
            assertFalse("h5Url 里不能有裸 :// : "+h5, h5.contains("://"))
            assertEquals(
                "https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/" +
                    "last-mile-fe/m-end-school-tab/home",
                URLDecoder.decode(h5, "UTF-8"),
            )
        }
    }

    @Test
    fun pinduoduoCode_firstUriKeepsIdentityCodeTab() {
        val e = PickupLinks.entryOf("pdd_code")!!
        assertTrue(e.uris.first().contains("mdkd/package"))
        assertTrue(e.uris.first().contains("tab=ID_CODE"))
        assertTrue(e.uris.any { it == "pinduoduo://com.xunmeng.pinduoduo/mdkd/package" })
    }

    // ---------------- 自定义链接解析 ----------------

    @Test
    fun parseCustom_splitsNewlinesAndTrims() {
        assertEquals(
            listOf("taobao://a", "tbopen://b", "https://c"),
            PickupLinks.parseCustom("  taobao://a \n\r\n tbopen://b\n\thttps://c  \n"),
        )
    }

    @Test
    fun parseCustom_blankMeansNoOverride() {
        assertEquals(emptyList<String>(), PickupLinks.parseCustom(""))
        assertEquals(emptyList<String>(), PickupLinks.parseCustom("   \n\n\r\n  "))
    }

    @Test
    fun parseCustom_dedupesRepeatedLines() {
        assertEquals(
            listOf("taobao://a", "taobao://b"),
            PickupLinks.parseCustom("taobao://a\ntaobao://a\n taobao://b \n"),
        )
    }

    @Test
    fun withCustom_putsCustomFirst() {
        val base = listOf("taobao://default1", "tbopen://default2")
        val merged = PickupLinks.withCustom(base, listOf("myapp://custom"))
        assertEquals(listOf("myapp://custom", "taobao://default1", "tbopen://default2"), merged)
    }

    @Test
    fun withCustom_emptyCustomFallsBackToBase() {
        val base = listOf("taobao://default1", "tbopen://default2")
        assertEquals(base, PickupLinks.withCustom(base, emptyList()))
        assertEquals(base, PickupLinks.withCustom(base, listOf("", "  ")))
    }

    @Test
    fun withCustom_dedupesAgainstBase() {
        val base = listOf("taobao://a", "taobao://b")
        assertEquals(listOf("taobao://b", "taobao://a"), PickupLinks.withCustom(base, listOf("taobao://b")))
        assertEquals(base, PickupLinks.withCustom(base, listOf("taobao://a")))
    }
}
