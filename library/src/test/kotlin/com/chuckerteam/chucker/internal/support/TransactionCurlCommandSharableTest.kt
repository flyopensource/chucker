// Fork: clipboard export and opt-in LAN viewer changes.
package com.chuckerteam.chucker.internal.support

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.chuckerteam.chucker.internal.data.entity.HttpHeader
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import com.google.common.truth.Truth.assertThat
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class TransactionCurlCommandSharableTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun transaction() =
        HttpTransaction().apply {
            method = "GET"
            url = "http://localhost/getUsers?page=1&size=20"
            requestBodyTruncated = false
        }

    private fun arguments(
        command: String,
        shell: String,
    ): List<String> {
        val script = "curl() { printf '%s\\0' \"\$@\"; }; $command"
        val process = ProcessBuilder(shell, "-c", script).start()
        val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
        val error = process.errorStream.bufferedReader().readText()
        assertThat(process.waitFor()).isEqualTo(0)
        assertThat(error).isEmpty()
        return output.split('\u0000').dropLast(1)
    }

    @Test
    fun `original share and web use the same quoted command`() {
        val transaction = transaction()
        val shared = TransactionCurlCommandSharable(transaction).toSharableUtf8Content(context)
        val record =
            JSONObject(captureRecords(context, 1L to listOf(transaction)))
                .getJSONArray("records")
                .getJSONObject(0)
        assertThat(shared).isEqualTo(transaction.toCurlCommand(context))
        assertThat(record.getString("curl")).isEqualTo(shared)
        for (shell in listOf("bash", "zsh")) {
            assertThat(arguments(shared, shell).last()).isEqualTo(transaction.url)
        }
    }

    @Test
    fun `shell keeps headers and raw body literal including substitutions and leading at sign`() {
        val transaction =
            transaction().apply {
                method = "POST"
                requestContentType = "application/json"
                requestBody = "@It's \\ café\n\$HOME `id` \$(printf bad)"
                setRequestHeaders(listOf(HttpHeader("X-Note", "It's \$HOME `id` C:\\tmp")))
            }
        val command = TransactionCurlCommandSharable(transaction).toSharableUtf8Content(context)
        for (shell in listOf("bash", "zsh")) {
            val args = arguments(command, shell)
            assertThat(args[args.indexOf("--data-raw") + 1]).isEqualTo(transaction.requestBody)
            assertThat(args).contains("X-Note: It's \$HOME `id` C:\\tmp")
            assertThat(args).contains("Content-Type: application/json")
        }
    }

    @Test
    fun `URL quotes and encoded characters remain a single parameter`() {
        val transaction = transaction().apply { url = "http://localhost/a b?q=it's&x=%26&y=\$HOME" }
        val command = transaction.toCurlCommand(context)!!
        for (shell in listOf("bash", "zsh")) {
            assertThat(arguments(command, shell).last()).isEqualTo("http://localhost/a%20b?q=it%27s&x=%26&y=\$HOME")
        }
    }

    @Test
    fun `framing is recalculated and compression option matches accept encoding`() {
        val transaction =
            transaction().apply {
                setRequestHeaders(
                    listOf(
                        HttpHeader("Content-Length", "123"),
                        HttpHeader("Transfer-Encoding", "chunked"),
                        HttpHeader("Accept-Encoding", "gzip, br"),
                        HttpHeader("Content-Type", "text/plain"),
                    ),
                )
                requestContentType = "application/json"
                requestBody = ""
            }
        val args = arguments(transaction.toCurlCommand(context)!!, "bash")
        assertThat(args).doesNotContain("Content-Length: 123")
        assertThat(args).doesNotContain("Transfer-Encoding: chunked")
        assertThat(args).doesNotContain("Content-Type: application/json")
        assertThat(args).contains("--compressed")
        assertThat(args[args.indexOf("--data-raw") + 1]).isEmpty()
    }

    @Test
    fun `omitted truncated legacy and compressed request bodies cannot be exported`() {
        val cases =
            listOf(
                transaction().apply {
                    requestBodyTruncated = true
                    requestBody = "partial"
                },
                transaction().apply {
                    requestPayloadSize = -1
                    requestBodyTruncated = null
                },
                transaction().apply {
                    requestPayloadSize = 20
                    requestBody = null
                },
                transaction().apply {
                    requestBody = "old"
                    requestBodyTruncated = null
                },
                transaction().apply { isRequestBodyEncoded = true },
                transaction().apply { setRequestHeaders(listOf(HttpHeader("Content-Encoding", "gzip"))) },
                transaction().apply { requestBody = "a\u0000b" },
            )
        for (transaction in cases) {
            assertThat(transaction.toCurlCommand(context)).isNull()
            assertThat(transaction.curlUnavailableReason(context)).isNotEmpty()
            assertThat(transaction.toResponseText(context)).isNotEmpty()
        }
    }

    @Test
    fun `curl shared from a JSON request sends the actual body and content type`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(422).setBody("validation result"))
            val transaction =
                transaction().apply {
                    url = server.url("/submit?page=1&size=20").toString()
                    method = "POST"
                    requestContentType = "application/json"
                    requestBody = "{\"message\":\"hello\"}"
                }
            val command = TransactionCurlCommandSharable(transaction).toSharableUtf8Content(context)
            val process = ProcessBuilder("bash", "-c", command).start()
            assertThat(process.inputStream.bufferedReader().readText()).isEqualTo("validation result")
            assertThat(process.waitFor()).isEqualTo(0)
            val received = server.takeRequest()
            assertThat(received.method).isEqualTo("POST")
            assertThat(received.path).isEqualTo("/submit?page=1&size=20")
            assertThat(received.getHeader("Content-Type")).isEqualTo("application/json")
            assertThat(received.body.readUtf8()).isEqualTo(transaction.requestBody)
        }
    }
}
