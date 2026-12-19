package com.tabagent.app.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.tabagent.app.core.ServiceLocator

/**
 * Isolated :crash process activity. Opens a prefilled GitHub Issue URL
 * via ACTION_VIEW without embedding any GitHub token inside the APK.
 */
class CrashHandlerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trace = intent.getStringExtra("stacktrace") ?: "No stacktrace captured"
        val repo = try {
            ServiceLocator.prefs.githubRepo
        } catch (_: Throwable) {
            "YOUR_USER/tabagent-app"
        }

        AlertDialog.Builder(this)
            .setTitle("TabAgent Crashed")
            .setMessage("Send a zero-token crash report to GitHub Issues?")
            .setPositiveButton("Open GitHub Issue") { _, _ ->
                val title = Uri.encode("Crash Report (${Build.MODEL}, Android ${Build.VERSION.RELEASE})")
                val body = Uri.encode("### Stacktrace\n```text\n$trace\n```")
                                
                val url = "https://github.com/$repo/issues/new?title=$title&body=$body"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                finish()
            }
            .setNegativeButton("Close") { _, _ -> finish() }
            .setCancelable(false)
            .show()
    }
}
