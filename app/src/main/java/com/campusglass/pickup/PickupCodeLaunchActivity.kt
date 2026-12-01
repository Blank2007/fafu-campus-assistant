package com.campusglass.pickup

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/**
 * 小部件点击用的透明中转页（v6.6）。
 *
 * 没有界面、没有布局，onCreate 里走一遍 [AppJump] 的回退链（候选链接 → App 首页 → 网页）
 * 后立刻 finish()。
 *
 * v6.6.1：取件小部件合并成「淘宝 + 拼多多」一个部件，点哪半边由 [EXTRA_KEY] 决定入口。这样小部件只需要一个 PendingIntent.getActivity，不必依赖
 * Android 10+ 受限的后台启动。
 */
class PickupCodeLaunchActivity : Activity() {

    companion object {
        /** 小部件点的是哪个入口：[PickupLinks] 里的 key（taobao_code / pdd_code） */
        const val EXTRA_KEY = "pickup_key"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent?.getStringExtra(EXTRA_KEY)
        val entry = (key?.let { PickupLinks.entryOf(it) }) ?: PickupLinks.entries.firstOrNull()
        if (entry == null) {
            Toast.makeText(this, "取件入口缺失", Toast.LENGTH_SHORT).show()
        } else {
            AppJump.open(this, entry)
        }
        finish()
    }
}
