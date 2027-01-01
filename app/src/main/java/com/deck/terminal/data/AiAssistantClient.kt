package com.deck.terminal.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

enum class AiProvider(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresKey: Boolean
) {
    GEMINI("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash", true),
    OPENROUTER("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash", true),
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", true),
    GROQ("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", true),
    OLLAMA("ollama", "Ollama", "http://127.0.0.1:11434/v1", "qwen2.5-coder:7b", false);

    companion object {
        fun fromId(id: String?): AiProvider = entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

data class AiConfig(
    val providerId: String = AiProvider.GEMINI.id,
    val apiKey: String = "",
    val model: String = AiProvider.GEMINI.defaultModel,
    val baseUrl: String = AiProvider.GEMINI.defaultBaseUrl
) {
    val provider: AiProvider get() = AiProvider.fromId(providerId)
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val commands: List<String> = emptyList(),
    val isError: Boolean = false
)

class AiConfigRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AiConfig {
        val provider = AiProvider.fromId(prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.id))
        return AiConfig(
            providerId = provider.id,
            apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
            model = prefs.getString(KEY_MODEL, provider.defaultModel).orEmpty().ifBlank { provider.defaultModel },
            baseUrl = prefs.getString(KEY_BASE_URL, provider.defaultBaseUrl).orEmpty().ifBlank { provider.defaultBaseUrl }
        )
    }

    fun save(config: AiConfig) {
        prefs.edit()
            .putString(KEY_PROVIDER, config.providerId)
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_MODEL, config.model.trim())
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "deck_ai_prefs"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_BASE_URL = "base_url"
    }
}

private fun deckAiSystemPrompt(): String = if (DeckI18n.isRussian()) {
    "Ты встроенный AI-ассистент мобильного Linux-терминала Deck на Android (окружение Termux/apt/bash). " +
        "Отвечай кратко и по делу на русском языке. " +
        "Если задачу можно решить командой, обязательно оберни готовую команду в блок ```bash ... ``` без знака $ в начале строк. " +
        "Не используй sudo (в Termux нет root). При разборе ошибок сразу объясни причину в 1-2 предложениях и дай точную команду исправления."
} else {
    "You are the built-in AI assistant inside Deck, a mobile Linux terminal for Android (Termux/apt/bash environment). " +
        "Reply concisely and clearly in English. " +
        "Whenever a task can be solved with a shell command, wrap the ready-to-run command in a ```bash ... ``` block without leading $ prompts. " +
        "Never use sudo (there is no root in Termux). When debugging errors, explain the cause in 1-2 sentences and provide the exact fix command."
}

private val CODE_BLOCK_REGEX = Regex("""```(?:bash|sh|zsh|shell|console)?\s*\r?\n([\s\S]*?)```""", RegexOption.IGNORE_CASE)

fun extractShellCommands(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val seen = LinkedHashSet<String>()
    for (match in CODE_BLOCK_REGEX.findAll(text)) {
        val rawBlock = match.groupValues[1].trim()
        if (rawBlock.isEmpty()) continue
        val cleanedLines = rawBlock.lines()
            .map { line -> line.trimEnd() }
            .filter { it.isNotBlank() }
            .map { line -> if (line.startsWith("$ ")) line.removePrefix("$ ") else line }
        val cmd = cleanedLines.joinToString("\n").trim()
        if (cmd.isNotEmpty() && !cmd.startsWith("#")) seen.add(cmd)
    }
    return seen.toList()
}

fun sendAiPrompt(
    config: AiConfig,
    history: List<AiChatMessage>,
    userPrompt: String
): Result<String> = runCatching {
    val provider = config.provider
    val apiKey = config.apiKey.trim()
    val model = config.model.trim().ifBlank { provider.defaultModel }
    val baseUrl = config.baseUrl.trim().trimEnd('/').ifBlank { provider.defaultBaseUrl }

    if (provider.requiresKey && apiKey.isEmpty()) {
        error(
            tr(
                "Укажи API-ключ для ${provider.label} в настройках AI (кнопка ⚙ API сверху)",
                "Enter an API key for ${provider.label} in AI settings (⚙ API button above)"
            )
        )
    }

    val recent = history.filter { !it.isError }.takeLast(8)
    if (provider == AiProvider.GEMINI) {
        callGeminiApi(baseUrl, model, apiKey, recent, userPrompt)
    } else {
        callOpenAiCompatibleApi(baseUrl, model, apiKey, recent, userPrompt)
    }
}

