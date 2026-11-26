// Fork: clipboard export and opt-in LAN viewer changes.
package com.chuckerteam.chucker.api

import android.content.Context
import android.content.Intent

/**
 * No-op implementation.
 */
@Suppress("UnusedPrivateMember", "UNUSED_PARAMETER")
public object Chucker {
    @JvmStatic
    @JvmOverloads
    public fun startWebServer(
        context: Context,
        port: Int = 8081,
    ): Boolean = false

    @JvmStatic
    public fun stopWebServer(): Unit = Unit

    @JvmStatic
    public fun webServerStatus(): WebServerStatus = WebServerStatus(false, emptyList(), null)

    @Suppress("MayBeConst ") // https://github.com/ChuckerTeam/chucker/pull/169#discussion_r362341353
    public val isOp: Boolean = false

    @JvmStatic
    public fun getLaunchIntent(context: Context): Intent = Intent()

    @JvmStatic
    public fun dismissNotifications(context: Context) {
        // Empty method for the library-no-op artifact
    }
}
