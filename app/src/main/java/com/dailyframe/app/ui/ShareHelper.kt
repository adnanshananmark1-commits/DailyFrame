package com.dailyframe.app.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.dailyframe.app.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File

object ShareHelper {

    fun showSharePhotoDialog(context: Context, photoFile: File) {
        if (!photoFile.exists()) return
        val uri = try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
        } catch (_: Exception) {
            Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
            return
        }

        val options = arrayOf(
            context.getString(R.string.share_instagram),
            context.getString(R.string.share_whatsapp),
            context.getString(R.string.share_facebook),
            context.getString(R.string.share_more)
        )

        MaterialAlertDialogBuilder(context, R.style.ThemeOverlay_DailyFrame_Dialog)
            .setTitle(R.string.share_photo_title)
            .setItems(options) { _, which ->
                val targetPackage = when (which) {
                    0 -> "com.instagram.android"
                    1 -> "com.whatsapp"
                    2 -> "com.facebook.katana"
                    else -> null
                }
                launchShareIntent(context, uri, targetPackage)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun launchShareIntent(
        context: Context,
        uri: android.net.Uri,
        packageName: String?
    ) {
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (packageName != null) {
            baseIntent.setPackage(packageName)
            val canHandle = baseIntent.resolveActivity(context.packageManager) != null
            if (canHandle) {
                runCatching { context.startActivity(baseIntent) }
                    .onFailure { openSystemChooser(context, uri) }
                return
            } else {
                Toast.makeText(context, R.string.share_app_not_installed, Toast.LENGTH_SHORT).show()
            }
        }
        openSystemChooser(context, uri)
    }

    private fun openSystemChooser(context: Context, uri: android.net.Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.share_photo_title))
        runCatching { context.startActivity(chooser) }
    }
}
