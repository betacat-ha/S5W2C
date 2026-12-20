package com.h4ckm310n.s5w2c

import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException

// Stop at the first successful send. Retrying after receive fails could duplicate a request.
internal inline fun <T> sendUdpWithFallback(
    addresses: Array<InetAddress>,
    send: (InetAddress) -> T
): T {
    var failure: IOException? = null
    for (address in addresses) {
        try {
            return send(address)
        } catch (e: IOException) {
            failure = e
        }
    }
    throw failure ?: UnknownHostException()
}
