package com.h4ckm310n.s5w2c

import java.net.ConnectException
import java.net.InetAddress
import java.net.SocketException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class UdpForwardingTest {
    private val ipv6 = InetAddress.getByName("2001:db8::1")
    private val ipv4 = InetAddress.getByName("192.0.2.1")

    @Test
    fun unreachableIpv6FallsBackToIpv4() {
        val attempts = mutableListOf<InetAddress>()
        val result = sendUdpWithFallback(arrayOf(ipv6, ipv4)) {
            attempts.add(it)
            if (it == ipv6) throw ConnectException("ENETUNREACH")
            it
        }
        assertEquals(listOf(ipv6, ipv4), attempts)
        assertEquals(ipv4, result)
    }

    @Test
    fun successfulIpv6SendsOnlyOnce() {
        val attempts = mutableListOf<InetAddress>()
        sendUdpWithFallback(arrayOf(ipv6, ipv4)) { attempts.add(it) }
        assertEquals(listOf(ipv6), attempts)
    }

    @Test
    fun allAddressesFailWithLastError() {
        val error = SocketException("send failed")
        val thrown = assertThrows(SocketException::class.java) {
            sendUdpWithFallback<Unit>(arrayOf(ipv6, ipv4)) {
                if (it == ipv6) throw ConnectException()
                throw error
            }
        }
        assertSame(error, thrown)
    }
}
