package com.tabagent.app.core

import android.content.Context

class PrefsStore(context: Context) {
    private val sp = context.getSharedPreferences("tabagent_prefs", Context.MODE_PRIVATE)

    /** Comma-separated Groq API keys for 429 rotation (Primary Private Text). */
    var groqKeysCsv: String
        get() = sp.getString("groq_keys", "") ?: ""
        set(value) = sp.edit().putString("groq_keys", value.trim()).apply()

    /** Cloudflare Workers AI Account ID + comma-separated API tokens (Private Backup). */
    var cfAccountId: String
        get() = sp.getString("cf_account_id", "") ?: ""
        set(value) = sp.edit().putString("cf_account_id", value.trim()).apply()

    var cfTokensCsv: String
        get() = sp.getString("cf_tokens", "") ?: ""
        set(value) = sp.edit().putString("cf_tokens", value.trim()).apply()

    /** Comma-separated Google AI Studio keys for 429 rotation (Multimodal / Vision + Fallback). */
    var geminiKeysCsv: String
        get() = sp.getString("gemini_api_key", "") ?: ""
        set(value) = sp.edit().putString("gemini_api_key", value.trim()).apply()

    /** Comma-separated OpenRouter keys for :free overflow. */
    var openRouterKeysCsv: String
        get() = sp.getString("openrouter_keys", "") ?: ""
        set(value) = sp.edit().putString("openrouter_keys", value.trim()).apply()

    var githubRepo: String
        get() = sp.getString("github_repo", "YOUR_USER/tabagent-app") ?: "YOUR_USER/tabagent-app"
        set(value) = sp.edit().putString("github_repo", value.trim()).apply()

    fun parseKeys(csv: String): List<String> =
        csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun hasAnyAiKey(): Boolean =
        parseKeys(groqKeysCsv).isNotEmpty() ||
            (cfAccountId.isNotBlank() && parseKeys(cfTokensCsv).isNotEmpty()) ||
            parseKeys(geminiKeysCsv).isNotEmpty() ||
            parseKeys(openRouterKeysCsv).isNotEmpty()
}
