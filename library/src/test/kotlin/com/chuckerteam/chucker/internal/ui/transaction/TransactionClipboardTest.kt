package com.chuckerteam.chucker.internal.ui.transaction

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.lifecycle.MutableLiveData
import androidx.test.core.app.ApplicationProvider
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.internal.data.repository.HttpTransactionRepository
import com.chuckerteam.chucker.internal.data.repository.RepositoryProvider
import com.chuckerteam.chucker.internal.support.toCurlAndResponse
import com.chuckerteam.chucker.internal.support.toCurlCommand
import com.chuckerteam.chucker.internal.support.toResponseText
import com.chuckerteam.chucker.util.TestTransactionFactory
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.fakes.RoboMenuItem

@RunWith(RobolectricTestRunner::class)
internal class TransactionClipboardTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val clipboard get() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val transaction =
        TestTransactionFactory.createTransaction("POST").apply {
            url = "http://localhost/submit?a=1&b=2"
            requestBody = "{\"message\":\"hello\"}"
            requestBodyTruncated = false
            responseBodyTruncated = false
            responseCode = 422
        }
    private lateinit var controller: ActivityController<TransactionActivity>

    @Before fun setUp() {
        val repository = mockk<HttpTransactionRepository>()
        every { repository.getTransaction(any()) } returns MutableLiveData(transaction)
        mockkObject(RepositoryProvider)
        every { RepositoryProvider.initialize(any()) } returns Unit
        every { RepositoryProvider.transaction() } returns repository
        controller = Robolectric.buildActivity(TransactionActivity::class.java).setup()
    }

    @After fun tearDown() {
        if (::controller.isInitialized) controller.pause().stop().destroy()
        unmockkObject(RepositoryProvider)
    }

    private fun awaitMain(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (!condition() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertThat(condition()).isTrue()
    }

    @Test
    fun `all copy actions write directly to clipboard without launching a chooser`() {
        val expected =
            listOf(
                R.id.copy_curl to transaction.toCurlCommand(context)!!,
                R.id.copy_response to transaction.toResponseText(context),
                R.id.copy_curl_response to transaction.toCurlAndResponse(context)!!,
            )
        for ((action, text) in expected) {
            controller.get().onOptionsItemSelected(RoboMenuItem(action))
            awaitMain {
                clipboard.primaryClip
                    ?.getItemAt(0)
                    ?.text
                    ?.toString() == text
            }
            assertThat(shadowOf(controller.get()).nextStartedActivity).isNull()
        }
    }

    @Test
    fun `original share chooser contains the same corrected curl command`() {
        controller.get().onOptionsItemSelected(RoboMenuItem(R.id.share_curl))
        var chooser: Intent? = null
        awaitMain {
            if (chooser == null) chooser = shadowOf(controller.get()).nextStartedActivity
            chooser != null
        }
        assertThat(chooser!!.action).isEqualTo(Intent.ACTION_CHOOSER)
        @Suppress("DEPRECATION")
        val send = chooser!!.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertThat(send.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo(transaction.toCurlCommand(context))
    }

    @Test
    fun `incomplete requests cannot be shared but response copy remains available`() {
        transaction.requestBodyTruncated = true
        controller.get().onOptionsItemSelected(RoboMenuItem(R.id.share_curl))
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(shadowOf(controller.get()).nextStartedActivity).isNull()
        controller.get().onOptionsItemSelected(RoboMenuItem(R.id.copy_response))
        awaitMain {
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString() == transaction.toResponseText(context)
        }
    }
}
