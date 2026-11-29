package com.amantran.app.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.amantran.app.logic.Phone
import com.amantran.app.model.Project
import java.io.File

/**
 * Opens WhatsApp with a guest's card attached and the message as its caption. With a number,
 * WhatsApp opens that person's chat; without one, WhatsApp asks which chat to send to.
 * The host always taps Send in WhatsApp; nothing is ever sent automatically.
 */
object WhatsApp {
    fun isInstalled(context: Context, pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun installedPackages(context: Context): List<String> =
        listOf(Project.WHATSAPP, Project.WHATSAPP_BUSINESS).filter { isInstalled(context, it) }

    /** Writes the finished card where WhatsApp can read it, clearing cards older than an hour. */
    fun writeCard(context: Context, bitmap: Bitmap): File {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        val hourAgo = System.currentTimeMillis() - 60 * 60 * 1000
        dir.listFiles()?.forEach { if (it.lastModified() < hourAgo) it.delete() }
        val file = File(dir, "invitation-${System.currentTimeMillis()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    sealed interface Result {
        data object Opened : Result
        data class Failed(val message: String) : Result
    }

    fun share(context: Context, file: File, text: String, e164: String?, pkg: String): Result {
        val target = if (isInstalled(context, pkg)) pkg else installedPackages(context).firstOrNull()
            ?: return Result.Failed("WhatsApp isn't installed on this phone.")
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val digits = Phone.digits(e164)
                if (digits.isNotEmpty()) putExtra("jid", "$digits@s.whatsapp.net")
                setPackage(target)
                // A different identity for each share, so Android never treats it as a repeat.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) identifier = "amantran-${System.nanoTime()}"
            }
            if (context is android.app.Activity) {
                context.startActivity(intent)
            } else {
                // From the floating panel: open WhatsApp through an invisible screen in a fresh task,
                // so WhatsApp opens this guest's chat instead of its "Send to…" contact search.
                context.startActivity(
                    Intent(context, SendTrampolineActivity::class.java)
                        .putExtra(SendTrampolineActivity.EXTRA_SHARE, intent)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
            }
            Result.Opened
        } catch (_: ActivityNotFoundException) {
            Result.Failed("WhatsApp isn't installed on this phone.")
        } catch (e: Exception) {
            Result.Failed("Couldn't open WhatsApp: ${e.message}")
        }
    }
}
