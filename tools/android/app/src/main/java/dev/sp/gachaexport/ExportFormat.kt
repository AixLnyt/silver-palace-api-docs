package dev.sp.gachaexport

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 匯出的 JSON 格式（schema_version 1.0）。
 * 欄位名稱沿用 API 回應的原名；不含 ticket、token、sign、user_id、udid。
 */
object ExportFormat {
    const val APP_VERSION = "0.1.0"

    fun build(link: Link, records: List<Record>): String {
        val root = JSONObject()
        root.put("schema_version", "1.0")
        root.put("game", "silver-palace")
        root.put("source", JSONObject().put("app", "sp-gacha-export").put("app_version", APP_VERSION).put("platform", "android"))
        root.put("exported_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date()))
        root.put("uid", link.roleId)
        root.put("lang", link.lang)
        root.put("pool_id", link.poolId.toIntOrNull() ?: link.poolId)
        root.put("date_timezone", "server")
        root.put("total", records.size)
        val arr = JSONArray()
        for (r in records) {
            arr.put(
                JSONObject()
                    .put("date", r.date)
                    .put("pool_type_name", r.poolTypeName)
                    .put("item_type_name", r.itemTypeName)
                    .put("item_name", r.itemName)
                    .put("level", r.level)
                    .put("occ", r.occ)
            )
        }
        root.put("records", arr)
        return root.toString(2)
    }
}
