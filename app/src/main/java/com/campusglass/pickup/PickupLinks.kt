package com.campusglass.pickup

/**
 * 一个「取件身份码」入口。
 *
 * 为什么不放在 AppJump 里：这一份是**纯数据 + 纯函数**，不碰 android.*，
 * 单测可以直接在 JVM 上跑（字段校验、自定义链接的解析与合并）。
 *
 * @param key 持久化用的稳定标识（SharedPreferences 的键名），改名会丢用户自定义链接
 * @param title 按钮标题
 * @param subtitle 按钮下的小字说明（告诉用户在哪个 App 的哪个位置）
 * @param pkg 目标 App 包名，用于 setPackage 定向打开、判断是否安装
 * @param uris 候选内部链接，按顺序尝试（第一条最常见）
 * @param webFallback 全都失败时用浏览器打开的网页兜底地址
 */
data class PickupEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val pkg: String,
    val uris: List<String>,
    val webFallback: String,
)

/**
 * 取件身份码入口表与链接解析（纯 Kotlin，无 Android 依赖）。
 *
 * 链接来源：chuhe0719/QuickJump（MIT）与 EidenLiu/pickup-code-launcher（MIT）里核对过的
 * 各 App 内部页面地址，逐字照抄、不做任何编码改写——h5Url 参数必须保持整体 urlencode 形态，
 * 一旦被解码或被二次编码，淘宝那边就会白屏。
 */
object PickupLinks {

    /** 自定义链接的持久化文件名 */
    const val PREFS_NAME = "pickup_jump"

    private const val TAOBAO_PKG = "com.taobao.taobao"
    private const val CAINIAO_PKG = "com.cainiao.wireless"
    private const val PDD_PKG = "com.xunmeng.pinduoduo"

    /** 淘宝身份码页的 h5 地址（已 urlencode，作为 h5Url 参数值用） */
    private const val TAOBAO_CODE_H5_ENC =
        "https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2F" +
            "last-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue"

    /** 淘宝校园驿站「待取快递」页的 h5 地址（已 urlencode） */
    private const val TAOBAO_PENDING_H5_ENC =
        "https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1100333%2F" +
            "last-mile-fe%2Fm-end-school-tab%2Fhome"

    /** 全部入口，顺序即界面顺序 */
    val entries: List<PickupEntry> = listOf(
        PickupEntry(
            key = "taobao_code",
            title = "淘宝 · 身份码",
            subtitle = "在淘宝 App 里直接打开取件身份码（校园驿站）",
            pkg = TAOBAO_PKG,
            uris = listOf(
                "taobao://m.taobao.com/tbopen/index.html?h5Url=$TAOBAO_CODE_H5_ENC",
                "tbopen://m.taobao.com/tbopen/index.html?h5Url=$TAOBAO_CODE_H5_ENC",
            ),
            webFallback =
                "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/" +
                    "end-collect-platform/identity-code?x-ssr=true",
        ),
        PickupEntry(
            key = "taobao_pending",
            title = "淘宝 · 待取快递",
            subtitle = "在淘宝 App 里看校园驿站的待取包裹",
            pkg = TAOBAO_PKG,
            uris = listOf(
                "taobao://m.taobao.com/tbopen/index.html?h5Url=$TAOBAO_PENDING_H5_ENC",
                "tbopen://m.taobao.com/tbopen/index.html?h5Url=$TAOBAO_PENDING_H5_ENC",
            ),
            webFallback =
                "https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/" +
                    "last-mile-fe/m-end-school-tab/home",
        ),
        PickupEntry(
            key = "cainiao_code",
            title = "菜鸟 · 身份码",
            subtitle = "在菜鸟 App 里打开身份码",
            pkg = CAINIAO_PKG,
            uris = listOf(
                "cainiao://desktop/station_code",
                "cainiao://client.main",
            ),
            webFallback =
                "https://market.m.taobao.com/app/cn-yz/multi-activity/authCode.html" +
                    "?bizEntry=ALIPAY_GUOGUO",
        ),
        PickupEntry(
            key = "pdd_code",
            title = "拼多多 · 身份码",
            subtitle = "在拼多多 App 里打开多多买菜身份码",
            pkg = PDD_PKG,
            uris = listOf(
                "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11",
                "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
            ),
            webFallback = "https://m.pinduoduo.net/mdkd/package?entry_source=18",
        ),
    )

    /** 按 key 找入口，找不到返回 null（自定义链接里出现过期 key 时不会崩） */
    fun entryOf(key: String): PickupEntry? = entries.firstOrNull { it.key == key }

    /**
     * 解析用户粘贴的自定义链接：按行拆分、去首尾空白、丢掉空行、去重。
     * 空串 / 只有空白 → 空列表（调用方据此回退默认链接）。
     */
    fun parseCustom(raw: String): List<String> {
        val out = LinkedHashSet<String>()
        raw.split('\n', '\r').forEach { line ->
            val t = line.trim()
            if (t.isNotEmpty()) out.add(t)
        }
        return out.toList()
    }

    /**
     * 把自定义链接排到候选列表最前面（自定义优先，默认链接仍作为后续回退）。
     * 两边都做 trim / 去空 / 去重，避免同一条链接被试两遍。
     */
    fun withCustom(base: List<String>, custom: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        custom.forEach { t -> val v = t.trim(); if (v.isNotEmpty()) out.add(v) }
        base.forEach { t -> val v = t.trim(); if (v.isNotEmpty()) out.add(v) }
        return out.toList()
    }
}
