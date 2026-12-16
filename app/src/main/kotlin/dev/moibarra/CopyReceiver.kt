package dev.moibarra

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import android.widget.Toast

// Tocco sulla card o tasto "Copia" sulle notifiche con codice OTP
class CopyReceiver : BroadcastReceiver() {
    companion object {
        fun copy(context: Context, code: String) {
            val clip = ClipData.newPlainText("OTP", code)
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra("code") ?: return
        copy(context, code)
        Toast.makeText(context, "Codice copiato", Toast.LENGTH_SHORT).show()
        val tag = intent.getStringExtra("tag") ?: return
        BarListenerService.used(tag, code)
        LiveUpdate.cancel(context, tag)
    }
}
