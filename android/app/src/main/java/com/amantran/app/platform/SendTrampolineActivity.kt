package com.amantran.app.platform

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle

/**
 * An invisible screen the floating panel uses to open WhatsApp. WhatsApp opens the guest's chat
 * reliably only when it's started from a visible screen; started straight from the background it
 * often brings back its last "Send to…" contact search instead. This screen starts WhatsApp the
 * same way Amantran's Send button does, then closes at once.
 *
 * It lives in its own task, which is cleared every time, so each guest gets a fresh WhatsApp share
 * screen and nothing from the previous guest is left behind.
 */
class SendTrampolineActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val share: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_SHARE, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_SHARE)
        }
        val askedAt = intent.getLongExtra(EXTRA_ASKED_AT, 0L)
        SendLog.add(
            "trampoline",
            "task" to taskId,
            "root" to isTaskRoot,
            "restored" to (savedInstanceState != null),
            "hasShare" to (share != null),
            "jid" to share?.getStringExtra("jid"),
            "lateMs" to if (askedAt > 0) android.os.SystemClock.elapsedRealtime() - askedAt else null,
        )
        // Only shares Amantran built itself, for WhatsApp, are passed on.
        if (savedInstanceState == null && share != null && share.action == Intent.ACTION_SEND &&
            share.`package` in setOf(com.amantran.app.model.Project.WHATSAPP, com.amantran.app.model.Project.WHATSAPP_BUSINESS)
        ) {
            // The card has to travel as ClipData for WhatsApp to be allowed to read it. Android only
            // adds that by itself for a share it builds fresh, not one passed along like this.
            val stream: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                share.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                share.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (stream != null) {
                share.clipData = ClipData.newRawUri("", stream)
                share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                startActivity(share)
                SendLog.add("trampoline.started", "jid" to share.getStringExtra("jid"), "clip" to (share.clipData != null), "flags" to "0x" + Integer.toHexString(share.flags))
            } catch (e: Exception) {
                // WhatsApp went missing between the check and the tap; the panel stays as it is.
                SendLog.add("trampoline.failed", "jid" to share.getStringExtra("jid"), "error" to e.toString())
            }
        }
        finish()
        overridePendingTransitionCompat()
    }

    @Suppress("DEPRECATION")
    private fun overridePendingTransitionCompat() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_SHARE = "com.amantran.app.SHARE"

        /** When the panel asked for this share, to log how late the screen started. */
        const val EXTRA_ASKED_AT = "com.amantran.app.ASKED_AT"
    }
}
