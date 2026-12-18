package dev.sp.gachaexport

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var saveBtn: Button

    private val usedTickets = HashSet<String>()
    private var pendingJson: String? = null
    private var pendingName = "export.json"

    @Volatile
    private var busy = false

    private val reqSave = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = dp(20)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad + dp(24), pad, pad)
        }

        col.addView(TextView(this).apply {
            text = "破幕紀錄匯出"
            textSize = 24f
        })
        col.addView(TextView(this).apply {
            text = "1. 以 Rethink 封鎖 pd-release-asia-gacha.silverpalacegame.com 並啟動，再到 Rethink 的「應用程式」把本 App 設為略過（否則本 App 也會被擋）。\n" +
                "2. 在遊戲內打開破幕紀錄，出現「網頁無法使用」後，長按文字、全選並複製。整段複製即可，不必整理。\n" +
                "3. 回到本 App，會自動讀取並抓取；也可貼在下方後按「開始」。\n" +
                "4. 抓取成功後按「儲存 JSON」選擇位置。\n" +
                "匯出完成後請關閉 Rethink 的封鎖，遊戲內的破幕紀錄才會恢復正常。每個破幕類型需各複製一次。"
            textSize = 14f
            setPadding(0, dp(8), 0, dp(12))
        })

        input = EditText(this).apply {
            hint = "貼上錯誤畫面的全部文字"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 6
            gravity = android.view.Gravity.TOP
        }
        col.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val readBtn = Button(this).apply {
            text = "讀取剪貼簿"
            setOnClickListener { readClipboard(manual = true) }
        }
        val startBtn = Button(this).apply {
            text = "開始"
            setOnClickListener { start(input.text.toString(), silent = false) }
        }
        row.addView(readBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(startBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(row)

        status = TextView(this).apply {
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(0, dp(12), 0, dp(12))
        }
        col.addView(status)

        saveBtn = Button(this).apply {
            text = "儲存 JSON"
            visibility = View.GONE
            setOnClickListener { openSavePicker() }
        }
        col.addView(saveBtn)

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Android 10 以上只有在前景且取得焦點時才能讀剪貼簿
        if (hasFocus && !busy) readClipboard(manual = false)
    }

    private fun readClipboard(manual: Boolean) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this)?.toString() else null
        if (text.isNullOrBlank() || LinkParser.find(text) == null) {
            if (manual) status.text = "剪貼簿裡沒有找到抽卡連結。"
            return
        }
        // 憑證不留在剪貼簿裡
        cm.setPrimaryClip(ClipData.newPlainText("", ""))
        start(text, silent = !manual)
    }

    private fun start(raw: String, silent: Boolean) {
        if (busy) return
        val link = LinkParser.find(raw)
        if (link == null) {
            if (!silent) status.text = "找不到抽卡連結。請確認複製的是遊戲「網頁無法使用」畫面的全部文字。"
            return
        }
        if (!usedTickets.add(link.ticket)) {
            if (!silent) status.text = "這個連結已經使用過。請回遊戲重新打開破幕紀錄，再複製一次。"
            return
        }

        busy = true
        pendingJson = null
        saveBtn.visibility = View.GONE
        input.setText("")
        status.text = ""
        log("卡池編號 ${link.poolId}，ticket 已產生 ${link.ageSeconds()} 秒，立即驗證...")

        Thread {
            try {
                val records = GachaClient { m -> runOnUiThread { log(m) } }.fetchAll(link)
                val json = ExportFormat.build(link, records)
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                runOnUiThread {
                    pendingJson = json
                    pendingName = "silver-palace_${link.roleId}_pool-${link.poolId}_$stamp.json"
                    log("抓取成功：共 ${records.size} 筆。")
                    saveBtn.visibility = View.VISIBLE
                }
            } catch (e: GachaException) {
                runOnUiThread { log("失敗：${e.message}") }
            } catch (e: java.net.ConnectException) {
                runOnUiThread { log("失敗：無法連線到抽卡伺服器。若使用 Rethink 封鎖網域，請在 Rethink 的「應用程式」中把本 App 設為略過；否則請檢查網路。") }
            } catch (e: java.net.UnknownHostException) {
                runOnUiThread { log("失敗：無法解析抽卡伺服器的網域。若使用 Rethink 封鎖網域，請在 Rethink 的「應用程式」中把本 App 設為略過；否則請檢查網路。") }
            } catch (e: Exception) {
                runOnUiThread { log("失敗：${e.javaClass.simpleName} ${e.message ?: ""}") }
            } finally {
                busy = false
            }
        }.start()
    }

    private fun openSavePicker() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, pendingName)
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, reqSave)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != reqSave || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val json = pendingJson ?: return
        try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                ?: throw IllegalStateException("無法開啟輸出檔案")
            log("已儲存。")
            Toast.makeText(this, "已儲存", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            log("儲存失敗：${e.message}")
        }
    }

    private fun log(msg: String) {
        status.append(msg + "\n")
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
