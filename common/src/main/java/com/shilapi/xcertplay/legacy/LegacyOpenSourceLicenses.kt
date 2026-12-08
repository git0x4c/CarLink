package com.shilapi.xcertplay.legacy

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.widget.ScrollView
import android.widget.TextView

/**
 * In-app Appropriate Legal Notices (GNU AGPL-3.0 §5(d)) and bundled open-source license texts.
 *
 * All full license texts and THIRD_PARTY_NOTICES are synced at build time from the repository root
 * into `assets/licenses/` so every distributed APK carries complete verbatim copyright notices,
 * license conditions, and warranty disclaimers offline.
 */
internal object LegacyOpenSourceLicenses {
    data class Entry(val title: String, val assetPath: String)

    val entries: List<Entry> = listOf(
        Entry("法律声明与无担保提示", ""),
        Entry("第三方组件与原作者声明 (THIRD_PARTY_NOTICES)", "licenses/THIRD_PARTY_NOTICES.txt"),
        Entry("GNU AGPL-3.0（CarPlayLegacy44 / CarLink）", "licenses/AGPL-3.0.txt"),
        Entry("GNU GPL-3.0（DiPlay / xcertplay）", "licenses/GPL-3.0.txt"),
        Entry("Apache License 2.0（JmDNS / AndroidX / Kotlin）", "licenses/Apache-2.0.txt"),
        Entry("BSD 3-Clause（Concentus Opus 解码器）", "licenses/BSD-3-Clause-Concentus.txt"),
        Entry("MIT License（Bouncy Castle 加密库）", "licenses/MIT-BouncyCastle.txt"),
        Entry("MIT License（SLF4J）", "licenses/MIT-SLF4J.txt"),
    )

    const val LEGAL_NOTICE_SUMMARY: String =
        "CarPlayLegacy44 是基于 CarLink（AGPL-3.0）、DiPlay（GPL-3.0）、xcertplay（GPL-3.0）" +
            "及 JmDNS / Concentus / Bouncy Castle / SLF4J / AndroidX 等开源项目开发的独立衍生项目，由 git0x4c 维护。\n\n" +
            "【许可证边界与兼容依据】\n" +
            "• CarPlayLegacy44 整体及 CarLink 衍生部分：GNU AGPL-3.0\n" +
            "• DiPlay / DiPlay Geely 4.3/4.4 / xcertplay 核心引擎：GNU GPL-3.0（依据 GPL-3.0 第 13 条明确允许与 AGPL-3.0 作品组合）\n" +
            "• JmDNS（含 Android 4.3/4.4 修改声明）/ AndroidX / Kotlin：Apache-2.0（与 GPLv3 兼容）\n" +
            "• Concentus：BSD-3-Clause；Bouncy Castle / SLF4J：MIT（宽松许可，与 GPLv3 兼容）\n" +
            "各第三方组件保留其原始版权与许可证，不被重新授权为 AGPL-3.0。\n\n" +
            "【对应源码】\n" +
            "https://github.com/git0x4c/CarPlayLegacy44\n" +
            "每个正式发布的 APK 均对应仓库中的固定 Git Tag 完整源代码与构建脚本。\n\n" +
            "【无担保声明（NO WARRANTY）】\n" +
            "本软件按“现状”提供，不附带任何明示或暗示的担保，包括但不限于适销性及特定用途适用性担保。" +
            "详见本应用内置的 GNU AGPL-3.0 与 GNU GPL-3.0 完整协议文本。\n\n" +
            "【商标与免责声明】\n" +
            "CarPlay 与 iPhone 为 Apple Inc. 注册商标。本软件为非官方社区实验项目，未经 Apple 或汽车厂商认证。"

    fun readText(context: Context, entry: Entry): String {
        if (entry.assetPath.isEmpty()) return LEGAL_NOTICE_SUMMARY
        return runCatching {
            context.assets.open(entry.assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { error ->
            "无法读取内置许可文件（${entry.assetPath}）：${error.message ?: "unknown"}"
        }
    }

    fun showDialog(activity: Activity) {
        val titles = entries.map { it.title }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle("开源许可证与法律声明")
            .setItems(titles) { _, which ->
                val chosen = entries[which]
                showEntryText(activity, chosen)
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun showEntryText(activity: Activity, entry: Entry) {
        val density = activity.resources.displayMetrics.density
        val padH = (20 * density).toInt()
        val padV = (16 * density).toInt()
        val view = TextView(activity).apply {
            text = readText(activity, entry)
            textSize = 13f
            setTextColor(Color.rgb(241, 245, 252))
            typeface = if (entry.assetPath.endsWith(".txt")) Typeface.MONOSPACE else Typeface.SANS_SERIF
            setPadding(padH, padV, padH, padV)
            setTextIsSelectable(true)
        }
        val scroll = ScrollView(activity).apply {
            setBackgroundColor(Color.rgb(12, 17, 27))
            addView(view)
        }
        AlertDialog.Builder(activity)
            .setTitle(entry.title)
            .setView(scroll)
            .setPositiveButton("返回列表") { _, _ -> showDialog(activity) }
            .setNegativeButton("关闭", null)
            .show()
    }
}
