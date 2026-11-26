package com.chuckerteam.chucker.internal.support

import com.chuckerteam.chucker.util.ChuckerInterceptorDelegate
import com.chuckerteam.chucker.util.ClientFactory
import com.chuckerteam.chucker.util.NoLoggerRule
import com.chuckerteam.chucker.util.readByteStringBody
import com.google.common.truth.Truth.assertThat
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.BufferedSink
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import java.io.File

@ExtendWith(NoLoggerRule::class)
internal class CaptureCompletenessTest {
    @TempDir lateinit var tempDir: File

    @Test
    fun `exact limit is complete and oversized request and response are marked`() {
        for (size in listOf(16, 17)) {
            MockWebServer().use { server ->
                val interceptor =
                    ChuckerInterceptorDelegate(
                        maxContentLength = 16,
                        cacheDirectoryProvider = { tempDir },
                    )
                val client = ClientFactory.NETWORK.create(interceptor)
                val body = "x".repeat(size)
                server.enqueue(MockResponse().setBody(body))
                client
                    .newCall(
                        Request
                            .Builder()
                            .url(server.url("/"))
                            .post(body.toRequestBody())
                            .build(),
                    ).execute()
                    .readByteStringBody()
                val transaction = interceptor.expectTransaction()
                assertThat(transaction.requestBodyTruncated).isEqualTo(size > 16)
                assertThat(transaction.responseBodyTruncated).isEqualTo(size > 16)
                assertThat(transaction.requestBody!!.substringBefore("\n\n")).hasLength(16)
                assertThat(transaction.responseBody).hasLength(16)
                assertThat(server.takeRequest().body.readUtf8()).isEqualTo(body)
            }
        }
    }

    @Test
    fun `skipped one shot request is unknown even when content length is unknown`() {
        MockWebServer().use { server ->
            val interceptor = ChuckerInterceptorDelegate(cacheDirectoryProvider = { tempDir })
            server.enqueue(MockResponse())
            val body =
                object : RequestBody() {
                    override fun contentType() = null

                    override fun isOneShot() = true

                    override fun writeTo(sink: BufferedSink) {
                        sink.writeUtf8("one shot")
                    }
                }
            ClientFactory.NETWORK
                .create(interceptor)
                .newCall(
                    Request
                        .Builder()
                        .url(server.url("/"))
                        .post(body)
                        .build(),
                ).execute()
                .readByteStringBody()
            val transaction = interceptor.expectTransaction()
            assertThat(transaction.requestBody).isNull()
            assertThat(transaction.requestPayloadSize).isEqualTo(-1)
            assertThat(transaction.requestBodyTruncated).isNull()
            assertThat(server.takeRequest().body.readUtf8()).isEqualTo("one shot")
        }
    }

    @Test
    fun `closing a partially consumed unknown length response is marked incomplete`() {
        MockWebServer().use { server ->
            val interceptor = ChuckerInterceptorDelegate(cacheDirectoryProvider = { tempDir })
            server.enqueue(MockResponse().setChunkedBody("x".repeat(20_000), 1024))
            ClientFactory.NETWORK
                .create(interceptor)
                .newCall(Request.Builder().url(server.url("/")).build())
                .execute()
                .use { response ->
                    response.body!!.source().readByte()
                }
            assertThat(interceptor.expectTransaction().responseBodyTruncated).isTrue()
        }
    }
}
