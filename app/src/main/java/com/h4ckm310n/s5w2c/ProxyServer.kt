package com.h4ckm310n.s5w2c

import android.content.Context
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

internal class ProxyServer(
    private val context: Context,
    private val networkManager: NetworkManager,
    private val traffic: ProxyTrafficCounter,
    private val onFailure: (Exception) -> Unit
) {
    private val listenPort = (ConfigManager.getConfig("port") as String).toInt()
    private val bufferSize = (ConfigManager.getConfig("forward_buff_size") as String).toInt() * 1024
    private val forwardTimeout = (ConfigManager.getConfig("timeout") as String).toInt() * 1000
    private val commands = mapOf(0x01 to "CONNECT", 0x02 to "BIND", 0x03 to "UDP")
    private val addressTypes = mapOf(0x01 to "IPV4", 0x03 to "DOMAIN", 0x04 to "IPV6")
    private val sockets = mutableSetOf<Closeable>()

    @Volatile
    private var stopped = false

    init {
        require(listenPort in 1..65535) { "Invalid proxy port: $listenPort" }
        require(bufferSize > 0) { "Buffer size must be positive" }
    }

    @Synchronized
    fun startServer() {
        if (stopped) return
        try {
            val tcp = ServerSocket().also { sockets.add(it) }
            tcp.reuseAddress = true
            tcp.bind(InetSocketAddress(listenPort))
            val udp = DatagramSocket(null).also { sockets.add(it) }
            udp.bind(InetSocketAddress(listenPort))
            networkManager.initNetwork()
            thread(name = "S5W2C TCP") { listen(tcp) }
            thread(name = "S5W2C UDP") { listenUDP(udp) }
        } catch (e: Exception) {
            stopServer()
            throw e
        }
    }

    @Synchronized
    fun stopServer() {
        if (stopped) return
        stopped = true
        sockets.forEach { socket -> runCatching { socket.close() } }
        sockets.clear()
        networkManager.close()
    }

    @Synchronized
    private fun track(socket: Closeable): Boolean {
        if (stopped) {
            socket.close()
            return false
        }
        sockets.add(socket)
        return true
    }

    @Synchronized
    private fun forget(socket: Closeable) {
        sockets.remove(socket)
    }

    private fun listen(server: ServerSocket) {
        try {
            while (networkManager.awaitNetworks()) {
                val client = server.accept()
                if (!track(client)) break
                thread { handleClient(client) }
            }
        } catch (e: Exception) {
            if (!stopped) onFailure(e)
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.use {
                Logger.log(context.appString(R.string.proxy_log_client, it.inetAddress.hostAddress, it.port))
                if (handshake(it)) {
                    traffic.withClient(it.inetAddress) { handleRequest(it) }
                }
            }
            Logger.log(context.appString(R.string.proxy_log_client_closed))
        } catch (e: Exception) {
            if (!stopped) {
                Logger.err(context.appString(R.string.proxy_log_client_closed_unexpectedly, e.stackTraceToString()))
            }
        } finally {
            forget(client)
        }
    }

    private fun listenUDP(udpServer: DatagramSocket) {
        fun handleUDPRequest(client: DatagramPacket) {
            try {
                var addr = ""
                val buff = client.data
                if (buff[2] != 0x00.toByte()) {
                    Logger.err(context.appString(R.string.proxy_log_udp_fragmentation_unsupported))
                    return
                }

                var offset = 0
                when (addressTypes[buff[3].toInt()]) {
                    "DOMAIN" -> {
                        val ndomain = buff[4].toInt()
                        addr = String(buff.copyOfRange(5, 5 + ndomain))
                        offset = 5 + ndomain
                    }

                    "IPV4" -> {
                        val ipIntArray = IntArray(4)
                        for (i in 4..7) {
                            ipIntArray[i - 4] = buff[i].toInt() and 0xff
                        }
                        addr = ipIntArray.joinToString(".")
                        offset = 8
                    }

                    "IPV6" -> {
                        Logger.err(context.appString(R.string.proxy_log_ipv6_unsupported))
                    }
                }

                if (addr == "" || offset == 0) {
                    return
                }
                val port =
                    ((buff[offset].toInt() and 0xff) shl 8) or (buff[offset + 1].toInt() and 0xff)

                offset += 2
                val data = buff.copyOfRange(offset, client.length)

                val network = networkManager.cellularNetwork ?: return
                val addresses = network.getAllByName(addr)
                val target = sendUdpWithFallback(addresses) { address ->
                    val socket = DatagramSocket()
                    if (!track(socket)) return
                    try {
                        network.bindSocket(socket)
                        socket.connect(InetSocketAddress(address, port))
                        socket.send(DatagramPacket(data, data.size, address, port))
                        socket
                    } catch (e: Exception) {
                        socket.close()
                        forget(socket)
                        throw e
                    }
                }
                try {
                    target.use {
                        traffic.recordUpload(data.size)
                        val responseHeader = buff.copyOfRange(0, offset)
                        val packet = DatagramPacket(buff, bufferSize)
                        it.receive(packet)
                        client.data = responseHeader + buff.copyOfRange(0, packet.length)
                        udpServer.send(client)
                        traffic.recordDownload(packet.length)
                    }
                } finally {
                    forget(target)
                }
            } catch (e: Exception) {
                if (!stopped) {
                    Logger.err(context.appString(R.string.proxy_log_udp_forward_failed, e.stackTraceToString()))
                }
            }
        }

        try {
            while (networkManager.awaitNetworks()) {
                val buff = ByteArray(bufferSize)
                val client = DatagramPacket(buff, buff.size)
                udpServer.receive(client)
                thread { handleUDPRequest(client) }
            }
        } catch (e: Exception) {
            if (!stopped) onFailure(e)
        }
    }

    private fun handshake(client: Socket): Boolean {
        val inputStream = client.getInputStream()
        val outputStream = client.getOutputStream()
        val buff = ByteArray(255)
        inputStream.read(buff, 0, 2)
        val version = buff[0]
        val nmethod = buff[1]
        if (version != 0x05.toByte() || nmethod < 1.toByte()) {
            Logger.err(context.appString(R.string.proxy_log_handshake_invalid, version.toInt(), nmethod.toInt()))
            outputStream.write(byteArrayOf(0x05.toByte(), 0xff.toByte()))
            outputStream.flush()
            return false
        }
        inputStream.read(buff, 0, nmethod.toInt())

        outputStream.write(byteArrayOf(0x05.toByte(), 0x00.toByte()))
        outputStream.flush()
        Logger.log(context.appString(R.string.proxy_log_handshake_succeeded))
        return true
    }

    private fun handleRequest(client: Socket) {
        val inputStream = client.getInputStream()

        val buff = ByteArray(255)
        inputStream.read(buff, 0, 4)
        val cmd = buff[1]
        val type = buff[3]
        var addr = ""
        when (addressTypes[type.toInt()]) {
            "DOMAIN" -> {
                inputStream.read(buff, 0, 1)
                val ndomain = buff[0].toInt()
                inputStream.read(buff, 0, ndomain)
                addr = String(buff.copyOfRange(0, ndomain))
            }
            "IPV4" -> {
                inputStream.read(buff, 0, 4)
                val ipIntArray = IntArray(4)
                for (i in 0..3) {
                    ipIntArray[i] = buff[i].toInt() and 0xff
                }
                addr = ipIntArray.joinToString(".")
            }
            "IPV6" -> {
                inputStream.read(buff, 0, 16)
                Logger.err(context.appString(R.string.proxy_log_ipv6_unsupported))
            }
        }
        if (addr == "")
            return

        inputStream.read(buff, 0, 2)
        val port = ((buff[0].toInt() and 0xff) shl 8) or (buff[1].toInt() and 0xff)

        when (commands[cmd.toInt()]) {
            "CONNECT" -> {
                handleConnect(client, addr, port)
            }
            "BIND" -> {
                Logger.err(context.appString(R.string.proxy_log_bind_unsupported))
            }
            "UDP" -> {
                handleUDPAssociate(client, addr, port)
            }
        }
    }

    private fun handleConnect(client: Socket, addr: String, port: Int) {
        fun sendConnectResponse(rep: Byte) {
            val outputStream = client.getOutputStream()
            val addrBytes = client.localAddress.address
            val portBytes = byteArrayOf((listenPort shr 8).toByte(), listenPort.toByte())
            outputStream.write(byteArrayOf(0x05.toByte(), rep, 0x00.toByte(), 0x01.toByte()) + addrBytes + portBytes)
            outputStream.flush()
        }

        fun forward(inputStream: InputStream, outputStream: OutputStream, onForwarded: (Int) -> Unit) {
            var t = System.currentTimeMillis()
            var n: Int
            val buff = ByteArray(bufferSize)
            while (true) {
                try {
                    n = inputStream.read(buff)
                    if (n <= 0) {
                        // Timeout
                        if (System.currentTimeMillis() - t > forwardTimeout)
                            break
                        Thread.sleep(1000)
                        continue
                    }
                    outputStream.write(buff, 0, n)
                    outputStream.flush()
                    onForwarded(n)
                    t = System.currentTimeMillis()
                } catch (e: Exception) {
                    break
                }
            }
        }

        Logger.log(context.appString(R.string.proxy_log_target, addr, port))
        // Connect to target
        val network = networkManager.cellularNetwork ?: run {
            sendConnectResponse(0x01.toByte())
            return
        }
        val target = try {
            network.socketFactory.createSocket(addr, port)
        } catch (e: Exception) {
            sendConnectResponse(0x01.toByte())
            Logger.err(context.appString(R.string.proxy_log_target_connect_failed, e.stackTraceToString()))
            return
        }
        if (!track(target)) return
        try {
            sendConnectResponse(0x00.toByte())
            val clientInputStream = client.getInputStream()
            val clientOutputStream = client.getOutputStream()
            val targetInputStream = target.getInputStream()
            val targetOutputStream = target.getOutputStream()

            val job = thread { forward(clientInputStream, targetOutputStream, traffic::recordUpload) }
            forward(targetInputStream, clientOutputStream, traffic::recordDownload)
            job.join()

        } catch (e: Exception) {
            if (!stopped) {
                Logger.err(context.appString(R.string.proxy_log_forward_failed, e.stackTraceToString()))
            }
        } finally {
            forget(target)
            target.close()
            Logger.log(context.appString(R.string.proxy_log_target_closed, addr))
        }
    }

    private fun handleUDPAssociate(client: Socket, addr: String, port: Int) {
        fun sendUDPResponse() {
            val outputStream = client.getOutputStream()
            val addrBytes = client.localAddress.address
            val portBytes = byteArrayOf((listenPort shr 8).toByte(), listenPort.toByte())
            outputStream.write(byteArrayOf(0x05.toByte(), 0x00.toByte(), 0x00.toByte(), 0x01.toByte()) + addrBytes + portBytes)
            outputStream.flush()
        }

        if (addr != "0.0.0.0")
            Logger.log(context.appString(R.string.proxy_log_udp_client, addr, port))
        sendUDPResponse()

        // Wait for UDP
        Thread.sleep(10000)
    }
}
