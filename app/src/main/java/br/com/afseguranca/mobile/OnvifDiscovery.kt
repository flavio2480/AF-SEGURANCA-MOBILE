package br.com.afseguranca.mobile

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.URI
import java.util.UUID
import java.util.concurrent.Executors

data class OnvifDevice(val name: String, val host: String, val xaddr: String)

object OnvifDiscovery {
    private val executor = Executors.newSingleThreadExecutor()

    fun discover(context: Context, callback: (List<OnvifDevice>, String?) -> Unit) {
        executor.execute {
            val found = linkedMapOf<String, OnvifDevice>()
            var error: String? = null
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val lock = wifi.createMulticastLock("af_onvif_discovery")
            var socket: DatagramSocket? = null
            try {
                lock.setReferenceCounted(false)
                lock.acquire()
                val sock = DatagramSocket()
                socket = sock
                sock.soTimeout = 350
                sock.broadcast = true
                val probe = """<?xml version="1.0" encoding="UTF-8"?>
<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope" xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery" xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
<e:Header><w:MessageID>urn:uuid:${UUID.randomUUID()}</w:MessageID><w:To>urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To><w:Action>http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action></e:Header>
<e:Body><d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe></e:Body></e:Envelope>"""
                val bytes = probe.toByteArray(Charsets.UTF_8)
                val target = InetAddress.getByName("239.255.255.250")
                val packet = DatagramPacket(bytes, bytes.size, target, 3702)
                repeat(3) { sock.send(packet); Thread.sleep(180) }
                val deadline = System.currentTimeMillis() + 5500
                val buffer = ByteArray(8192)
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val response = DatagramPacket(buffer, buffer.size)
                        sock.receive(response)
                        val xml = String(response.data, response.offset, response.length, Charsets.UTF_8)
                        val xaddr = Regex("<(?:\\w+:)?XAddrs[^>]*>(.*?)</(?:\\w+:)?XAddrs>", RegexOption.IGNORE_CASE)
                            .find(xml)?.groupValues?.get(1)?.trim()?.split(Regex("\\s+"))?.firstOrNull()
                        val scope = Regex("<(?:\\w+:)?Scopes[^>]*>(.*?)</(?:\\w+:)?Scopes>", RegexOption.IGNORE_CASE)
                            .find(xml)?.groupValues?.get(1).orEmpty()
                        if (!xaddr.isNullOrBlank()) {
                            val host = runCatching { URI(xaddr).host }.getOrNull() ?: response.address.hostAddress
                            val friendly = Regex("(?:name|hardware)/([^/\\s]+)", RegexOption.IGNORE_CASE)
                                .find(scope)?.groupValues?.get(1)?.replace("%20", " ")
                            found[host] = OnvifDevice(friendly ?: "Dispositivo ONVIF", host, xaddr)
                        }
                    } catch (_: java.net.SocketTimeoutException) {
                        // Continue collecting until the discovery window closes.
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Falha ao buscar dispositivos ONVIF."
            } finally {
                socket?.close()
                if (lock.isHeld) lock.release()
            }
            android.os.Handler(context.mainLooper).post { callback(found.values.toList(), error) }
        }
    }
}
