package com.rmc8.mionmobile

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo

internal class MionMdnsDiscovery(context: Context) {
    data class Server(val name: String, val url: String)

    private val nsd: NsdManager? = context.getSystemService(NsdManager::class.java)
    private val servers = linkedMapOf<String, Server>()
    private var listener: NsdManager.DiscoveryListener? = null

    fun start(onUpdate: (List<Server>) -> Unit, onError: (String) -> Unit) {
        val manager = nsd ?: return onError("NSD unavailable")
        if (listener != null) return
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                manager.resolveService(
                    serviceInfo,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(service: NsdServiceInfo, errorCode: Int) = Unit

                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val host = resolved.host?.hostAddress ?: return
                            val hostPart = if (host.contains(':')) "[$host]" else host
                            val url = "http://$hostPart:${resolved.port}"
                            servers[resolved.serviceName] = Server(resolved.serviceName, url)
                            onUpdate(servers.values.toList())
                        }
                    },
                )
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                servers.remove(serviceInfo.serviceName)
                onUpdate(servers.values.toList())
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                listener = null
                onError("NSD error $errorCode")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                listener = null
            }
        }
        listener = discovery
        runCatching {
            manager.discoverServices("_mion._tcp.", NsdManager.PROTOCOL_DNS_SD, discovery)
        }.onFailure { err ->
            listener = null
            onError(err.message ?: "Discovery failed")
        }
    }

    fun stop() {
        val current = listener ?: return
        listener = null
        servers.clear()
        runCatching { nsd?.stopServiceDiscovery(current) }
    }
}
