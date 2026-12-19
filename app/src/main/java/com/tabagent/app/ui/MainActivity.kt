package com.tabagent.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.tabagent.app.R
import com.tabagent.app.a11y.TabAgentAccessibilityService
import com.tabagent.app.core.ServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var tvStatus: TextView
    private lateinit var tvOutput: TextView
    private lateinit var etCommand: EditText

    companion object {
        private const val REQ_SPEECH = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvOutput = findViewById(R.id.tvOutput)
        etCommand = findViewById(R.id.etCommand)

        handleSetupDeepLink(intent)

        findViewById<Button>(R.id.btnSetupWizard).setOnClickListener {
            launchRealmeSetupWizard()
        }

        findViewById<Button>(R.id.btnRunText).setOnClickListener {
            val cmd = etCommand.text.toString().trim()
            if (cmd.isNotEmpty()) executeCommand(cmd)
        }

        findViewById<Button>(R.id.btnVoice).setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak English or Tanglish command...")
            }
            try {
                startActivityForResult(intent, REQ_SPEECH)
            } catch (e: Exception) {
                tvOutput.text = "Speech recognizer unavailable: ${e.message}"
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSetupDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun handleSetupDeepLink(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme == "tabagent" && data.host == "setup") {
            val imported = mutableListOf<String>()
            data.getQueryParameter("groq")?.let {
                ServiceLocator.prefs.groqKeysCsv = it
                imported.add("Groq")
            }
            data.getQueryParameter("cf_account")?.let {
                ServiceLocator.prefs.cfAccountId = it
            }
            data.getQueryParameter("cf_token")?.let {
                ServiceLocator.prefs.cfTokensCsv = it
                imported.add("Cloudflare")
            }
            (data.getQueryParameter("gemini") ?: data.getQueryParameter("key"))?.let {
                ServiceLocator.prefs.geminiKeysCsv = it
                imported.add("Gemini")
            }
            data.getQueryParameter("openrouter")?.let {
                ServiceLocator.prefs.openRouterKeysCsv = it
                imported.add("OpenRouter")
            }
            data.getQueryParameter("repo")?.let {
                ServiceLocator.prefs.githubRepo = it
            }
            if (imported.isNotEmpty()) {
                tvOutput.text = "Imported AI pool keys: ${imported.joinToString(", ")}"
            }
        }
    }

    private fun launchRealmeSetupWizard() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }
        startForegroundService(Intent(this, SetupOverlayService::class.java))
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun executeCommand(cmd: String) {
        val start = System.currentTimeMillis()
        val offline = ServiceLocator.offlineRouter.tryHandle(cmd)
        if (offline.handled) {
            val ms = System.currentTimeMillis() - start
            ServiceLocator.db.logAction("TIER_0", cmd, offline.reply)
                        tvOutput.text = "[Tier 0 · ${ms}ms · ₹0]\n${offline.reply}"
            
            refreshStatus()
            return
        }

        tvOutput.text = "Routing via ₹0 Multi-Key Failover Pool..."
        scope.launch {
            val res = ServiceLocator.geminiClient.ask(cmd)
            val ms = System.currentTimeMillis() - start
            ServiceLocator.db.logAction("TIER_2_${res.provider}", cmd, res.text)
                        tvOutput.text = "[${res.provider} · ${ms}ms]\n${res.text}"
            
            refreshStatus()
        }
    }

    private fun refreshStatus() {
        val a11yOk = TabAgentAccessibilityService.instance != null
        val overlayOk = Settings.canDrawOverlays(this)
        val keysOk = ServiceLocator.prefs.hasAnyAiKey()
        val dbKb = ServiceLocator.db.getDbSizeBytes() / 1024
        tvStatus.text = "A11y: ${if (a11yOk) "ON" else "OFF"} | Overlay: ${if (overlayOk) "ON" else "OFF"} | AI Pool: ${if (keysOk) "READY" else "NO KEYS"} | DB: ${dbKb} KB / 5120 KB"
    }

    @Deprecated("Framework Activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SPEECH && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                etCommand.setText(spoken)
                executeCommand(spoken)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
