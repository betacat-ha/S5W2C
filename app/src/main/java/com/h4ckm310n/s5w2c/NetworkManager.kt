package com.h4ckm310n.s5w2c

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address

private val wifiRequest = NetworkRequest.Builder()
    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
    .build()

internal fun Context.observeWifiIpv4Addresses(): Flow<List<String>> = callbackFlow {
    val manager = getSystemService(ConnectivityManager::class.java)
    val addressesByNetwork = mutableMapOf<Network, List<String>>()
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            addressesByNetwork[network] = properties.linkAddresses
                .map { it.address }
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
            trySend(addressesByNetwork.values.flatten().distinct().sorted())
        }

        override fun onLost(network: Network) {
            addressesByNetwork.remove(network)
            trySend(addressesByNetwork.values.flatten().distinct().sorted())
        }
    }
    manager.registerNetworkCallback(wifiRequest, callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}

class NetworkManager(private val context: Context) {
    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    private val callbacks = mutableListOf<ConnectivityManager.NetworkCallback>()
    private val networkLock = Object()
    private var wifiNetwork: Network? = null
    private var closed = false

    @Volatile
    var cellularNetwork: Network? = null
        private set

    fun initNetwork() {
        val cellularRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val cellularCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                synchronized(networkLock) {
                    if (closed) return
                    cellularNetwork = network
                    networkLock.notifyAll()
                }
                Logger.log(context.appString(R.string.proxy_log_cellular_available))
            }

            override fun onLost(network: Network) {
                synchronized(networkLock) {
                    if (cellularNetwork == network) cellularNetwork = null
                }
                Logger.err(context.appString(R.string.proxy_log_cellular_lost))
            }
        }
        connectivityManager.requestNetwork(cellularRequest, cellularCallback)
        callbacks.add(cellularCallback)

        val wifiCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                synchronized(networkLock) {
                    if (closed) return
                    wifiNetwork = network
                    networkLock.notifyAll()
                }
                Logger.log(context.appString(R.string.proxy_log_wifi_available))
            }

            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                properties.linkAddresses.forEach {
                    Logger.log(context.appString(R.string.proxy_log_wifi_address, it.address.hostAddress))
                }
            }

            override fun onLost(network: Network) {
                synchronized(networkLock) {
                    if (wifiNetwork == network) wifiNetwork = null
                }
                Logger.err(context.appString(R.string.proxy_log_wifi_lost))
            }
        }
        connectivityManager.registerNetworkCallback(wifiRequest, wifiCallback)
        callbacks.add(wifiCallback)
    }

    fun awaitNetworks(): Boolean = synchronized(networkLock) {
        while (!closed && (wifiNetwork == null || cellularNetwork == null)) networkLock.wait()
        !closed
    }

    fun close() {
        synchronized(networkLock) {
            closed = true
            cellularNetwork = null
            wifiNetwork = null
            networkLock.notifyAll()
        }
        callbacks.forEach {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (e: IllegalArgumentException) {
                Logger.err(context.appString(R.string.proxy_log_callback_unregistered))
            }
        }
        callbacks.clear()
    }
}
