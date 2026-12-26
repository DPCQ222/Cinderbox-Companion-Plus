/*
 * Adapted from JavaSteam's WebSocketConnection.
 *
 * MIT License
 *
 * Copyright (c) 2018 Long Tran
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.sdvsync.steam.transport

import `in`.dragonbra.javasteam.networking.steam3.Connection
import `in`.dragonbra.javasteam.networking.steam3.NetMsgEventArgs
import `in`.dragonbra.javasteam.networking.steam3.ProtocolTypes
import `in`.dragonbra.javasteam.util.log.LogManager
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString

/**
 * OkHttp-backed Steam CM WebSocket transport.
 *
 * Uses OkHttp so connections automatically honor Android system HTTP/SOCKS proxies and VPNs,
 * and relies on WebSocket ping/pong frames for liveness during Steam Guard approval waits.
 */
internal class StableWebSocketConnection : Connection() {
    companion object {
        private val logger = LogManager.getLogger<StableWebSocketConnection>()
        private const val PING_INTERVAL_SECONDS = 5L
        private const val NORMAL_CLOSURE_STATUS = 1000
        private val UNSPECIFIED_ADDRESS = InetAddress.getByAddress(byteArrayOf(0, 0, 0, 0))

        // Shared base client avoids creating/leaking thread pools per reconnect attempt.
        private val sharedBaseClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .retryOnConnectionFailure(true)
                .build()
        }
    }

    private val lifecycleLock = Any()
    private var lifecycleGeneration = 0L
    private var disconnecting = false

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var endpoint: InetSocketAddress? = null

    override fun connect(endPoint: InetSocketAddress, timeout: Int) {
        val generation = synchronized(lifecycleLock) {
            disconnecting = false
            ++lifecycleGeneration
        }

        endpoint = endPoint
        val url = "https://${endPoint.hostName}:${endPoint.port}/cmsocket/"
        val proxySummary = describeSystemProxy(url)
        logger.debug("Trying OkHttp WebSocket connection to ${endPoint.hostName}:${endPoint.port} ($proxySummary)")

        val client = sharedBaseClient.newBuilder()
            .connectTimeout(timeout.toLong().coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            .readTimeout(0L, TimeUnit.MILLISECONDS)
            .writeTimeout(15L, TimeUnit.SECONDS)
            .pingInterval(PING_INTERVAL_SECONDS, TimeUnit.SECONDS)
            .build()

        val request = Request.Builder()
            .url(url)
            .build()

        val ws = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val accepted = synchronized(lifecycleLock) {
                        val current = this@StableWebSocketConnection.webSocket
                        val staleSocket = current != null && current !== webSocket
                        if (disconnecting || lifecycleGeneration != generation || staleSocket) {
                            false
                        } else {
                            this@StableWebSocketConnection.webSocket = webSocket
                            true
                        }
                    }
                    if (!accepted) {
                        webSocket.close(NORMAL_CLOSURE_STATUS, "Stale connection")
                        return
                    }
                    logger.debug("OkHttp WebSocket connected to ${endPoint.hostName}:${endPoint.port}")
                    onConnected()
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (!isCurrentGeneration(generation)) return
                    onNetMsgReceived(NetMsgEventArgs(bytes.toByteArray(), currentEndPoint))
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    logger.debug("Received WebSocket text frame (${text.length} chars)")
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    logger.debug("OkHttp WebSocket closing ($code): $reason")
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    logger.debug("OkHttp WebSocket closed ($code): $reason")
                    disconnectInternal(userInitiated = false, expectedGeneration = generation)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val httpInfo = response?.let { " [HTTP ${it.code} ${it.message}]" }.orEmpty()
                    logger.error("OkHttp WebSocket connection failed$httpInfo: ${t.message}", t)
                    disconnectInternal(userInitiated = false, expectedGeneration = generation)
                }
            }
        )

        val published = synchronized(lifecycleLock) {
            if (disconnecting || lifecycleGeneration != generation) {
                false
            } else {
                webSocket = ws
                true
            }
        }
        if (!published) {
            ws.cancel()
        }
    }

    override fun disconnect(userInitiated: Boolean) {
        disconnectInternal(userInitiated)
    }

    private fun disconnectInternal(userInitiated: Boolean, expectedGeneration: Long? = null) {
        val ws = synchronized(lifecycleLock) {
            if ((expectedGeneration != null && expectedGeneration != lifecycleGeneration) || disconnecting) {
                return
            }

            disconnecting = true
            lifecycleGeneration++
            webSocket.also { webSocket = null }
        }

        if (ws != null) {
            try {
                if (userInitiated) {
                    ws.close(NORMAL_CLOSURE_STATUS, "Disconnected")
                } else {
                    ws.cancel()
                }
            } catch (e: Exception) {
                logger.debug("Error closing OkHttp WebSocket: ${e.message}")
            }
        }

        onDisconnected(userInitiated)
    }

    override fun send(data: ByteArray) {
        val currentSocket = synchronized(lifecycleLock) {
            webSocket.takeUnless { disconnecting }
        } ?: return

        try {
            if (!currentSocket.send(data.toByteString())) {
                logger.error("OkHttp WebSocket send returned false")
                disconnectInternal(userInitiated = false)
            }
        } catch (e: Exception) {
            logger.error("OkHttp WebSocket send failed", e)
            disconnectInternal(userInitiated = false)
        }
    }

    override fun getLocalIP(): InetAddress = UNSPECIFIED_ADDRESS

    override fun getCurrentEndPoint(): InetSocketAddress? = endpoint

    override fun getProtocolTypes(): ProtocolTypes = ProtocolTypes.WEB_SOCKET

    private fun isCurrentGeneration(generation: Long): Boolean = synchronized(lifecycleLock) {
        !disconnecting && lifecycleGeneration == generation
    }

    private fun describeSystemProxy(url: String): String = try {
        val proxies = ProxySelector.getDefault()?.select(URI.create(url)).orEmpty()
        val first = proxies.firstOrNull { it.type() != Proxy.Type.DIRECT }
        if (first == null) {
            "proxy=DIRECT"
        } else {
            val addr = first.address() as? InetSocketAddress
            val hostPort = addr?.let { "${it.hostString}:${it.port}" } ?: "configured"
            "proxy=${first.type()}:$hostPort"
        }
    } catch (_: Exception) {
        "proxy=UNKNOWN"
    }
}
