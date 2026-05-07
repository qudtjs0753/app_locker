package com.kbs.applocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.kbs.applocker.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class DnsVpnService : VpnService() {

    @Volatile private var blockedDomains: Set<String> = emptySet()
    private var vpnInterface: ParcelFileDescriptor? = null
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(2, createNotification())
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        vpnInterface = Builder()
            .addAddress("10.0.0.1", 24)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("10.0.0.2")
            .setSession("AppLocker")
            .establish()

        val db = AppDatabase.getInstance(this)

        // 10초마다 차단 도메인 목록 갱신
        serviceScope.launch {
            while (true) {
                blockedDomains = db.blockedSiteDao().getAllDomains().toSet()
                delay(10000)
            }
        }

        // 패킷 처리 루프
        serviceScope.launch {
            val fd = vpnInterface?.fileDescriptor ?: return@launch
            val input = FileInputStream(fd)
            val output = FileOutputStream(fd)
            val buffer = ByteArray(32767)

            while (true) {
                val length = withContext(Dispatchers.IO) { input.read(buffer) }
                if (length <= 0) continue
                handlePacket(buffer.copyOf(length), output)
            }
        }
    }

    private suspend fun handlePacket(packet: ByteArray, output: FileOutputStream) {
        if (packet.size < 20) { output.write(packet); return }

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) { output.write(packet); return } // 17 = UDP

        val ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
        if (packet.size < ipHeaderLen + 8) { output.write(packet); return }

        val dstPort = ((packet[ipHeaderLen + 2].toInt() and 0xFF) shl 8) or
                (packet[ipHeaderLen + 3].toInt() and 0xFF)
        if (dstPort != 53) { output.write(packet); return } // DNS 포트 아니면 그대로

        val dnsData = packet.copyOfRange(ipHeaderLen + 8, packet.size)
        val domain = parseDnsDomain(dnsData)

        if (domain != null && blockedDomains.any { domain == it || domain.endsWith(".$it") }) {
            output.write(buildNxdomainResponse(packet, dnsData, ipHeaderLen))
        } else {
            try {
                val socket = DatagramSocket()
                protect(socket)
                socket.send(DatagramPacket(dnsData, dnsData.size, InetAddress.getByName("8.8.8.8"), 53))
                val buf = ByteArray(4096)
                val resp = DatagramPacket(buf, buf.size)
                socket.soTimeout = 3000
                socket.receive(resp)
                socket.close()
                output.write(buildUdpResponse(packet, buf.copyOf(resp.length), ipHeaderLen))
            } catch (e: Exception) {
                // timeout 등 실패 시 무시
            }
        }
    }

    private fun parseDnsDomain(dns: ByteArray): String? {
        return try {
            val sb = StringBuilder()
            var i = 12 // DNS 헤더 12바이트 건너뜀
            while (i < dns.size) {
                val len = dns[i].toInt() and 0xFF
                if (len == 0) break
                if (sb.isNotEmpty()) sb.append('.')
                sb.append(String(dns, i + 1, len))
                i += len + 1
            }
            if (sb.isEmpty()) null else sb.toString()
        } catch (e: Exception) { null }
    }

    private fun buildNxdomainResponse(originalPacket: ByteArray, dnsQuery: ByteArray, ipHeaderLen: Int): ByteArray {
        val dnsResponse = dnsQuery.copyOf()
        dnsResponse[2] = (dnsResponse[2].toInt() or 0x80).toByte() // QR=1 (응답)
        dnsResponse[3] = (dnsResponse[3].toInt() or 0x03).toByte() // RCODE=3 (NXDOMAIN)
        return buildUdpResponse(originalPacket, dnsResponse, ipHeaderLen)
    }

    private fun buildUdpResponse(originalPacket: ByteArray, dnsData: ByteArray, ipHeaderLen: Int): ByteArray {
        val totalLen = ipHeaderLen + 8 + dnsData.size
        val response = ByteArray(totalLen)

        // IP 헤더 복사
        System.arraycopy(originalPacket, 0, response, 0, ipHeaderLen)
        response[2] = (totalLen shr 8).toByte()
        response[3] = (totalLen and 0xFF).toByte()
        // src/dst IP 스왑
        System.arraycopy(originalPacket, 12, response, 16, 4)
        System.arraycopy(originalPacket, 16, response, 12, 4)
        // IP 체크섬 재계산
        response[10] = 0; response[11] = 0
        val checksum = calculateIpChecksum(response, ipHeaderLen)
        response[10] = (checksum shr 8).toByte()
        response[11] = (checksum and 0xFF).toByte()

        // UDP 헤더: src/dst 포트 스왑
        response[ipHeaderLen] = originalPacket[ipHeaderLen + 2]
        response[ipHeaderLen + 1] = originalPacket[ipHeaderLen + 3]
        response[ipHeaderLen + 2] = originalPacket[ipHeaderLen]
        response[ipHeaderLen + 3] = originalPacket[ipHeaderLen + 1]
        val udpLen = 8 + dnsData.size
        response[ipHeaderLen + 4] = (udpLen shr 8).toByte()
        response[ipHeaderLen + 5] = (udpLen and 0xFF).toByte()
        response[ipHeaderLen + 6] = 0
        response[ipHeaderLen + 7] = 0

        System.arraycopy(dnsData, 0, response, ipHeaderLen + 8, dnsData.size)
        return response
    }

    private fun calculateIpChecksum(header: ByteArray, length: Int): Int {
        var sum = 0
        var i = 0
        while (i < length) {
            val word = ((header[i].toInt() and 0xFF) shl 8) or (header[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv() and 0xFFFF
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        vpnInterface?.close()
    }

    private fun createNotification(): Notification {
        val channelId = "dns_vpn"
        val channel = NotificationChannel(channelId, "사이트 차단 서비스", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("AppLocker VPN 실행 중")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .build()
    }
}
