package dev.moibarra

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast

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
        title = intent.getStringExtra("title")

        val field = EditText(this).apply { hint = action.title }
        val send = Button(this).apply {
            text = "Invia"
            setOnClickListener {
                val reply = field.text.toString()
                if (reply.isBlank()) return@setOnClickListener
                val results = Bundle()
                inputs.forEach { results.putCharSequence(it.resultKey, reply) }
                val fill = Intent()
                RemoteInput.addResultsToIntent(inputs, fill, results)
                runCatching { action.actionIntent.send(this@ReplyActivity, 0, fill) }
                    .onFailure { Toast.makeText(this@ReplyActivity, "Risposta non inviata", Toast.LENGTH_LONG).show() }
                finish()
            }
        }
        val padding = (16 * resources.displayMetrics.density).toInt()
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            addView(field)
            addView(send)
        })
        field.requestFocus()
    }
}
