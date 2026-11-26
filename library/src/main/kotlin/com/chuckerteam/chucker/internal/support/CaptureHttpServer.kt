// Fork: LAN-only viewer backed by the existing Chucker repository.
package com.chuckerteam.chucker.internal.support

import android.content.Context
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URI

internal fun lanAddresses(): List<String> =
    runCatching {
        NetworkInterface
            .getNetworkInterfaces()
            .toList()
            .filter { it.isUp }
            .flatMap { network ->
                network.inetAddresses
                    .toList()
                    .filterIsInstance<Inet4Address>()
                    .filter { it.isSiteLocalAddress && !it.isLoopbackAddress }
                    .map { it.hostAddress!! }
            }.distinct()
    }.getOrDefault(emptyList())

internal class CaptureHttpServer(
    private val page: String,
    private val records: () -> String,
    port: Int = PORT,
) : NanoHTTPD("0.0.0.0", port) {
    override fun serve(session: IHTTPSession): Response {
        // Do not expose capture data through public peers, foreign Origins or DNS rebinding.
        val peer = InetAddress.getByName(session.remoteIpAddress)
        val host = runCatching { URI("http://${session.headers["host"]}") }.getOrNull()
        val origin = session.headers["origin"]
        val allowedHosts = lanAddresses() + listOf("127.0.0.1", "localhost")
        val localPeer = peer.isSiteLocalAddress || peer.isLoopbackAddress
        val allowedOrigin = origin == null || origin == "http://${session.headers["host"]}"
        if (!localPeer ||
            host?.host !in allowedHosts ||
            host?.port != listeningPort ||
            !allowedOrigin
        ) {
            return reply(Response.Status.FORBIDDEN, "text/plain", "Forbidden")
        }

        if (session.method != Method.GET) {
            return reply(Response.Status.METHOD_NOT_ALLOWED, "text/plain", "GET only").apply {
                addHeader("Allow", "GET")
            }
        }
        return when (session.uri) {
            "/" -> reply(Response.Status.OK, "text/html; charset=utf-8", page)
            "/api/records" ->
                try {
                    reply(Response.Status.OK, "application/json; charset=utf-8", records())
                } catch (_: Exception) {
                    reply(Response.Status.INTERNAL_ERROR, "application/json", "{\"error\":\"抓包记录读取失败，请重试\"}")
                }
            else -> reply(Response.Status.NOT_FOUND, "text/plain", "Not found")
        }
    }

    private fun reply(
        status: Response.Status,
        type: String,
        text: String,
    ): Response =
        newFixedLengthResponse(status, type, text).apply {
            addHeader("Cache-Control", "no-store")
            addHeader("X-Content-Type-Options", "nosniff")
            addHeader(
                "Content-Security-Policy",
                "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; " +
                    "frame-ancestors 'none'; base-uri 'none'; form-action 'none'",
            )
        }

    companion object {
        const val PORT = 8081
    }
}

internal fun captureRecords(
    context: Context,
    snapshot: Pair<Long, List<HttpTransaction>>,
): String {
    val (total, transactions) = snapshot
    val records =
        transactions.map { transaction ->
            JSONObject()
                .put("id", transaction.id.toString())
                .put("method", transaction.method.orEmpty())
                .put("url", transaction.url.orEmpty())
                .put("status", transaction.responseCode ?: 0)
                .put("time", transaction.tookMs ?: 0)
                .put("started", transaction.requestDate?.let { java.util.Date(it).toString() }.orEmpty())
                .put("curl", transaction.toCurlCommand(context) ?: JSONObject.NULL)
                .put("curlError", transaction.curlUnavailableReason(context) ?: JSONObject.NULL)
                .put("response", transaction.toResponseText(context))
        }
    return JSONObject().put("total", total).put("records", JSONArray(records)).toString()
}
