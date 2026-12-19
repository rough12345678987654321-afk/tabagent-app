package com.tabagent.app.core

import android.content.Context
import com.tabagent.app.voice.OfflineCommandRouter

object ServiceLocator {
    lateinit var prefs: PrefsStore
        private set
    lateinit var db: TabAgentDbHelper
        private set
    lateinit var geminiClient: GeminiHttpClient
        private set
    lateinit var offlineRouter: OfflineCommandRouter
        private set

    fun init(context: Context) {
        val appCtx = context.applicationContext
        prefs = PrefsStore(appCtx)
        db = TabAgentDbHelper(appCtx)
        geminiClient = GeminiHttpClient(prefs)
        offlineRouter = OfflineCommandRouter(appCtx)
    }
}
