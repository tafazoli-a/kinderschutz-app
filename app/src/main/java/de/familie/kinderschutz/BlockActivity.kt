package de.familie.kinderschutz

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Der Bildschirm, den das Kind sieht, wenn eine App gesperrt ist. */
class BlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        build()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        build()
    }

    private fun build() {
        val reason = intent.getStringExtra(EXTRA_REASON) ?: "Gesperrt"
        val app = intent.getStringExtra(EXTRA_APP)
        val pkg = intent.getStringExtra(EXTRA_PKG)
        val pad = (32 * resources.displayMetrics.density).toInt()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.parseColor("#1E3A5F"))
        }
        layout.addView(TextView(this).apply {
            text = "⏸"
            textSize = 64f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        })
        if (app != null) layout.addView(TextView(this).apply {
            text = app
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        })
        layout.addView(TextView(this).apply {
            text = reason
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#DDE6F0"))
            setPadding(0, pad / 2, 0, pad)
        })

        // Neue App, die noch auf die Freigabe wartet: Eltern können sie hier direkt freigeben
        if (pkg != null && RulesStore.needsApproval(this, pkg) && pkg !in RulesStore.blockedApps(this)) {
            if (CloudSync.isConfigured() && CloudSync.isPaired(this)) {
                layout.addView(TextView(this).apply {
                    text = "Deine Eltern sehen die App in der Eltern-Verwaltung und können sie auch von ihrem Handy aus freigeben."
                    textSize = 14f
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#DDE6F0"))
                    setPadding(0, 0, 0, pad / 2)
                })
            }
            if (RulesStore.hasPin(this)) layout.addView(Button(this).apply {
                text = "Mit Eltern-PIN freigeben"
                setOnClickListener { askPin(pkg, app ?: pkg) }
            })
        }

        layout.addView(Button(this).apply {
            text = "Zum Startbildschirm"
            setOnClickListener { goHome() }
        })
        setContentView(layout)
    }

    private fun askPin(pkg: String, name: String) {
        val wait = lockedUntil - SystemClock.elapsedRealtime()
        if (wait > 0) {
            toast("Zu oft falsch. Bitte ${wait / 1000 + 1} Sekunden warten.")
            return
        }
        val pin = EditText(this).apply {
            hint = "Eltern-PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("„$name“ freigeben?")
            .setMessage("Nach der Freigabe kann dein Kind die App benutzen. Zeitlimits gelten weiter.")
            .setView(pin)
            .setPositiveButton("Freigeben") { _, _ ->
                if (RulesStore.checkPin(this, pin.text.toString())) {
                    wrongTries = 0
                    RulesStore.approveApps(this, listOf(pkg))
                    CloudSync.syncNow(this)
                    toast("„$name“ ist freigegeben")
                    val launch = packageManager.getLaunchIntentForPackage(pkg)
                    if (launch != null) startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    finish()
                } else {
                    if (++wrongTries >= 3) {
                        wrongTries = 0
                        lockedUntil = SystemClock.elapsedRealtime() + 60_000
                    }
                    toast("Falsche PIN")
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() = goHome()

    companion object {
        const val EXTRA_REASON = "grund"
        const val EXTRA_APP = "app"
        const val EXTRA_PKG = "paket"

        // Schutz gegen Raten: nach 3 falschen PINs 1 Minute warten
        private var wrongTries = 0
        private var lockedUntil = 0L
    }
}
