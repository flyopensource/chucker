package com.chuckerteam.chucker.internal.data.room

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import com.chuckerteam.chucker.internal.data.repository.HttpTransactionDatabaseRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class ForkDatabaseTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `version 11 upgrades without deleting records and completeness remains unknown`() {
        val name = "fork-migration.db"
        context.deleteDatabase(name)
        val path = context.getDatabasePath(name)
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { legacy ->
            legacy.execSQL(
                """
                CREATE TABLE transactions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    requestDate INTEGER, responseDate INTEGER, tookMs INTEGER,
                    protocol TEXT, method TEXT, url TEXT, hostIp TEXT, host TEXT, path TEXT, scheme TEXT,
                    responseTlsVersion TEXT, responseCipherSuite TEXT,
                    requestPayloadSize INTEGER, requestContentType TEXT, requestHeaders TEXT,
                    requestHeadersSize INTEGER, requestBody TEXT, isRequestBodyEncoded INTEGER NOT NULL,
                    responseCode INTEGER, responseMessage TEXT, error TEXT, responsePayloadSize INTEGER,
                    responseContentType TEXT, responseHeaders TEXT, responseHeadersSize INTEGER,
                    responseBody TEXT, isResponseBodyEncoded INTEGER NOT NULL, responseImageData BLOB,
                    graphQlDetected INTEGER NOT NULL, graphQlOperationName TEXT
                )
                """.trimIndent(),
            )
            legacy.execSQL(
                """
                INSERT INTO transactions (id, method, url, requestBody, responseBody,
                    isRequestBodyEncoded, isResponseBodyEncoded, graphQlDetected)
                VALUES (42, 'POST', 'http://localhost/', 'old request', 'old response', 0, 0, 0)
                """.trimIndent(),
            )
            legacy.version = 11
        }
        val database =
            Room
                .databaseBuilder(context, ChuckerDatabase::class.java, name)
                .addMigrations(ChuckerDatabase.MIGRATION_11_12)
                .allowMainThreadQueries()
                .build()
        try {
            val records = database.transactionDao().getRecent(50)
            assertThat(records).hasSize(1)
            assertThat(records[0].id).isEqualTo(42)
            assertThat(records[0].requestBody).isEqualTo("old request")
            assertThat(records[0].responseBody).isEqualTo("old response")
            assertThat(records[0].requestBodyTruncated).isNull()
            assertThat(records[0].responseBodyTruncated).isNull()
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun `recent query bounds rows and sorts by time then ID with the full count`() =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder(context, ChuckerDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            try {
                for (number in 1..55) {
                    database.transactionDao().insert(
                        HttpTransaction().apply {
                            id = number.toLong()
                            requestDate = (number / 2).toLong()
                            responseBody = "response-$number"
                            requestBodyTruncated = false
                            responseBodyTruncated = number == 55
                        },
                    )
                }
                val (total, records) = HttpTransactionDatabaseRepository(database).getRecentTransactions(50)
                assertThat(total).isEqualTo(55)
                assertThat(records.map { it.id }).isEqualTo((55L downTo 6L).toList())
                assertThat(records[0].responseBody).isEqualTo("response-55")
                assertThat(records[0].responseBodyTruncated).isTrue()
            } finally {
                database.close()
            }
        }
}
