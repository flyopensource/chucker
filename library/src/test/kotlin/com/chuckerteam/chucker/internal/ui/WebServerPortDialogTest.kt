package com.chuckerteam.chucker.internal.ui

import android.content.Context
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.api.Chucker
import com.chuckerteam.chucker.internal.support.LanWebServer
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
internal class WebServerPortDialogTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After fun cleanUp() {
        Chucker.stopWebServer()
        context
            .getSharedPreferences("chucker_web_server", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `dialog validates input and saves without enabling capture`() {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
        controller.get().setTheme(R.style.Chucker_Theme)
        controller.setup()
        try {
            controller.get().showWebServerPortDialog()
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            val input = dialog.findViewById<TextInputEditText>(R.id.webPortInput)!!
            val field = dialog.findViewById<TextInputLayout>(R.id.webPortLayout)!!
            assertThat(input.text.toString()).isEqualTo("8081")
            for (invalid in listOf("", "0", "65536", "999999999999")) {
                input.setText(invalid)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                assertThat(dialog.isShowing).isTrue()
                assertThat(field.error).isNotNull()
                assertThat(LanWebServer.configuredPort(context)).isEqualTo(8081)
            }
            input.setText("8082")
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            assertThat(dialog.isShowing).isFalse()
            assertThat(LanWebServer.configuredPort(context)).isEqualTo(8082)
            assertThat(Chucker.webServerStatus().running).isFalse()
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
