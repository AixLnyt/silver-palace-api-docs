package dev.sp.gachaexport

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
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

    private lateinit var pkgInput: EditText
    private lateinit var vpnStatus: TextView
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var saveBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private val usedTickets = HashSet<String>()
    private var pendingJson: String? = null
    private var pendingName = "export.json"
    private var pendingPkg = DnsVpnService.DEFAULT_PACKAGE

    @Volatile
    private var busy = false

    private val reqSave = 1001
    private val reqVpn = 1002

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
            text = "1. 按「開始攔截」。只會攔截《白銀之城》這個 App 的抽卡網域，其他 App 不受影響；第一次需同意系統的 VPN 提示。手機一次只能開一個 VPN，若 Rethink 正在執行請先停止。\n" +
                "2. 完全關閉遊戲後重開，打開破幕紀錄，出現「網頁無法使用」後，長按文字、全選並複製。整段複製即可，不必整理。\n" +
                "3. 回到本 App，會自動讀取並抓取；也可貼在下方後按「開始抓取」。\n" +
                "4. 抓取成功後會自動停止攔截，再按「儲存 JSON」選擇位置。每個破幕類型需各複製一次，要重新按「開始攔截」。"
            textSize = 14f
            setPadding(0, dp(8), 0, dp(12))
        })

        pkgInput = EditText(this).apply {
            setText(DnsVpnService.DEFAULT_PACKAGE)
            hint = "遊戲套件名稱"
            inputType = InputType.TYPE_CLASS_TEXT
            textSize = 13f
            setSingleLine(true)
        }
        col.addView(pkgInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val vpnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        vpnRow.addView(
            Button(this).apply {
                text = "開始攔截"
                setOnClickListener { startIntercept() }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        vpnRow.addView(
            Button(this).apply {
                text = "停止攔截"
                setOnClickListener { stopIntercept() }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        col.addView(vpnRow)

        vpnStatus = TextView(this).apply {
            textSize = 14f
            setPadding(0, dp(4), 0, dp(12))
        }
        col.addView(vpnStatus)

        input = EditText(this).apply {
            hint = "貼上錯誤畫面的全部文字"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP
        }
        col.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(
            Button(this).apply {
                text = "讀取剪貼簿"
                setOnClickListener { readClipboard(manual = true) }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        row.addView(
            Button(this).apply {
                text = "開始抓取"
                setOnClickListener { start(input.text.toString(), silent = false) }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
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

        // 還原被系統回收前的狀態（避免抓到的資料遺失）
        if (savedInstanceState != null) {
            status.text = savedInstanceState.getString("status") ?: ""
            pendingJson = savedInstanceState.getString("json")
            pendingName = savedInstanceState.getString("name") ?: pendingName
            savedInstanceState.getStringArrayList("tickets")?.let { usedTickets.addAll(it) }
            if (pendingJson != null) saveBtn.visibility = View.VISIBLE
        }
        refreshVpnState()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("status", status.text.toString())
        pendingJson?.takeIf { it.length < 200_000 }?.let { outState.putString("json", it) }
        outState.putString("name", pendingName)
        outState.putStringArrayList("tickets", ArrayList(usedTickets))
    }

    override fun onResume() {
        super.onResume()
        refreshVpnState()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Android 10 以上只有在前景且取得焦點時才能讀剪貼簿
        if (hasFocus && !busy) readClipboard(manual = false)
    }

    // ---------- 攔截（只作用於遊戲 App 的 DNS） ----------

    private fun startIntercept() {
        pendingPkg = pkgInput.text.toString().trim().ifEmpty { DnsVpnService.DEFAULT_PACKAGE }
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            @Suppress("DEPRECATION")
            startActivityForResult(prepare, reqVpn)
        } else {
            launchVpn()
        }
    }

    private fun launchVpn() {
        startService(
            Intent(this, DnsVpnService::class.java)
                .setAction(DnsVpnService.ACTION_START)
                .putExtra(DnsVpnService.EXTRA_PACKAGE, pendingPkg)
        )
        handler.postDelayed({ refreshVpnState() }, 800)
    }

    private fun stopIntercept() {
        startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_STOP))
        handler.postDelayed({ refreshVpnState() }, 500)
    }

    private fun refreshVpnState() {
        vpnStatus.text = when {
            DnsVpnService.running ->
                "攔截中：僅限 ${DnsVpnService.targetPackage}，已攔截 ${DnsVpnService.blockedCount} 次查詢。"
            DnsVpnService.lastError != null -> "攔截啟動失敗：${DnsVpnService.lastError}"
            else -> "未攔截。"
        }
    }

    // ---------- 抓取 ----------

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
                    if (DnsVpnService.running) {
                        stopIntercept()
                        log("已自動停止攔截，遊戲的破幕紀錄可恢復正常。")
                    }
                }
            } catch (e: GachaException) {
                runOnUiThread { log("失敗：${e.message}") }
            } catch (e: java.net.ConnectException) {
                runOnUiThread { log("失敗：無法連線到抽卡伺服器。請確認本 App 沒有被攔截（內建攔截只作用於遊戲；若使用 Rethink，規則需只設在遊戲上），並檢查網路。") }
            } catch (e: java.net.UnknownHostException) {
                runOnUiThread { log("失敗：無法解析抽卡伺服器的網域。請確認本 App 沒有被攔截（內建攔截只作用於遊戲；若使用 Rethink，規則需只設在遊戲上），並檢查網路。") }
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
        if (requestCode == reqVpn) {
            if (resultCode == RESULT_OK) launchVpn() else vpnStatus.text = "未取得 VPN 授權，無法攔截。"
            return
        }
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
