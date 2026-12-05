package com.palan.hisaab.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.palan.hisaab.data.AiProvider
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.HisaabSettings
import com.palan.hisaab.data.entity.TransactionType
import com.palan.hisaab.ui.common.CATEGORY_STYLES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

/** What the reader found on a bill. Any field can be null when it wasn't legible. */
data class BillDetails(
    val type: TransactionType?,
    val amountMinor: Long?,
    val description: String?,
    val dateMillis: Long?,
    val category: String?
)

/**
 * Optional bill reading through the user's own Claude or OpenAI key. The photo is sent only to the
 * chosen provider, only when the user asks for it (or has switched on auto-read), and what comes
 * back is only ever a suggestion: manual reads fill the form for the user to check, and automatic
 * reads are flagged "check details" until the user opens them.
 */
object AiBillReader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val PROMPT = """
        You read photos of bills, receipts, invoices and payment screenshots for a personal ledger.
        Reply with ONLY a JSON object, no other text:
        {"amount": <total paid, number in rupees, no symbol>, "merchant": "<shop or person, short>", "date": "<YYYY-MM-DD or null>", "category": "<one of: ${CATEGORY_STYLES.joinToString(", ") { it.name }}, or null>", "direction": "<spent or received>"}
        Use null for anything you cannot read clearly. Never guess an amount.
    """.trimIndent()

    fun isConfigured(settings: HisaabSettings): Boolean =
        settings.aiProvider != AiProvider.OFF && settings.aiApiKey.isNotBlank()

    /** Reads one stored bill photo. Runs on the IO dispatcher. */
    suspend fun read(context: Context, settings: HisaabSettings, photoName: String): Result<BillDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val image = BillPhotos.toBase64Jpeg(context, photoName) ?: error("Couldn't open the photo")
            val model = settings.aiModel.ifBlank { settings.aiProvider.defaultModel }
            val text = when (settings.aiProvider) {
                AiProvider.CLAUDE -> callClaude(settings.aiApiKey, model, image)
                AiProvider.OPENAI -> callOpenAi(settings.aiApiKey, model, image)
                AiProvider.OFF -> error("AI bill reader is switched off in Settings")
            }
            parseBillJson(text) ?: error("The reply didn't contain readable bill details")
        }
    }

    /**
     * After a photo-only entry is saved: if auto-read is on, read it in the background and fill the
     * transaction in (flagged "check details"). Quietly does nothing when AI isn't set up.
     */
    fun autoFill(context: Context, repository: HisaabRepository, settings: HisaabSettings, transactionId: Long) {
        if (!isConfigured(settings) || !settings.aiAutoFill) return
        val appContext = context.applicationContext
        scope.launch {
            val photo = repository.getTransaction(transactionId)?.photoPath ?: return@launch
            read(appContext, settings, photo)
                .onSuccess { d ->
                    val applied = repository.applyAiBillDetails(transactionId, d.type, d.amountMinor, d.description, d.dateMillis, d.category)
                    toast(appContext, if (applied) "Bill read — please check the details" else "Couldn't find an amount on that bill")
                }
                .onFailure { toast(appContext, "Couldn't read the bill: ${it.message ?: "unknown error"}") }
        }
    }

    private fun toast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, message, Toast.LENGTH_LONG).show() }
    }

    private fun callClaude(key: String, model: String, imageBase64: String): String {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 400)
            .put("messages", org.json.JSONArray().put(JSONObject()
                .put("role", "user")
                .put("content", org.json.JSONArray()
                    .put(JSONObject().put("type", "image").put("source", JSONObject()
                        .put("type", "base64").put("media_type", "image/jpeg").put("data", imageBase64)))
                    .put(JSONObject().put("type", "text").put("text", PROMPT)))))
        val response = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body.toString()
        )
        val content = JSONObject(response).getJSONArray("content")
        return (0 until content.length()).map { content.getJSONObject(it) }.firstOrNull { it.optString("type") == "text" }?.optString("text").orEmpty()
    }

    private fun callOpenAi(key: String, model: String, imageBase64: String): String {
        val body = JSONObject()
            .put("model", model)
            .put("messages", org.json.JSONArray().put(JSONObject()
                .put("role", "user")
                .put("content", org.json.JSONArray()
                    .put(JSONObject().put("type", "text").put("text", PROMPT))
                    .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64"))))))
        val response = post("https://api.openai.com/v1/chat/completions", mapOf("Authorization" to "Bearer $key"), body.toString())
        return JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
    }

    private fun post(url: String, headers: Map<String, String>, body: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val reason = runCatching { JSONObject(text).getJSONObject("error").optString("message") }.getOrNull()
                error(
                    when (code) {
                        401, 403 -> "the API key was rejected (check it in Settings)"
                        429 -> "rate limit or quota reached"
                        else -> reason?.takeIf { it.isNotBlank() } ?: "server error $code"
                    }
                )
            }
            return text
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Parses the model's reply. Tolerant of code fences or stray words around the JSON object; returns
 * null when there is no object or nothing usable in it. Amounts are rupees → paise; a category is
 * kept only if it is one of the app's own, so a made-up one never reaches the ledger.
 */
internal fun parseBillJson(raw: String): BillDetails? {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    val json = runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull() ?: return null
    val amountMinor = if (json.isNull("amount")) null else runCatching {
        BigDecimal(json.get("amount").toString().replace(",", "").trim()).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }.getOrNull()?.takeIf { it > 0 }
    val description = json.optString("merchant").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }
    val date = json.optString("date").takeIf { it.isNotBlank() && !it.equals("null", true) }?.let {
        runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(it)?.time }.getOrNull()
    }
    val category = json.optString("category").trim().let { c -> CATEGORY_STYLES.firstOrNull { it.name.equals(c, ignoreCase = true) }?.name }
    val type = when (json.optString("direction").trim().lowercase()) {
        "received" -> TransactionType.RECEIVED
        "spent" -> TransactionType.SPENT
        else -> null
    }
    if (amountMinor == null && description == null && date == null) return null
    return BillDetails(type, amountMinor, description, date, category)
}
