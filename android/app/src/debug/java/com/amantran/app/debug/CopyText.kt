package com.amantran.app.debug

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import java.io.File

/** Debug builds only. Copies /data/local/tmp/clip.txt, so Hindi or Gujarati can be pasted in a test. */
class CopyText : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = File("/data/local/tmp/clip.txt").readText()
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("test", text))
    }
}
