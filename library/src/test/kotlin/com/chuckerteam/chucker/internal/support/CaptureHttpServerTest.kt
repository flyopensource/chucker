package com.chuckerteam.chucker.internal.support

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL

@RunWith(RobolectricTestRunner::class)
internal class CaptureHttpServerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var server: CaptureHttpServer? = null

    @After fun close() {
        server?.stop()
    }

    private fun connection(path: String): HttpURLConnection =
        URL("http://127.0.0.1:${server!!.listeningPort}$path").openConnection() as HttpURLConnection

    private fun start(records: () -> String) {
        server = CaptureHttpServer("<html>capture</html>", records, 0).also { it.start() }
    }

    private fun rawRequest(headers: String): String =
        Socket("127.0.0.1", server!!.listeningPort).use { socket ->
            socket.soTimeout = 3000
            val request = "GET /api/records HTTP/1.1\r\n$headers\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(request.toByteArray())
            socket.getInputStream().bufferedReader().readLine()
        }

    @Test
    fun `serves live snapshot with stable IDs and the shared exporters`() {
        val transaction =
            HttpTransaction().apply {
                id = 42
                method = "GET"
                url = "http://example.test/?a=1&b=2"
                requestBodyTruncated = false
                responseCode = 422
                responseBody = "failure"
                responseBodyTruncated = false
            }
        start { captureRecords(context, 1L to listOf(transaction)) }
        val page = connection("/")
        assertThat(page.inputStream.bufferedReader().readText()).contains("capture")
        assertThat(page.getHeaderField("Cache-Control")).isEqualTo("no-store")
        val json = JSONObject(connection("/api/records").inputStream.bufferedReader().readText())
        val record = json.getJSONArray("records").getJSONObject(0)
        assertThat(record.getString("id")).isEqualTo("42")
        assertThat(record.getString("curl")).isEqualTo(transaction.toCurlCommand(context))
        assertThat(record.getString("response")).isEqualTo(transaction.toResponseText(context))
        transaction.requestBodyTruncated = true
        val changed =
            JSONObject(connection("/api/records").inputStream.bufferedReader().readText())
                .getJSONArray("records")
                .getJSONObject(0)
        assertThat(changed.isNull("curl")).isTrue()
        assertThat(changed.getString("curlError")).isNotEmpty()
        assertThat(changed.getString("response")).contains("failure")
    }

    @Test
    fun `empty records errors unknown paths and writes have defined responses`() {
        var fail = false
        start { if (fail) error("private details") else captureRecords(context, 0L to emptyList()) }
        assertThat(JSONObject(connection("/api/records").inputStream.bufferedReader().readText()).getLong("total"))
            .isEqualTo(0)
        assertThat(connection("/missing").responseCode).isEqualTo(404)
        assertThat(connection("/api/records").apply { requestMethod = "POST" }.responseCode).isEqualTo(405)
        fail = true
        val connection = connection("/api/records")
        assertThat(connection.responseCode).isEqualTo(500)
        assertThat(connection.errorStream.bufferedReader().readText()).doesNotContain("private details")
    }

    @Test
    fun `rejects foreign origins and rebinding hosts`() {
        start { "{}" }
        val host = "127.0.0.1:${server!!.listeningPort}"
        assertThat(rawRequest("Host: $host\r\nOrigin: https://example.test")).contains("403")
        assertThat(rawRequest("Host: attacker.test:${server!!.listeningPort}")).contains("403")
        assertThat(rawRequest("Host: $host\r\nOrigin: http://$host")).contains("200")
    }

    @Test
    fun `stopping releases the socket`() {
        start { "{}" }
        val port = server!!.listeningPort
        server!!.stop()
        CaptureHttpServer("page", { "{}" }, port).also {
            server = it
            it.start()
        }
        assertThat(connection("/").responseCode).isEqualTo(200)
    }
}
