package com.tabagent.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Zero-OkHttp HttpURLConnection AI router implementing the ₹0 Multi-Key 429 Failover Pool:
 *  1. Groq (Primary Private Text — multi-key 429 rotation)
 *  2. Cloudflare Workers AI (Private Backup — multi-token 429 rotation)
 *  3. Google AI Studio / Gemini (Multimodal/Vision primary + Text fallback — multi-key 429 rotation)
 *  4. OpenRouter :free (Public Overflow — multi-key 429 rotation)
 *
 * Also exposes a MultiStageTaskQueue helper (10-step budget per stage) for compound commands.
 */
class GeminiHttpClient(
    private val prefs: PrefsStore,
    val taskQueue: MultiStageTaskQueue = DefaultMultiStageTaskQueue()
) {

    data class AiResponse(
        val provider: String,
        val text: String,
        val ok: Boolean
    )

    private data class HttpResult(val code: Int, val body: String)

    private val systemInstruction =
        "You are TabAgent on an Android tablet. Reply concisely in <= 2 sentences."

    /**
     * Routes text or multimodal requests through the ₹0 Multi-Key 429 Failover Pool.
     * - If [imageBase64Webp] is provided, starts with Google AI Studio (multimodal/vision).
     * - For text-only requests: Groq -> Cloudflare Workers AI -> Google AI Studio -> OpenRouter :free.
     * - If [isPrivate] is true, skips OpenRouter :free overflow to protect private content.
     */
    suspend fun ask(
        prompt: String,
        imageBase64Webp: String? = null,
        isPrivate: Boolean = false
    ): AiResponse = withContext(Dispatchers.IO) {
        if (!prefs.hasAnyAiKey()) {
            return@withContext AiResponse(
                provider = "NONE",
                text = "No AI keys set. Import via tabagent://setup?groq=...&cf_account=...&cf_token=...&gemini=...&openrouter=...",
                ok = false
            )
        }

        val errors = mutableListOf<String>()

        // Vision / Multimodal path goes straight to Google AI Studio pool
        if (!imageBase64Webp.isNullOrBlank()) {
            tryGeminiPool(prompt, imageBase64Webp, errors)?.let { return@withContext it }
            return@withContext AiResponse("NONE", "Vision failover exhausted: ${errors.joinToString(" | ")}", false)
        }

        // 1. Groq (Primary Private Text)
        tryGroqPool(prompt, errors)?.let { return@withContext it }

        // 2. Cloudflare Workers AI (Private Backup)
        tryCloudflarePool(prompt, errors)?.let { return@withContext it }

        // 3. Google AI Studio / Gemini (Multimodal & Text Fallback)
        tryGeminiPool(prompt, null, errors)?.let { return@withContext it }

        // 4. OpenRouter :free (Overflow for non-private tasks)
        if (!isPrivate) {
            tryOpenRouterPool(prompt, errors)?.let { return@withContext it }
        }

        AiResponse(
            provider = "NONE",
            text = "All ₹0 failover providers exhausted: ${errors.joinToString(" | ").take(260)}",
            ok = false
        )
    }

    /** Convenience wrapper for Sprint 1 single-turn calls. */
    suspend fun askGemini(prompt: String): String {
        val res = ask(prompt)
        return if (res.ok) "[${res.provider}] ${res.text}" else res.text
    }

    private fun tryGroqPool(prompt: String, errors: MutableList<String>): AiResponse? {
        val keys = prefs.parseKeys(prefs.groqKeysCsv)
        if (keys.isEmpty()) return null
        val url = "https://api.groq.com/openai/v1/chat/completions"
        val payload = buildOpenAiPayload("llama-3.3-70b-versatile", prompt)

        for ((idx, key) in keys.withIndex()) {
            val res = postJson(url, payload, mapOf("Authorization" to "Bearer $key"))
            if (res.code in 200..299) {
                parseOpenAiText(res.body)?.let { return AiResponse("Groq#${idx + 1}", it, true) }
            }
            errors.add("Groq#${idx + 1}:${res.code}")
            if (res.code != 429 && res.code !in 500..599) break
        }
        return null
    }

    private fun tryCloudflarePool(prompt: String, errors: MutableList<String>): AiResponse? {
        val accountId = prefs.cfAccountId
        val tokens = prefs.parseKeys(prefs.cfTokensCsv)
        if (accountId.isBlank() || tokens.isEmpty()) return null

        val url = "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/@cf/meta/llama-3.1-8b-instruct-fast"
        val payload = JSONObject().apply {
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemInstruction))
                    .put(JSONObject().put("role", "user").put("content", prompt))
            )
        }.toString()

        for ((idx, token) in tokens.withIndex()) {
            val res = postJson(url, payload, mapOf("Authorization" to "Bearer $token"))
            if (res.code in 200..299) {
                try {
                    val text = JSONObject(res.body)
                        .getJSONObject("result")
                        .getString("response")
                        .trim()
                    if (text.isNotEmpty()) return AiResponse("Cloudflare#${idx + 1}", text, true)
                } catch (_: Exception) {
                    // Fall through to error log
                }
            }
            errors.add("CF#${idx + 1}:${res.code}")
            if (res.code != 429 && res.code !in 500..599) break
        }
        return null
    }

    private fun tryGeminiPool(
        prompt: String,
        imageBase64Webp: String?,
        errors: MutableList<String>
    ): AiResponse? {
        val keys = prefs.parseKeys(prefs.geminiKeysCsv)
        if (keys.isEmpty()) return null

                val parts = JSONArray().put(JSONObject().put("text", "$systemInstruction\n\n$prompt"))
                
        if (!imageBase64Webp.isNullOrBlank()) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/webp")
                        .put("data", imageBase64Webp)
                )
            )
        }
        val payload = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", parts))
        ).toString()

        for ((idx, key) in keys.withIndex()) {
            val url =
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent?key=$key"
            val res = postJson(url, payload, emptyMap())
            if (res.code in 200..299) {
                try {
                    val text = JSONObject(res.body)
                        .getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                        .trim()
                    if (text.isNotEmpty()) return AiResponse("Gemini#${idx + 1}", text, true)
                } catch (_: Exception) {
                    // Fall through to error log
                }
            }
            errors.add("Gemini#${idx + 1}:${res.code}")
            if (res.code != 429 && res.code !in 500..599) break
        }
        return null
    }

    private fun tryOpenRouterPool(prompt: String, errors: MutableList<String>): AiResponse? {
        val keys = prefs.parseKeys(prefs.openRouterKeysCsv)
        if (keys.isEmpty()) return null

        val url = "https://openrouter.ai/api/v1/chat/completions"
        val payload = buildOpenAiPayload("google/gemma-3-27b-it:free", prompt)

        for ((idx, key) in keys.withIndex()) {
            val res = postJson(
                url,
                payload,
                mapOf(
                    "Authorization" to "Bearer $key",
                    "HTTP-Referer" to "https://github.com/tabagent",
                    "X-Title" to "TabAgent"
                )
            )
            if (res.code in 200..299) {
                parseOpenAiText(res.body)?.let { return AiResponse("OpenRouter#${idx + 1}", it, true) }
            }
            errors.add("OR#${idx + 1}:${res.code}")
            if (res.code != 429 && res.code !in 500..599) break
        }
        return null
    }

    private fun buildOpenAiPayload(model: String, prompt: String): String =
        JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemInstruction))
                    .put(JSONObject().put("role", "user").put("content", prompt))
            )
        }.toString()

    private fun parseOpenAiText(raw: String): String? = try {
        JSONObject(raw)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
            .trim()
            .takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    private fun postJson(url: String, body: String, headers: Map<String, String>): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream)).use { it.readText() }
            } else {
                ""
            }
            HttpResult(code, text)
        } catch (e: Exception) {
            HttpResult(-1, e.message ?: "network_error")
        } finally {
            conn.disconnect()
        }
    }
}
