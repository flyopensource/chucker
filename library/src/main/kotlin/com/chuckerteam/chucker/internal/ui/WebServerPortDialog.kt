package com.chuckerteam.chucker.internal.ui

import android.content.Context
import android.view.LayoutInflater
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.databinding.ChuckerDialogWebPortBinding
import com.chuckerteam.chucker.internal.support.LanWebServer
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

internal fun Context.showWebServerPortDialog() {
    val binding = ChuckerDialogWebPortBinding.inflate(LayoutInflater.from(this))
    binding.webPortInput.setText(String.format(Locale.ROOT, "%d", LanWebServer.configuredPort(this)))
    val dialog =
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.chucker_web_server_port)
            .setMessage(R.string.chucker_web_port_description)
            .setView(binding.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.chucker_web_port_save, null)
            .create()
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val port =
                binding.webPortInput.text
                    .toString()
                    .trim()
                    .toIntOrNull()
            if (port == null || port !in MIN_PORT..MAX_PORT) {
                binding.webPortLayout.error = getString(R.string.chucker_web_port_invalid)
            } else if (!LanWebServer.setPort(this, port)) {
                binding.webPortLayout.error = getString(R.string.chucker_web_port_failed, LanWebServer.status().error)
            } else {
                Toast.makeText(this, R.string.chucker_web_port_saved, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
    }
    dialog.show()
}

private const val MIN_PORT = 1
private const val MAX_PORT = 65535
