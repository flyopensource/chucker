// Fork: shared by the original cURL share action, clipboard actions and LAN viewer.
package com.chuckerteam.chucker.internal.support

import android.content.Context
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun String.toShellArgument(): String = "'" + replace("'", "'\\''") + "'"

internal fun HttpTransaction.curlUnavailableReason(context: Context): String? {
    val reason =
        when {
            url?.toHttpUrlOrNull() == null || method.isNullOrBlank() -> R.string.chucker_curl_invalid_request
            getParsedRequestHeaders().orEmpty().any {
                it.name.equals("Content-Encoding", true) && !it.value.equals("identity", true)
            } -> R.string.chucker_curl_compressed_request
            else -> requestBodyExportError()
        }
    return reason?.let { context.getString(it) }
}

private fun HttpTransaction.requestBodyExportError(): Int? {
    val missing = requestBody == null && requestPayloadSize != null && requestPayloadSize != 0L
    val legacy = requestBodyTruncated == null && requestBody != null && requestPayloadSize != 0L
    return when {
        requestBodyTruncated == true || isRequestBodyEncoded || missing || containsNul() ->
            R.string.chucker_curl_body_incomplete
        legacy -> R.string.chucker_curl_legacy_body
        else -> null
    }
}

// A NUL cannot be represented in a shell argument.
private fun HttpTransaction.containsNul(): Boolean =
    requestBody?.contains('\u0000') == true ||
        getParsedRequestHeaders().orEmpty().any {
            it.name.contains('\u0000') || it.value.contains('\u0000')
        }

internal fun HttpTransaction.toCurlCommand(context: Context): String? {
    if (curlUnavailableReason(context) != null) return null
    val headers = getParsedRequestHeaders().orEmpty()
    return buildString {
        append("curl --globoff -X ").append(method!!.toShellArgument())
        for (header in headers) {
            if (header.name.equals("Content-Length", true) || header.name.equals("Transfer-Encoding", true)) continue
            append(" -H ").append("${header.name}: ${header.value}".toShellArgument())
        }
        if (requestBody != null || requestContentType != null) {
            if (headers.none { it.name.equals("Content-Type", true) }) {
                requestContentType?.takeIf { it.isNotBlank() }?.let {
                    append(" -H ").append("Content-Type: $it".toShellArgument())
                }
            }
            append(" --data-raw ").append((requestBody ?: "").toShellArgument())
        }
        if (headers.any { it.name.equals("Accept-Encoding", true) && it.value.isNotBlank() }) {
            append(" --compressed")
        }
        append(' ').append(url!!.toHttpUrlOrNull()!!.toString().toShellArgument())
    }
}

internal fun HttpTransaction.toResponseText(context: Context): String =
    buildString {
        if (responseCode == null) {
            append(context.getString(R.string.chucker_export_no_response))
            error?.let { append('\n').append(it) }
        } else {
            append(protocol.orEmpty()).append(' ').append(responseCode)
            responseMessage?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
        }
        append('\n')
        for (header in getParsedResponseHeaders().orEmpty()) {
            append(header.name).append(": ").append(header.value).append('\n')
        }
        append('\n')
        when {
            responseBody != null -> append(responseBody)
            responseBodyTruncated == false && responsePayloadSize == 0L -> Unit
            responseCode != null -> append(context.getString(R.string.chucker_export_body_missing))
        }
        if (responseBodyTruncated == true) {
            append('\n').append(context.getString(R.string.chucker_export_body_truncated))
        } else if (responseBodyTruncated == null && responseBody != null) {
            append('\n').append(context.getString(R.string.chucker_export_body_unknown))
        }
    }

internal fun HttpTransaction.toCurlAndResponse(context: Context): String? =
    toCurlCommand(context)?.let { it + "\n\n---------- RESPONSE ----------\n" + toResponseText(context) }
