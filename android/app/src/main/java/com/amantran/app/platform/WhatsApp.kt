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
        if (target == null) {
            SendLog.add("share.failed", "why" to "no WhatsApp installed", "asked" to pkg)
            return Result.Failed("WhatsApp isn't installed on this phone.")
        }
        val viaScreen = context is android.app.Activity
        var jid: String? = null
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val digits = Phone.digits(e164)
                if (digits.isNotEmpty()) jid = "$digits@s.whatsapp.net"
                jid?.let { putExtra("jid", it) }
                setPackage(target)
                // A different identity for each share, so Android never treats it as a repeat.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) identifier = "amantran-${System.nanoTime()}"
            }
            val outer = if (viaScreen) null else Intent(context, SendTrampolineActivity::class.java)
                .putExtra(SendTrampolineActivity.EXTRA_SHARE, intent)
                .putExtra(SendTrampolineActivity.EXTRA_ASKED_AT, android.os.SystemClock.elapsedRealtime())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            SendLog.add(
                "share",
                "via" to if (viaScreen) "screen" else "panel>trampoline",
                "pkg" to target,
                "asked" to pkg,
                "installed" to installedPackages(context).joinToString(",") { "$it@${version(context, it)}" },
                "e164" to e164,
                "jid" to jid,
                "action" to intent.action,
                "type" to intent.type,
                "flags" to "0x" + Integer.toHexString(intent.flags),
                "outerFlags" to outer?.let { "0x" + Integer.toHexString(it.flags) },
                "extras" to intent.extras?.keySet()?.sorted()?.joinToString(","),
                "stream" to uri,
                "bytes" to file.length(),
                "textChars" to text.length,
                "identifier" to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) intent.identifier else null,
                "handlers" to handlers(context, intent),
            )
            if (outer == null) context.startActivity(intent) else context.startActivity(outer)
            SendLog.add("share.started", "jid" to jid)
            Result.Opened
        } catch (e: ActivityNotFoundException) {
            SendLog.add("share.failed", "jid" to jid, "error" to e.toString())
            Result.Failed("WhatsApp isn't installed on this phone.")
        } catch (e: Exception) {
            SendLog.add("share.failed", "jid" to jid, "error" to e.toString())
            Result.Failed("Couldn't open WhatsApp: ${e.message}")
        }
    }

    /** WhatsApp's version, for the send log. */
    fun version(context: Context, pkg: String): String = try {
        context.packageManager.getPackageInfo(pkg, 0).versionName ?: "?"
    } catch (_: Exception) {
        "missing"
    }

    /** Which of WhatsApp's screens can take this share, for the send log. */
    private fun handlers(context: Context, intent: Intent): String = try {
        context.packageManager.queryIntentActivities(intent, 0).joinToString(",") { it.activityInfo.name }.ifEmpty { "none" }
    } catch (e: Exception) {
        "error:${e.javaClass.simpleName}"
    }
}
