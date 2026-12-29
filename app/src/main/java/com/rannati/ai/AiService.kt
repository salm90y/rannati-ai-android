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
    val whatsappMessage: String,
    val source: String,
    val isLiveAi: Boolean,
    val twilioStatus: String? = null
)

data class ConnectionCheckResult(
    val ok: Boolean,
    val message: String
)

object AiService {

    /**
     * اختبار مفتاح Gemini API مباشرة من التطبيق حتى يتأكد المستخدم أن التفعيل حقيقي 100%
     */
    suspend fun testGeminiKey(apiKey: String): ConnectionCheckResult = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isBlank()) {
            return@withContext ConnectionCheckResult(false, "أدخل مفتاح Gemini API أولاً")
        }
        runCatching {
            val body = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", "گلي: هلا بيك، التفعيل شغال وتمام التمام! (بلهجة عراقية دارجة فقط)")
                            )
                        )
                    )
                )
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key"
            val resp = postJson(url, body)
            val text = resp.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
            if (!text.isNullOrBlank()) {
                ConnectionCheckResult(true, "مفعّل بنجاح: $text")
            } else {
                ConnectionCheckResult(false, "المفتاح لم يرجع نصاً — تأكد من صلاحيته")
            }
        }.getOrElse { err ->
            ConnectionCheckResult(false, "فشل الاتصال: ${err.message?.take(120)}")
        }
    }

    /**
     * اختبار رابط الخادم (Twilio + رابط المكالمة الحية)
     */
    suspend fun testBackendUrl(baseUrl: String): ConnectionCheckResult = withContext(Dispatchers.IO) {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) {
            return@withContext ConnectionCheckResult(false, "أدخل رابط الخادم أولاً")
        }
        runCatching {
            val conn = (URL("$clean/api/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            val text = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            val obj = JSONObject(text)
            val twilioOk = obj.optBoolean("twilio_configured", false)
            val geminiOk = obj.optBoolean("gemini_configured", false)
            ConnectionCheckResult(
                true,
                "الخادم شغال • Gemini: ${if (geminiOk) "مفعّل" else "غير مضبوط"} • Twilio: ${if (twilioOk) "مفعّل" else "غير مضبوط"}"
            )
        }.getOrElse { err ->
            ConnectionCheckResult(false, "تعذر الوصول للخادم: ${err.message?.take(100)}")
        }
    }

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
                    put("friend_name", friend.name)
                    put("friend_phone", friend.phone)
                    put("friend_relation", friend.relation)
                    put("friend_tone", friend.tone)
                    put("friend_notes", friend.notes)
                    put("owner_name", settings.ownerName)
                    put("instruction", instruction)
                    put("mode", mode.key)
                }
                val resp = postJson("$baseUrl/api/calls/start", payload)
                val twilioObj = resp.optJSONObject("twilio")
                val twilioMsg = when {
                    twilioObj == null -> null
                    twilioObj.optBoolean("started", false) -> "تم بدء الاتصال الهاتفي الحقيقي (SID: ${twilioObj.optString("call_sid").take(10)}...)"
                    else -> twilioObj.optString("reason", "تعذر الاتصال عبر Twilio")
                }
                val opening = resp.optString("opening_line")
                StartCallResult(
                    sessionId = resp.optString("session_id", randomSessionId()),
                    openingLine = opening,
                    callLink = resp.optString("call_link", "$baseUrl/call/live"),
                    whatsappMessage = opening,
                    source = if (mode == CallMode.TWILIO) "Twilio + Gemini عراقي" else "خادم رَنّتي + Gemini",
                    isLiveAi = true,
                    twilioStatus = twilioMsg
                )
            }.getOrNull()
            if (backendResult != null && backendResult.openingLine.isNotBlank()) {
                return@withContext backendResult
            }
        }

        val sessionId = randomSessionId()
        val callLink = if (baseUrl.isNotBlank()) "$baseUrl/call/$sessionId" else ""

        if (settings.geminiApiKey.isNotBlank()) {
            val geminiLine = callGeminiIraqi(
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
                    whatsappMessage = geminiLine,
                    source = "Gemini 2.5 • عراقي دارج",
                    isLiveAi = true,
                    twilioStatus = if (mode == CallMode.TWILIO) "لتشغيل اتصال رقم Twilio حقيقي أضف رابط الخادم (backend) في الإعدادات." else null
                )
            }
        }

        val fallback = localIraqiOpening(settings.ownerName, friend, instruction)
        StartCallResult(
            sessionId = sessionId,
            openingLine = fallback,
            callLink = callLink,
            whatsappMessage = fallback,
            source = "وضع تجريبي (أضف مفتاح Gemini)",
            isLiveAi = false,
            twilioStatus = if (mode == CallMode.TWILIO) "Twilio غير مربوط — أضف رابط الخادم في الإعدادات." else null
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
    ): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val baseUrl = settings.backendUrl.trim().trimEnd('/')
        if (baseUrl.isNotBlank()) {
            val backendReply = runCatching {
                val payload = JSONObject().put("text", friendText)
                val resp = postJson("$baseUrl/api/calls/$sessionId/reply", payload)
                resp.optString("reply")
            }.getOrNull()
            if (!backendReply.isNullOrBlank()) return@withContext (backendReply to true)
        }

        if (settings.geminiApiKey.isNotBlank()) {
            val geminiReply = callGeminiIraqi(
                apiKey = settings.geminiApiKey.trim(),
                ownerName = settings.ownerName,
                friend = friend,
                instruction = instruction,
                history = history,
                whispers = whispers
            )
            if (!geminiReply.isNullOrBlank()) return@withContext (geminiReply to true)
        }

        localIraqiReply(settings.ownerName, friend, friendText, whispers) to false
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

    /**
     * Prompt مخصص بدقة عالية جداً للهجة العراقية البغدادية الدارجة الطبيعية بلا فصحى جامدة أو أخطاء.
     */
    private fun callGeminiIraqi(
        apiKey: String,
        ownerName: String,
        friend: Friend,
        instruction: String,
        history: List<ChatMessage>,
        whispers: List<String>
    ): String? = runCatching {
        val transcript = history.filter { it.role != MessageRole.WHISPER }
            .takeLast(12)
            .joinToString("\n") { msg ->
                val who = if (msg.role == MessageRole.AGENT) "الوكيل" else friend.name
                "$who: ${msg.text}"
            }.ifBlank { "(بداية المكالمة — الصديق بعد ما حچى)" }

        val whisperBlock = if (whispers.isNotEmpty()) {
            "\nتوجيهات خفية عاجلة من $ownerName (ادمجها بالكلام الجاي فوراً وبلباقة):\n" +
                whispers.joinToString("\n") { "- $it" }
        } else ""

        val prompt = """
أنت وكيل اتصال صوتي ذكي جداً تحچي بالنيابة عن "$ownerName".
تتكلم الآن وية:
- الاسم: ${friend.name}
- العلاقة: ${friend.relation}
- الأسلوب المطلوب: ${friend.tone}
- ملاحظات شخصية: ${friend.notes}

المطلوب منك توصله بدقة:
"$instruction"$whisperBlock

سجل الحوار لحد هسة:
$transcript

قواعد صارمة جداً للهجة العراقية الدارجة (البغدادية الطبيعية):
1. احچي باللهجة العراقية الدارجة الحقيقية 100% — مثل شاب عراقي ذكي ولبق، مو فصحى رسمية ومو لهجة خليجية أو مصرية.
2. استخدم مفردات عراقية طبيعية بمكانها الصحيح فقط مثل: (شلونك، عيني، خوية، گلي، اگلك، هسة، باچر، يفرغ، وياك، دگول، عاشت إيدك، ماكو مشكلة، تمام). لا تبالغ بتكرار نفس الكلمة.
3. إذا العلاقة رسمية ("رسمي" أو "زميل عمل")، خفف الدارج وخلي الكلام عراقي مهذب ولطيف (مثلاً: "شلونك أستاذ"، "ممنونك"، "إذا مناسب إلك").
4. التزم بدقة تامة بالمعلومات والوقت والمكان المذكور في طلب $ownerName ولا تألف تفاصيل من عندك.
5. لا تكتب جمل طويلة — جملة أو جملتين قصيرات ومفهومات للمكالمة الصوتية أو الواتساب.
6. في بداية المكالمة فقط، عرّف عن نفسك بسرعة إنك مساعد $ownerName الذكي.
7. لا تستخدم إيموجي أو نجوم أو تنسيق ماركداون أو قوسين. اكتب الجملة المنطوقة فقط.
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
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.7)
                    put("maxOutputTokens", 180)
                }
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

    private fun localIraqiOpening(ownerName: String, friend: Friend, instruction: String): String {
        val first = friend.name.substringBefore(" ")
        return if (friend.tone.contains("رسمي")) {
            "السلام عليكم أستاذ $first، وياك المساعد الذكي لـ $ownerName. طلب مني أوصلك شغلة سريعة: $instruction. إذا يناسبك ردلي خبر حتى أبلّغه."
        } else {
            "هلا $first شلونك عيني؟ آني المساعد الذكي مال $ownerName. گلي أوصلك هذا الموضوع: $instruction. گلي شنو رأيك ويناسبك؟"
        }
    }

    private fun localIraqiReply(
        ownerName: String,
        friend: Friend,
        friendText: String,
        whispers: List<String>
    ): String {
        val first = friend.name.substringBefore(" ")
        val whisperTail = whispers.lastOrNull()?.let { " وهم گلي أذكّرك: $it." } ?: ""
        return when {
            Regex("تمام|موافق|نعم|أكيد|ممتاز|جاي|ماشي|اوك").containsMatchIn(friendText) ->
                "عاشت إيدك $first، هسة أبلّغ $ownerName إنك موافق.$whisperTail كل الهلا بيك!"
            Regex("آسف|مشغول|باجر|باچر|ما أكدر|ما اكدر|ما اگدر|لا").containsMatchIn(friendText) ->
                "ماكو أي مشكلة $first، چا أبلّغ $ownerName نخليها غير وقت يناسبك؟$whisperTail"
            else ->
                "وصلتني فكرتك $first، راح أوصل كلامك لـ $ownerName بالضبط.$whisperTail"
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
