package com.chuckerteam.chucker.internal.support

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.chuckerteam.chucker.api.Chucker
import com.chuckerteam.chucker.internal.data.repository.RepositoryProvider
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.ServerSocket
import java.net.URL

@RunWith(RobolectricTestRunner::class)
internal class LanWebServerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After fun close() {
        Chucker.stopWebServer()
        RepositoryProvider.close()
        context
            .getSharedPreferences("chucker_web_server", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `explicit public API serves packaged page and stops without a service`() {
        val port = ServerSocket(0).use { it.localPort }
        assertThat(Chucker.webServerStatus().running).isFalse()
        assertThat(Chucker.startWebServer(context, port)).isTrue()
        assertThat(Chucker.startWebServer(context, port)).isTrue()
        assertThat(Chucker.webServerStatus().running).isTrue()
        val page = URL("http://127.0.0.1:$port/").readText()
        assertThat(page).contains("copy-response")
        assertThat(URL("http://127.0.0.1:$port/api/records").readText()).contains("\"records\":[]")
        Chucker.stopWebServer()
        Chucker.stopWebServer()
        assertThat(Chucker.webServerStatus().running).isFalse()
        ServerSocket(port).close()
    }

    @Test
    fun `port binding failure is reported and does not keep a server`() {
        ServerSocket(0).use { occupied ->
            assertThat(Chucker.startWebServer(context, occupied.localPort)).isFalse()
            assertThat(Chucker.webServerStatus().running).isFalse()
            assertThat(Chucker.webServerStatus().error).isNotEmpty()
        }
        Chucker.stopWebServer()
        assertThat(Chucker.webServerStatus().error).isNull()
    }

    @Test
    fun `saved port does not start a stopped viewer and is used by default`() {
        assertThat(LanWebServer.configuredPort(context)).isEqualTo(8081)
        val port = ServerSocket(0).use { it.localPort }
        assertThat(LanWebServer.setPort(context, port)).isTrue()
        assertThat(Chucker.webServerStatus().running).isFalse()
        assertThat(Chucker.startWebServer(context)).isTrue()
        assertThat(URL("http://127.0.0.1:$port/").readText()).contains("copy-response")
        Chucker.stopWebServer()
        assertThat(Chucker.startWebServer(context)).isTrue()
        assertThat(URL("http://127.0.0.1:$port/").readText()).contains("copy-response")
    }

    @Test
    fun `changing a running viewer port releases old listener`() {
        val oldPort = ServerSocket(0).use { it.localPort }
        assertThat(Chucker.startWebServer(context, oldPort)).isTrue()
        val port = ServerSocket(0).use { it.localPort }
        assertThat(LanWebServer.setPort(context, port)).isTrue()
        assertThat(URL("http://127.0.0.1:$port/api/records").readText()).contains("records")
        ServerSocket(oldPort).close()
    }

    @Test
    fun `occupied replacement port is saved and reported without a stale listener`() {
        val oldPort = ServerSocket(0).use { it.localPort }
        assertThat(Chucker.startWebServer(context, oldPort)).isTrue()
        ServerSocket(0).use { occupied ->
            assertThat(LanWebServer.setPort(context, occupied.localPort)).isFalse()
            assertThat(LanWebServer.configuredPort(context)).isEqualTo(occupied.localPort)
            assertThat(Chucker.webServerStatus().running).isFalse()
            assertThat(Chucker.webServerStatus().error).isNotEmpty()
            ServerSocket(oldPort).close()
        }
        assertThat(LanWebServer.setPort(context, LanWebServer.configuredPort(context))).isTrue()
        assertThat(Chucker.webServerStatus().running).isTrue()
    }
}
