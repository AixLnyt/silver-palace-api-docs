package dev.sp.gachaexport

import java.net.URLDecoder

/** 從剪貼簿的任意文字中找出抽卡連結。 */
data class Link(
    val url: String,
    val host: String,
    val poolId: String,
    val roleId: String,
    val lang: String,
    val timestamp: Long,
    val ticket: String,
) {
    fun ageSeconds(): Long = System.currentTimeMillis() / 1000 - timestamp
}

object LinkParser {
    // 主機限定為 silverpalacegame.com 底下，避免把憑證送到其他網站
    private val LINK = Regex(
        """https://[a-z0-9.-]+\.silverpalacegame\.com/gacha/redirect\?[^\s]*?sign=[0-9a-f]{32}""",
        RegexOption.IGNORE_CASE,
    )

    /** 還原錯誤畫面造成的文字變形，並移除所有空白與換行。 */
    fun normalize(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("\u00AE" + "ion=", "&region=") // &reg 被顯示成 ®
            .replace("\u00D7" + "tamp=", "&timestamp=") // &times 被顯示成 ×
            .replace(Regex("\\s+"), "")
    }

    fun find(raw: String): Link? {
        val m = LINK.find(normalize(raw)) ?: return null
        val url = m.value
        val host = url.substringAfter("https://").substringBefore("/")
        val q = parseQuery(url.substringAfter("?"))
        val ticket = q["ticket"] ?: return null
        val pool = q["pool_id"] ?: return null
        return Link(
            url = url,
            host = host,
            poolId = pool,
            roleId = q["role_id"] ?: "unknown",
            lang = q["lang"] ?: "c_zhtw",
            timestamp = q["timestamp"]?.toLongOrNull() ?: 0L,
            ticket = ticket,
        )
    }

    fun parseQuery(query: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (part in query.split("&")) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            out[part.substring(0, i)] = URLDecoder.decode(part.substring(i + 1), "UTF-8")
        }
        return out
    }
}
