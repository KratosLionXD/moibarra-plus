package dev.moibarra

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import dev.moibarra.Ui.rounded
import dev.moibarra.Ui.dp
import dev.moibarra.Ui.add
import android.view.Gravity
import android.graphics.drawable.ColorDrawable

// La card di One UI non ha il campo per scrivere: "Rispondi" apre questa finestrella
// e la risposta parte con il tasto originale dell'app.
class ReplyActivity : Activity() {

    companion object {
        private const val ACTION = "action"

        // I tasti normali restano identici, cambiano solo quelli che chiedono di scrivere
        fun wrap(context: Context, id: String, title: String, action: Notification.Action): Notification.Action {
            if (action.remoteInputs?.any { it.allowFreeFormInput } != true) return action
            val intent = Intent(context, ReplyActivity::class.java)
                .setData(Uri.parse("moibarra://reply/${Uri.encode(id)}"))
                .putExtra(ACTION, action)
                .putExtra("title", title)
            val open = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return Notification.Action.Builder(action.getIcon(), action.title, open).build()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent.getParcelableExtra(ACTION, Notification.Action::class.java)
        val inputs = action?.remoteInputs
        if (action == null || inputs == null) return finish()
        val field = Sheet.style(EditText(this).apply { hint = action.title })
        val send = with(Sheet) {
            button("Invia", true) {
                val reply = field.text.toString()
                if (reply.isBlank()) return@button
                val results = Bundle()
                inputs.forEach { results.putCharSequence(it.resultKey, reply) }
                val fill = Intent()
                RemoteInput.addResultsToIntent(inputs, fill, results)
                runCatching { action.actionIntent.send(this@ReplyActivity, 0, fill) }
                    .onFailure { Toast.makeText(this@ReplyActivity, "Risposta non inviata", Toast.LENGTH_LONG).show() }
                finish()
            }
        }
        val box = with(Sheet) { box(intent.getStringExtra("title")) }
        box.add(field, 16)
        box.addView(send, LinearLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.END
            topMargin = dp(16)
        })
        box.background = rounded(Ui.SURFACE, 28)
        window.setBackgroundDrawable(ColorDrawable(0))
        setContentView(box)
        window.setLayout(minOf(resources.displayMetrics.widthPixels - dp(40), dp(420)), -2)
        Sheet.enter(box)
        field.requestFocus()
    }
}
