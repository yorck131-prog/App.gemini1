package com.shaderemote.app.network

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.util.Locale

data class DiscoveredHost(
    val ip: String,
    val port: Int,
    val url: String,
    val latencyMs: Long,
    val serverBanner: String
)

object SubnetScanner {

    private val candidatePorts = listOf(8080, 8765, 9876, 5173, 3000, 8888, 17342, 43210)

    fun getLocalWifiSubnetPrefix(context: Context): String? {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val ipInt = wifiManager?.connectionInfo?.ipAddress ?: 0
            if (ipInt != 0) {
                val ip = String.format(
                    Locale.US,
                    "%d.%d.%d.%d",
                    ipInt and 0xff,
                    ipInt shr 8 and 0xff,
                    ipInt shr 16 and 0xff,
                    ipInt shr 24 and 0xff
                )
                return ip.substringBeforeLast(".")
            }
        } catch (_: Exception) {
        }

        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("192.168.") || host.startsWith("10.")) {
                            return host.substringBeforeLast(".")
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    suspend fun scanLanForShadeTube(
        context: Context,
        customPort: Int? = null,
        onProgress: (Float) -> Unit = {}
    ): List<DiscoveredHost> = withContext(Dispatchers.IO) {
        val prefix = getLocalWifiSubnetPrefix(context) ?: "192.168.1"
        val portsToProbe = buildList {
            if (customPort != null && customPort in 1..65535) add(customPort)
            addAll(candidatePorts)
        }.distinct()

        val semaphore = Semaphore(48)
        val totalTasks = 254 * portsToProbe.size
        var completed = 0

        val jobs = (1..254).flatMap { hostIdx ->
            val ip = "$prefix.$hostIdx"
            portsToProbe.map { port ->
                async {
                    semaphore.withPermit {
                        val result = probeEndpoint(ip, port)
                        completed++
                        if (completed % 25 == 0 || completed == totalTasks) {
                            onProgress(completed.toFloat() / totalTasks.toFloat())
                        }
                        result
                    }
                }
            }
        }

        jobs.awaitAll().filterNotNull().sortedBy { it.latencyMs }
    }

    suspend fun measurePingMs(targetUrl: String): Long? = withContext(Dispatchers.IO) {
        try {
            val start = System.currentTimeMillis()
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 900
                readTimeout = 900
                requestMethod = "GET"
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..499) System.currentTimeMillis() - start else null
        } catch (_: Exception) {
            null
        }
    }

    private fun probeEndpoint(ip: String, port: Int): DiscoveredHost? {
        val urlStr = "http://$ip:$port/"
        return try {
            val start = System.currentTimeMillis()
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 280
                readTimeout = 350
                requestMethod = "GET"
            }
            val code = conn.responseCode
            val bodySample = try {
                conn.inputStream.bufferedReader().use { it.readText().take(600) }
            } catch (_: Exception) {
                ""
            }
            conn.disconnect()
            val latency = System.currentTimeMillis() - start
            if (code in 200..403) {
                val isShade = bodySample.contains("shadetube", ignoreCase = true) ||
                    bodySample.contains("remote", ignoreCase = true) ||
                    bodySample.contains("queue", ignoreCase = true)
                if (isShade) {
                    DiscoveredHost(
                        ip = ip,
                        port = port,
                        url = urlStr,
                        latencyMs = latency,
                        serverBanner = "ShadeTube Remote ($ip:$port)"
                    )
                } else null
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
