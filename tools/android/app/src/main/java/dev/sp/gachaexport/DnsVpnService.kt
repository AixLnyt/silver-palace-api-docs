package dev.sp.gachaexport

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.Executors

/**
 * 只作用於指定 App（預設為遊戲）的本機 VPN。
 * 只路由虛擬 DNS 位址：遊戲查詢抽卡網域時回覆 0.0.0.0，其他查詢轉給原本的 DNS，
 * 其餘流量完全不經過本服務。其他 App（包含本 App）不受影響。
 */
class DnsVpnService : VpnService() {

    companion object {
        const val ACTION_START = "dev.sp.gachaexport.START"
        const val ACTION_STOP = "dev.sp.gachaexport.STOP"
        const val EXTRA_PACKAGE = "pkg"
        const val DEFAULT_PACKAGE = "com.elementagames.silverpalace.google"

        @Volatile
        var running = false

        @Volatile
        var lastError: String? = null

        @Volatile
        var blockedCount = 0

        @Volatile
        var targetPackage: String = DEFAULT_PACKAGE
    }

    private var pfd: ParcelFileDescriptor? = null
    private var worker: Thread? = null
    private val pool = Executors.newCachedThreadPool()
    private val writeLock = Any()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                stopSelf()
            }
            ACTION_START -> startVpn(intent.getStringExtra(EXTRA_PACKAGE) ?: DEFAULT_PACKAGE)
        }
        return START_NOT_STICKY
    }

    private fun startVpn(pkg: String) {
        if (running) return
        lastError = null
        blockedCount = 0
        targetPackage = pkg
        try {
            val builder = Builder()
                .setSession("破幕紀錄攔截")
                .addAddress("10.77.0.1", 32)
                .addDnsServer("10.77.0.2")
                .addRoute("10.77.0.2", 32)
                .setMtu(1500)
                .setBlocking(true)
                .addAllowedApplication(pkg)
            val fd = builder.establish()
            if (fd == null) {
                lastError = "尚未取得 VPN 授權"
                stopSelf()
                return
            }
            pfd = fd
            running = true
            worker = Thread { loop(fd) }.also { it.start() }
        } catch (e: PackageManager.NameNotFoundException) {
            lastError = "找不到遊戲 App：$pkg"
            stopSelf()
        } catch (e: Exception) {
            lastError = "${e.javaClass.simpleName} ${e.message ?: ""}"
            stopSelf()
        }
    }

    private fun loop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        try {
            while (running) {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val q = DnsPacket.parse(buf, n) ?: continue
                if (DnsPacket.isBlocked(q.name)) {
                    blockedCount++
                    write(output, DnsPacket.wrap(q, DnsPacket.blockedDns(q)))
                } else {
                    pool.execute { forward(q, output) }
                }
            }
        } catch (e: IOException) {
            // 停止時關閉 TUN 會觸發，屬正常結束
        } finally {
            running = false
        }
    }

    private fun forward(q: DnsPacket.Query, output: FileOutputStream) {
        try {
            val up = upstream()
            DatagramSocket().use { s ->
                protect(s) // 讓這個連線不要再繞回 VPN
                s.soTimeout = 3000
                s.send(DatagramPacket(q.dns, q.dns.size, up, 53))
                val rb = ByteArray(4096)
                val rp = DatagramPacket(rb, rb.size)
                s.receive(rp)
                write(output, DnsPacket.wrap(q, rb.copyOf(rp.length)))
            }
        } catch (e: Exception) {
            // 逾時或失敗就不回覆，應用程式會自行重試
        }
    }

    private fun write(output: FileOutputStream, packet: ByteArray) {
        synchronized(writeLock) {
            try {
                output.write(packet)
            } catch (e: IOException) {
                // TUN 已關閉
            }
        }
    }

    private fun upstream(): InetAddress {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val lp = cm.getLinkProperties(cm.activeNetwork)
            val v4 = lp?.dnsServers?.firstOrNull { it is Inet4Address }
            if (v4 != null) return v4
        } catch (e: Exception) {
            // 改用備援
        }
        return InetAddress.getByName("1.1.1.1")
    }

    private fun stopVpn() {
        running = false
        try {
            pfd?.close()
        } catch (e: IOException) {
            // 忽略
        }
        pfd = null
        worker = null
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        pool.shutdownNow()
        super.onDestroy()
    }
}
