package com.rannati.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class StartCallResult(
    val sessionId: String,
    val openingLine: String,
    val callLink: String,
    val source: String
)

object AiService {

    suspend fun startCall(
        friend: Friend,
        instruction: String,
        mode: CallMode,
        settings: AppSettings
    ): StartCallResult = withContext(Dispatchers.IO) {
        val baseUrl = settings.backendUrl.trim().trimEnd('/')
        if (baseUrl.isNotBlank()) {
            val backendResult = runCatching {
                val payload = JSONObject().apply {
                    put("friend_id", friend.id)
                    put("instruction", instruction)
                    put("mode", mode.key)
                }
                val resp = postJson("$baseUrl/api/calls/start", payload)
                StartCallResult(
                    sessionId = resp.optString("session_id", randomSessionId()),
                    openingLine = resp.optString("opening_line"),
                    callLink = resp.optString("call_link", "$baseUrl/call/live"),
                    source = "خادم رَنّتي الذكية"
                )
            }.getOrNull()
            if (backendResult != null && backendResult.openingLine.isNotBlank()) {
                return@withContext backendResult
            }
        }

        val sessionId = randomSessionId()
        val callLink = if (baseUrl.isNotBlank()) {
            "$baseUrl/call/$sessionId"
        } else {
            "https://rannati.app/call/$sessionId"
        }

        if (settings.geminiApiKey.isNotBlank()) {
            val geminiLine = callGemini(
                apiKey = settings.geminiApiKey.trim(),
                ownerName = settings.ownerName,
                friend = friend,
                instruction = instruction,
                history = emptyList(),
                whispers = emptyList()
            )
            if (!geminiLine.isNullOrBlank()) {
                return@withContext StartCallResult(
                    sessionId = sessionId,
                    openingLine = geminiLine,
                    callLink = callLink,
                    source = "Gemini المباشر"
                )
            }
        }

        StartCallResult(
            sessionId = sessionId,
            openingLine = offlineOpening(settings.ownerName, friend, instruction),
            callLink = callLink,
            source = "الذكاء المحلي"
        )
    }

    suspend fun generateReply(
        sessionId: String,
        friend: Friend,
        instruction: String,
        friendText: String,
        history: List<ChatMessage>,
        whispers: List<String>,
        settings: AppSettings
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = settings.backendUrl.trim().trimEnd('/')
        if (baseUrl.isNotBlank()) {
            val backendReply = runCatching {
                val payload = JSONObject().put("text", friendText)
                val resp = postJson("$baseUrl/api/calls/$sessionId/reply", payload)
                resp.optString("reply")
            }.getOrNull()
            if (!backendReply.isNullOrBlank()) return@withContext backendReply
        }

        if (settings.geminiApiKey.isNotBlank()) {
            val geminiReply = callGemini(
                apiKey = settings.geminiApiKey.trim(),
                ownerName = settings.ownerName,
                friend = friend,
                instruction = instruction,
                history = history,
                whispers = whispers
            )
            if (!geminiReply.isNullOrBlank()) return@withContext geminiReply
        }

        offlineReply(settings.ownerName, friend, friendText, whispers)
    }

    suspend fun pushWhisper(
        sessionId: String,
        note: String,
        settings: AppSettings
    ) = withContext(Dispatchers.IO) {
        val baseUrl = settings.backendUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) return@withContext
        runCatching {
            val payload = JSONObject().put("note", note)
            postJson("$baseUrl/api/calls/$sessionId/whisper", payload)
        }
    }

    private fun callGemini(
        apiKey: String,
        ownerName: String,
        friend: Friend,
        instruction: String,
        history: List<ChatMessage>,
        whispers: List<String>
    ): String? = runCatching {
        val transcript = history.filter { it.role != MessageRole.WHISPER }
            .takeLast(10)
            .joinToString("\n") { msg ->
                val who = if (msg.role == MessageRole.AGENT) "الوكيل" else friend.name
                "$who: ${msg.text}"
            }.ifBlank { "(بداية المكالمة — لم يتكلم الصديق بعد)" }

        val whisperBlock = if (whispers.isNotEmpty()) {
            "\nتوجيهات خفية عاجلة من $ownerName (ادمجها بلباقة فوراً):\n" +
                whispers.joinToString("\n") { "- $it" }
        } else ""

        val prompt = """
أنت وكيل اتصال صوتي شخصي ذكي جداً ولبق تتحدث نيابةً عن "$ownerName".
تتكلم الآن مع:
- الاسم: ${friend.name}
- العلاقة: ${friend.relation}
- الأسلوب المطلوب: ${friend.tone}
- ملاحظات: ${friend.notes}

المهمة الدقيقة: "$instruction"$whisperBlock

سجل المكالمة:
$transcript

قواعد:
1. رد بجملة أو جملتين طبيعيتين مناسبتين لمكالمة صوتية.
2. لا تستخدم إيموجي أو تنسيق ماركداون.
3. التزم بدقة بتعليمات $ownerName ولا تخترع وعوداً.
اكتب رد الوكيل فقط:
        """.trimIndent()

        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val resp = postJson(url, body)
        resp.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
    }.getOrNull()

    private fun offlineOpening(ownerName: String, friend: Friend, instruction: String): String {
        val first = friend.name.substringBefore(" ")
        val intro = if (friend.tone.contains("رسمي")) {
            "أهلاً أستاذ $first، معك المساعد الذكي الشخصي لـ $ownerName."
        } else {
            "هلا $first، شلونك؟ آني الوكيل الذكي الخاص بـ $ownerName."
        }
        return "$intro طلب مني أوصلك هالشي بدقة: $instruction شنو رأيك ويناسبك؟"
    }

    private fun offlineReply(
        ownerName: String,
        friend: Friend,
        friendText: String,
        whispers: List<String>
    ): String {
        val first = friend.name.substringBefore(" ")
        val whisperTail = whispers.lastOrNull()?.let { " وبالمناسبة طلب مني أذكّرك: $it." } ?: ""
        return when {
            Regex("تمام|موافق|نعم|أكيد|ممتاز|جاي|ماشي").containsMatchIn(friendText) ->
                "ممتاز عاشت إيدك $first، راح أبلغ $ownerName فوراً بالتأكيد الدقيق.$whisperTail يومك سعيد!"
            Regex("آسف|مشغول|باجر|ما أكدر|ما اقدر|لا").containsMatchIn(friendText) ->
                "ولا يهمك $first، مفهوم تماماً. أبلغ $ownerName إنك مشغول اليوم ونرتب وقت بديل يناسبك؟$whisperTail"
            else ->
                "وصلت رسالتك بالضبط يا $first، راح أنقلها لـ $ownerName حرفياً وأرجع أتابع وياك.$whisperTail"
        }
    }

    private fun postJson(urlString: String, payload: JSONObject): JSONObject {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}: $text")
            }
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun randomSessionId(): String {
        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }
}
