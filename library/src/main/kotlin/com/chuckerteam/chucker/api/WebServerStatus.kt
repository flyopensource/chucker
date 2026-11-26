// Fork: identical API in the operational and no-op artifacts.
package com.chuckerteam.chucker.api

/** Current process-scoped LAN viewer status. No addresses means no active LAN interface. */
public data class WebServerStatus(
    public val running: Boolean,
    public val addresses: List<String>,
    public val error: String?,
)
