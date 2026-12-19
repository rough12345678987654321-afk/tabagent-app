package com.tabagent.app

import android.app.Application
import android.content.Intent
import com.tabagent.app.core.ServiceLocator
import com.tabagent.app.ui.CrashHandlerActivity
import kotlin.system.exitProcess

class TabAgentApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        installZeroTokenCrashHandler()
    }

    private fun installZeroTokenCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val intent = Intent(this, CrashHandlerActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra("stacktrace", throwable.stackTraceToString().take(3500))
                }
                startActivity(intent)
                Thread.sleep(200)
            } catch (_: Throwable) {
                defaultHandler?.uncaughtException(thread, throwable)
            }
            exitProcess(2)
        }
    }
}
