package com.chuckerteam.chucker.internal.support

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.chuckerteam.chucker.internal.data.entity.HttpHeader
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class TransactionResponseExportTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `response copy contains error status headers and unformatted body`() {
        val transaction =
            HttpTransaction().apply {
                method = "GET"
                url = "http://localhost/"
                requestBodyTruncated = false
                protocol = "HTTP/1.1"
                responseCode = 422
                responseMessage = "Unprocessable Entity"
                responseBodyTruncated = false
                responseBody = " {\"error\":true}\n"
                setResponseHeaders(listOf(HttpHeader("Content-Type", "application/json")))
            }
        val response = "HTTP/1.1 422 Unprocessable Entity\nContent-Type: application/json\n\n {\"error\":true}\n"
        assertThat(transaction.toResponseText(context)).isEqualTo(response)
        assertThat(transaction.toCurlAndResponse(context)).isEqualTo(
            transaction.toCurlCommand(context) + "\n\n---------- RESPONSE ----------\n" + response,
        )
    }

    @Test
    fun `empty missing partial legacy and failed responses are distinguishable`() {
        val transaction =
            HttpTransaction().apply {
                responseCode = 204
                protocol = "HTTP/1.1"
                responseBodyTruncated = false
                responsePayloadSize = 0
            }
        assertThat(transaction.toResponseText(context)).isEqualTo("HTTP/1.1 204\n\n")
        transaction.responsePayloadSize = 10
        assertThat(transaction.toResponseText(context)).contains("not captured")
        transaction.responseBody = "part"
        transaction.responseBodyTruncated = true
        assertThat(transaction.toResponseText(context)).contains("truncated")
        transaction.responseBodyTruncated = null
        assertThat(transaction.toResponseText(context)).contains("unknown")
        transaction.responseCode = null
        transaction.error = "connection failed"
        assertThat(transaction.toResponseText(context)).contains("No response received")
        assertThat(transaction.toResponseText(context)).contains("connection failed")
    }
}
