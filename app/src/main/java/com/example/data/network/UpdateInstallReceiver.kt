package com.example.data.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Receives commit results from Android's PackageInstaller.Session API.
 * Launches the OS install confirmation activity on STATUS_PENDING_USER_ACTION
 * and forwards failures/cancellations to [AppUpdateInstaller].
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE,
        )
        val rawMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    val activeActivity = AppUpdateInstaller.currentActivity()
                    runCatching {
                        if (activeActivity != null) {
                            activeActivity.startActivity(confirmIntent)
                        } else {
                            confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(confirmIntent)
                        }
                    }.onFailure { err ->
                        AppUpdateInstaller.emitEvent(
                            AppUpdateInstaller.InstallEvent.Failed(
                                "Could not open Android install prompt: ${err.message ?: "unknown error"}",
                            ),
                        )
                    }
                } else {
                    AppUpdateInstaller.emitEvent(
                        AppUpdateInstaller.InstallEvent.Failed(
                            "Android installer did not provide a confirmation prompt.",
                        ),
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdateInstaller.emitEvent(AppUpdateInstaller.InstallEvent.Success)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateInstaller.emitEvent(
                    AppUpdateInstaller.InstallEvent.Failed("Update cancelled."),
                )
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                AppUpdateInstaller.emitEvent(
                    AppUpdateInstaller.InstallEvent.Failed(
                        "Signing key mismatch or version conflict. Android cannot update this build in-place without uninstalling first." +
                            if (rawMessage.isNotBlank()) " ($rawMessage)" else "",
                    ),
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AppUpdateInstaller.emitEvent(
                    AppUpdateInstaller.InstallEvent.Failed(
                        "Downloaded APK is incompatible with this device." +
                            if (rawMessage.isNotBlank()) " ($rawMessage)" else "",
                    ),
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                AppUpdateInstaller.emitEvent(
                    AppUpdateInstaller.InstallEvent.Failed(
                        "Downloaded APK appears invalid or corrupt." +
                            if (rawMessage.isNotBlank()) " ($rawMessage)" else "",
                    ),
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AppUpdateInstaller.emitEvent(
                    AppUpdateInstaller.InstallEvent.Failed(
                        "Not enough free storage space to install the update.",
                    ),
                )
            }

            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                AppUpdateInstaller.emitEvent(
                    AppUpdateInstaller.InstallEvent.Failed(
                        "Installation was blocked by Android or Play Protect." +
                            if (rawMessage.isNotBlank()) " ($rawMessage)" else "",
                    ),
                )
            }

            else -> {
                val detail = rawMessage.ifBlank { "status $status" }
                AppUpdateInstaller.emitEvent(
                    AppUpdateInstaller.InstallEvent.Failed("Update failed ($detail)."),
                )
            }
        }
    }
}
