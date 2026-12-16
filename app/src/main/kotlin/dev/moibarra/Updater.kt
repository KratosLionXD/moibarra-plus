package dev.moibarra

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

// Controlla l'ultima release su GitHub e la installa sopra quella attuale.
// Android accetta l'aggiornamento solo se è firmato con la stessa chiave.
object Updater {
    private const val LATEST = "https://api.github.com/repos/KratosLionXD/moibarra-plus/releases/latest"

    fun check(activity: Activity, manual: Boolean = false) {
        thread {
            val result = runCatching {
                val json = JSONObject(open(LATEST).inputStream.bufferedReader().use { it.readText() })
                val version = json.getString("tag_name").removePrefix("v")
                val current = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName.orEmpty()
                val suffix = if (activity.packageName == "com.kakao.taxi") "-samsung.apk" else "-standard.apk"
                val assets = json.getJSONArray("assets")
                val url = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(suffix) }
                    ?.getString("browser_download_url")
                if (url != null && isNewer(version, current)) version to url else null
            }
            activity.runOnUiThread {
                if (activity.isDestroyed) return@runOnUiThread
                val update = result.getOrNull()
                if (update != null) {
                    AlertDialog.Builder(activity)
                        .setTitle("Aggiornamento ${update.first}")
                        .setMessage("È disponibile una nuova versione di MoiBarra+.")
                        .setPositiveButton("Installa") { _, _ -> install(activity, update.second) }
                        .setNegativeButton("Dopo", null)
                        .show()
                } else if (manual) {
                    toast(activity, if (result.isSuccess) "Versione aggiornata" else "Verifica aggiornamenti non riuscita")
                }
            }
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
    }

    private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    private fun install(activity: Activity, url: String) {
        val context = activity.applicationContext
        toast(context, "Download dell'aggiornamento…")
        thread {
            runCatching {
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(context.packageName)
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    open(url).inputStream.use { input ->
                        session.openWrite("apk", 0, -1).use { output ->
                            input.copyTo(output)
                            session.fsync(output)
                        }
                    }
                    val status = PendingIntent.getBroadcast(
                        context, id, Intent(context, InstallReceiver::class.java),
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    session.commit(status.intentSender)
                }
            }.onFailure { activity.runOnUiThread { toast(context, "Download non riuscito") } }
        }
    }

    fun isNewer(remote: String, current: String): Boolean {
        fun parts(v: String) = v.split(".").map { it.toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (difference != 0) return difference > 0
        }
        return false
    }
}

// Riceve l'esito dell'installazione; se serve, apre la conferma di Android
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Toast.makeText(
                context,
                "Installazione non riuscita: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}
