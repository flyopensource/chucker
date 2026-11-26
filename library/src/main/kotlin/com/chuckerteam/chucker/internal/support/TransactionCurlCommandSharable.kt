package com.chuckerteam.chucker.internal.support

import android.content.Context
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import okio.Buffer
import okio.Source

// Fork: the original share action and all copy actions use the same safe exporter.
internal class TransactionCurlCommandSharable(
    private val transaction: HttpTransaction,
) : Sharable {
    override fun toSharableContent(context: Context): Source =
        Buffer().writeUtf8(
            checkNotNull(transaction.toCurlCommand(context)) {
                transaction.curlUnavailableReason(context).orEmpty()
            },
        )
}