private fun callGeminiApi(
    baseUrl: String,
    model: String,
    apiKey: String,
    recent: List<AiChatMessage>,
    userPrompt: String
): String {
    val encodedModel = URLEncoder.encode(model, "UTF-8")
    val endpoint = "$baseUrl/models/$encodedModel:generateContent"
    val contents = JSONArray()
    recent.forEach { msg ->
        contents.put(
            JSONObject()
                .put("role", if (msg.isUser) "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
        )
    }
    contents.put(
        JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
    )

    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", deckAiSystemPrompt()))))
        .put("contents", contents)
        .put("generationConfig", JSONObject().put("temperature", 0.2))

    val raw = postJson(endpoint = endpoint, headers = mapOf("x-goog-api-key" to apiKey), jsonBody = body.toString())
    val root = JSONObject(raw)
    val candidates = root.optJSONArray("candidates") ?: error(tr("Пустой ответ от Gemini", "Empty response from Gemini"))
    if (candidates.length() == 0) error(tr("Модель не вернула ответ", "Model returned no response"))
    val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
        ?: error(tr("Не удалось прочитать текст ответа Gemini", "Failed to read Gemini response text"))
    val sb = StringBuilder()
    for (i in 0 until parts.length()) {
        val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
        if (partText.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append("\n")
            sb.append(partText)
        }
    }
    return sb.toString().trim().ifEmpty { error(tr("Пустой текст ответа", "Empty response text")) }
}

private fun callOpenAiCompatibleApi(
    baseUrl: String,
    model: String,
    apiKey: String,
    recent: List<AiChatMessage>,
    userPrompt: String
): String {
    val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
    val messages = JSONArray()
    messages.put(JSONObject().put("role", "system").put("content", deckAiSystemPrompt()))
    recent.forEach { msg ->
        messages.put(
            JSONObject()
                .put("role", if (msg.isUser) "user" else "assistant")
                .put("content", msg.text)
        )
    }
    messages.put(JSONObject().put("role", "user").put("content", userPrompt))

    val body = JSONObject()
        .put("model", model)
        .put("temperature", 0.2)
        .put("messages", messages)

    val headers = LinkedHashMap<String, String>()
    if (apiKey.isNotEmpty()) headers["Authorization"] = "Bearer $apiKey"
    val raw = postJson(endpoint = endpoint, headers = headers, jsonBody = body.toString())
    val root = JSONObject(raw)
    val choices = root.optJSONArray("choices") ?: error(tr("Пустой ответ от API", "Empty API response"))
    if (choices.length() == 0) error(tr("Модель не вернула ответ", "Model returned no response"))
    val content = choices.getJSONObject(0).optJSONObject("message")?.optString("content").orEmpty().trim()
    return content.ifEmpty { error(tr("Пустой текст ответа", "Empty response text")) }
}

private fun postJson(endpoint: String, headers: Map<String, String>, jsonBody: String): String {
    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15_000
        readTimeout = 45_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
    }
    try {
        conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = if (stream != null) BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() } else ""
        if (code !in 200..299) {
            val apiMsg = runCatching {
                val errObj = JSONObject(text)
                errObj.optJSONObject("error")?.optString("message") ?: errObj.optString("message")
            }.getOrNull().orEmpty().trim()
            error(if (apiMsg.isNotEmpty()) "HTTP $code:$apiMsg" else tr("Ошибка HTTP $code", "HTTP error $code"))
        }
        return text
    } finally {
        conn.disconnect()
    }
}
