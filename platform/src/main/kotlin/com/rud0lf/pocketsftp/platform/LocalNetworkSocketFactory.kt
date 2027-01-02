package com.rud0lf.pocketsftp.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * Provides sockets bound to an active Wi-Fi or Ethernet [Network] even when that network
 * has no internet access (F003-A4). Falls back to default routing for VPNs or other transports.
 */
class LocalNetworkSocketFactory(
    context: Context,
) : SocketFactory() {
    private val cm = context.getSystemService(ConnectivityManager::class.java)

    private fun preferredNetwork(): Network? {
        val networks = cm?.allNetworks ?: return null
        // Prefer VPN if user connects remotely (e.g. Tailscale/WireGuard), else Wi-Fi/Ethernet.
        return networks.firstOrNull { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@firstOrNull false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } ?: networks.firstOrNull { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@firstOrNull false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }
    }

    private fun tune(socket: Socket): Socket {
        runCatching { socket.tcpNoDelay = true }
        runCatching { socket.sendBufferSize = SOCKET_BUFFER_BYTES }
        runCatching { socket.receiveBufferSize = SOCKET_BUFFER_BYTES }
        return socket
    }

    override fun createSocket(): Socket =
        tune(preferredNetwork()?.socketFactory?.createSocket() ?: getDefault().createSocket())

    override fun createSocket(host: String, port: Int): Socket =
        tune(
            preferredNetwork()?.socketFactory?.createSocket(host, port)
                ?: getDefault().createSocket(host, port)
        )

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        tune(
            preferredNetwork()?.socketFactory?.createSocket(host, port, localHost, localPort)
                ?: getDefault().createSocket(host, port, localHost, localPort)
        )

    override fun createSocket(host: InetAddress, port: Int): Socket =
        tune(
            preferredNetwork()?.socketFactory?.createSocket(host, port)
                ?: getDefault().createSocket(host, port)
        )

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        tune(
            preferredNetwork()?.socketFactory?.createSocket(address, port, localAddress, localPort)
                ?: getDefault().createSocket(address, port, localAddress, localPort)
        )

    private companion object {
        const val SOCKET_BUFFER_BYTES = 1 * 1024 * 1024
    }
}
