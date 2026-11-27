// Fork: explicit lifecycle; the host app owns capture enablement and persisted preferences.
package com.chuckerteam.chucker.internal.support

import android.content.Context
import androidx.core.content.edit
import com.chuckerteam.chucker.api.WebServerStatus
import com.chuckerteam.chucker.internal.data.repository.RepositoryProvider
import java.io.IOException

internal object LanWebServer {
    private const val MAX_PORT = 65535
    private const val RECENT_LIMIT = 50
    private var server: CaptureHttpServer? = null
    private var error: String? = null

    fun configuredPort(context: Context): Int =
        context.applicationContext
            .getSharedPreferences("chucker_web_server", Context.MODE_PRIVATE)
            .getInt("port", CaptureHttpServer.PORT)

    @Synchronized
    fun setPort(
        context: Context,
        port: Int,
    ): Boolean {
        require(port in 1..MAX_PORT) { "Invalid HTTP port" }
        context.applicationContext
            .getSharedPreferences("chucker_web_server", Context.MODE_PRIVATE)
            .edit { putInt("port", port) }
        if (server == null && error == null) return true
        if (server?.listeningPort == port) return true
        stop()
        return start(context, port)
    }

    @Synchronized
    fun start(
        context: Context,
        port: Int,
    ): Boolean {
        require(port in 1..MAX_PORT) { "Invalid HTTP port" }
        if (server != null) return true
        val application = context.applicationContext
        error = null
        var candidate: CaptureHttpServer? = null
        return try {
            RepositoryProvider.initialize(application)
            val page =
                application.assets
                    .open("chucker-http-inspection.html")
                    .bufferedReader()
                    .use { it.readText() }
            candidate =
                CaptureHttpServer(page, {
                    captureRecords(application, RepositoryProvider.transaction().getRecentTransactions(RECENT_LIMIT))
                }, port)
            candidate.start()
            server = candidate
            true
        } catch (e: IOException) {
            candidate?.stop()
            error = e.message ?: "HTTP server could not start"
            false
        }
    }

    @Synchronized
    fun stop() {
        server?.stop()
        server = null
        error = null
    }

    @Synchronized
    fun status(): WebServerStatus {
        val current = server
        val running = current?.isAlive == true
        return WebServerStatus(
            running = running,
            addresses = if (running) lanAddresses().map { "http://$it:${current!!.listeningPort}" } else emptyList(),
            error = error,
        )
    }
}
