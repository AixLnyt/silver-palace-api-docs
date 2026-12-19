package dev.sp.gachaexport

import java.io.ByteArrayOutputStream

/** 最小化的 IPv4 / UDP / DNS 封包處理，只用來攔截抽卡網域的 DNS 查詢。 */
object DnsPacket {
    /** 虛擬 DNS 伺服器位址。系統只會把查詢它的封包送進 VPN。 */
    val FAKE_DNS = byteArrayOf(10, 77, 0, 2)

    private val BLOCKED = Regex("^pd-release-[a-z0-9-]+-gacha\\.silverpalacegame\\.com$")

    class Query(
        val srcIp: ByteArray,
        val srcPort: Int,
        val dns: ByteArray,
        val name: String,
        val qtype: Int,
        val questionEnd: Int,
    )

    fun isBlocked(name: String): Boolean = BLOCKED.matches(name)

    private fun u16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    /** 解析 TUN 讀到的封包；不是送往虛擬 DNS 的 UDP 53 查詢就回傳 null。 */
    fun parse(buf: ByteArray, len: Int): Query? {
        if (len < 28) return null
        if (((buf[0].toInt() ushr 4) and 0xF) != 4) return null
        val ihl = (buf[0].toInt() and 0x0F) * 4
        if (ihl < 20 || len < ihl + 8) return null
        if ((buf[9].toInt() and 0xFF) != 17) return null
        if (!buf.copyOfRange(16, 20).contentEquals(FAKE_DNS)) return null
        val total = minOf(u16(buf, 2), len)
        if (u16(buf, ihl + 2) != 53) return null
        val srcPort = u16(buf, ihl)
        val dnsStart = ihl + 8
        val dnsEnd = minOf(total, ihl + u16(buf, ihl + 4))
        if (dnsEnd - dnsStart < 12) return null
        val dns = buf.copyOfRange(dnsStart, dnsEnd)
        if (u16(dns, 4) < 1) return null

        var p = 12
        val sb = StringBuilder()
        while (true) {
            if (p >= dns.size) return null
            val l = dns[p].toInt() and 0xFF
            if (l == 0) {
                p++
                break
            }
            if ((l and 0xC0) != 0) return null
            if (p + 1 + l > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(dns, p + 1, l, Charsets.US_ASCII))
            p += 1 + l
        }
        if (p + 4 > dns.size) return null
        return Query(buf.copyOfRange(12, 16), srcPort, dns, sb.toString().lowercase(), u16(dns, p), p + 4)
    }

    /** 被攔截的網域：A 回 0.0.0.0、AAAA 回 ::，其他類型回「無資料」。 */
    fun blockedDns(q: Query): ByteArray {
        val d = q.dns
        val out = ByteArrayOutputStream()
        out.write(d[0].toInt())
        out.write(d[1].toInt())
        out.write(0x80 or (d[2].toInt() and 0x01)) // QR=1，保留 RD
        out.write(0x80) // RA=1，RCODE=0
        out.write(0)
        out.write(1) // QDCOUNT
        val answer = q.qtype == 1 || q.qtype == 28
        out.write(0)
        out.write(if (answer) 1 else 0) // ANCOUNT
        out.write(0); out.write(0); out.write(0); out.write(0) // NSCOUNT、ARCOUNT
        out.write(d, 12, q.questionEnd - 12)
        if (answer) {
            out.write(0xC0); out.write(0x0C) // 名稱指向問題區
            out.write(0); out.write(q.qtype)
            out.write(0); out.write(1) // IN
            out.write(0); out.write(0); out.write(0); out.write(5) // TTL
            val rdLen = if (q.qtype == 1) 4 else 16
            out.write(0); out.write(rdLen)
            repeat(rdLen) { out.write(0) }
        }
        return out.toByteArray()
    }

    /** 把 DNS 回應包成 IPv4 + UDP 封包，寫回 TUN。 */
    fun wrap(q: Query, dns: ByteArray): ByteArray {
        val total = 20 + 8 + dns.size
        val p = ByteArray(total)
        p[0] = 0x45
        p[2] = (total ushr 8).toByte()
        p[3] = total.toByte()
        p[6] = 0x40 // DF
        p[8] = 64 // TTL
        p[9] = 17 // UDP
        System.arraycopy(FAKE_DNS, 0, p, 12, 4)
        System.arraycopy(q.srcIp, 0, p, 16, 4)
        val sum = checksum(p, 0, 20)
        p[10] = (sum ushr 8).toByte()
        p[11] = sum.toByte()
        p[20] = 0
        p[21] = 53
        p[22] = (q.srcPort ushr 8).toByte()
        p[23] = q.srcPort.toByte()
        val udpLen = 8 + dns.size
        p[24] = (udpLen ushr 8).toByte()
        p[25] = udpLen.toByte()
        // UDP 檢查碼在 IPv4 可為 0
        System.arraycopy(dns, 0, p, 28, dns.size)
        return p
    }

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len - 1) {
            sum += (((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)).toLong()
            i += 2
        }
        while ((sum shr 16) != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
