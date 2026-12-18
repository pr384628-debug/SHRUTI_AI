package com.shrutiai.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Direct Gemini REST integration for development/testing. Keep API keys private; a backend proxy is safer for production. */
object GeminiService {
    suspend fun reply(apiKey: String, prompt: String): String = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" +
                java.net.URLEncoder.encode(apiKey.trim(), "UTF-8")
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val body = JSONObject().put("contents", org.json.JSONArray().put(
                JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))
            )).toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = try { JSONObject(response).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }
                "Gemini error ($status): ${message ?: "Please check your API key and internet connection."}"
            } else {
                val json = JSONObject(response)
                json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                    ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                    ?.takeIf { !it.isNullOrBlank() } ?: "Gemini returned an empty response. Please try again."
            }
        } catch (e: Exception) {
            "Could not connect to Gemini: ${e.localizedMessage ?: "Network error"}"
        } finally { connection?.disconnect() }
    }
}
