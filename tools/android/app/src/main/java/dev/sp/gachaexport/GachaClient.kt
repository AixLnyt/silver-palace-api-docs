package dev.sp.gachaexport

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Record(
    val date: String,
    val poolTypeName: String,
    val itemTypeName: String,
    val itemName: String,
    val level: Int,
    val occ: Int,
)

class GachaException(message: String) : Exception(message)

/** 用連結換取 token，再依游標翻完所有分頁。流程見 API 文件。 */
class GachaClient(private val log: (String) -> Unit) {

    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    fun fetchAll(link: Link): List<Record> {
        val base = "https://${link.host}"

        val (finalUrl, html) = openWithRedirects(link.url)
        val result = LinkParser.parseQuery(finalUrl.substringAfter("?", "")).get("result")
        if (!result.isNullOrEmpty()) throw GachaException(explain(result))

        val token = Regex("GACHA_ACCESS_TOKEN\\s*=\\s*\"([^\"]*)\"").find(html)?.groupValues?.get(1)
        if (token.isNullOrEmpty()) throw GachaException("沒有取得 token，ticket 可能已過期。請重新打開破幕紀錄再複製。")
        val listPath = Regex("GACHA_LIST_URL\\s*=\\s*\"([^\"]*)\"").find(html)?.groupValues?.get(1)
            ?.takeIf { it.isNotEmpty() } ?: "/server/index.php/gacha/get_list"
        val listUrl = if (listPath.startsWith("http")) listPath else base + listPath
        ensureOfficialHost(listUrl)

        val rows = ArrayList<Array<String>>() // date, poolType, itemType, name, level
        var cursor = ""
        var total = 1
        var page = 1
        while (page <= total) {
            val json = getPage(listUrl, page, cursor, token, base)
            val data = json.optJSONObject("data") ?: throw GachaException("第 $page 頁沒有資料")
            if (page == 1) total = maxOf(1, data.optInt("total_page", 1))
            val arr = data.optJSONArray("log_data")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    rows.add(
                        arrayOf(
                            o.optString("date"),
                            o.optString("pool_type_name"),
                            o.optString("item_type_name"),
                            o.optString("item_name"),
                            o.optInt("level", 0).toString(),
                        )
                    )
                }
            }
            cursor = if (data.isNull("next_cursor")) "" else data.opt("next_cursor").toString()
            log("第 $page / $total 頁")
            page++
            Thread.sleep(700)
        }

        // 同一次十連的時間相同、回應也沒有唯一 ID，用「相同內容的第幾筆」當序號
        val count = HashMap<String, Int>()
        return rows.map { r ->
            val key = r.joinToString("|")
            val n = (count[key] ?: 0) + 1
            count[key] = n
            Record(r[0], r[1], r[2], r[3], r[4].toInt(), n)
        }
    }

    private fun getPage(listUrl: String, page: Int, cursor: String, token: String, base: String): JSONObject {
        var last: Exception? = null
        for (attempt in 1..3) {
            try {
                val q = "page=$page&cursor=${URLEncoder.encode(cursor, "UTF-8")}&t=${System.currentTimeMillis()}"
                val sep = if (listUrl.contains("?")) "&" else "?"
                val conn = URL("$listUrl$sep$q").openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                conn.setRequestProperty("User-Agent", userAgent)
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.setRequestProperty("Referer", "$base/c_zhtw/gacha")
                conn.setRequestProperty("Accept", "application/json")
                val code = conn.responseCode
                if (code != 200) throw GachaException("HTTP $code")
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                if (json.optInt("code", -1) != 0) {
                    throw GachaException("第 $page 頁失敗：code=${json.opt("code")} desc=${json.optString("desc")}")
                }
                return json
            } catch (e: Exception) {
                last = e
                if (attempt < 3) Thread.sleep(1000)
            }
        }
        throw GachaException(last?.message ?: "請求失敗")
    }

    /** 手動處理轉址，並確認每一跳都在官方網域內。回傳最後的網址與內容。 */
    private fun openWithRedirects(start: String): Pair<String, String> {
        var current = start
        repeat(6) {
            ensureOfficialHost(current)
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", userAgent)
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: throw GachaException("轉址缺少 Location")
                current = URL(URL(current), loc).toString()
                conn.disconnect()
                return@repeat
            }
            if (code != 200) throw GachaException("驗證請求失敗：HTTP $code")
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return Pair(current, body)
        }
        throw GachaException("轉址次數過多")
    }

    private fun ensureOfficialHost(url: String) {
        val u = URL(url)
        if (u.protocol != "https" || !u.host.endsWith(".silverpalacegame.com")) {
            throw GachaException("拒絕連線到非官方網域：${u.host}")
        }
    }

    private fun explain(code: String): String = when (code) {
        "invalid_ticket" -> "驗證未通過（invalid_ticket）：ticket 已過期或已被使用。請回遊戲重新打開破幕紀錄，再複製一次。"
        "invalid_sign" -> "驗證未通過（invalid_sign）：連結可能複製不完整，請重新全選複製。"
        else -> "驗證未通過（$code）。請重新打開破幕紀錄再複製。"
    }
}
