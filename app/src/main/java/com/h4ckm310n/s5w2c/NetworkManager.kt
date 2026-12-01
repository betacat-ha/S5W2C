package com.h4ckm310n.s5w2c

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest

class NetworkManager(context: Context) {
    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    private val callbacks = mutableListOf<ConnectivityManager.NetworkCallback>()
    private val networkLock = Object()
    private var wifiNetwork: Network? = null
    private var closed = false

    @Volatile
    var cellularNetwork: Network? = null
        private set

    fun initNetwork() {
        val wifiRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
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
                Logger.log("Cellular available")
            }

            override fun onLost(network: Network) {
                synchronized(networkLock) {
                    if (cellularNetwork == network) cellularNetwork = null
                }
                Logger.err("Cellular lost")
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
                Logger.log("WiFi available")
            }

            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                properties.linkAddresses.forEach { Logger.log("WiFi address: ${it.address.hostAddress}") }
            }

            override fun onLost(network: Network) {
                synchronized(networkLock) {
                    if (wifiNetwork == network) wifiNetwork = null
                }
                Logger.err("WiFi lost")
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
                Logger.err("Network callback already unregistered")
            }
        }
        callbacks.clear()
    }
}
