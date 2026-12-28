package com.rannati.ai

import org.json.JSONArray
import org.json.JSONObject

enum class CallMode(val key: String, val label: String) {
    FREE_LINK("webrtc_free", "رابط مجاني 100%"),
    TWILIO("twilio", "رقم Twilio تجريبي")
}

data class Friend(
    val id: String,
    val name: String,
    val phone: String,
    val relation: String,
    val tone: String,
    val notes: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("phone", phone)
        put("relation", relation)
        put("tone", tone)
        put("notes", notes)
    }

    companion object {
        fun fromJson(obj: JSONObject): Friend = Friend(
            id = obj.optString("id"),
            name = obj.optString("name"),
            phone = obj.optString("phone"),
            relation = obj.optString("relation", "صديق"),
            tone = obj.optString("tone", "عراقي ودي وطبيعي"),
            notes = obj.optString("notes", "")
        )
    }
}

enum class MessageRole(val key: String) {
    AGENT("agent"),
    FRIEND("friend"),
    WHISPER("whisper")
}

data class ChatMessage(
    val role: MessageRole,
    val text: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("role", role.key)
        put("text", text)
    }

    companion object {
        fun fromJson(obj: JSONObject): ChatMessage = ChatMessage(
            role = when (obj.optString("role")) {
                "friend" -> MessageRole.FRIEND
                "whisper" -> MessageRole.WHISPER
                else -> MessageRole.AGENT
            },
            text = obj.optString("text")
        )
    }
}

data class CallRecord(
    val id: String,
    val friendName: String,
    val friendPhone: String,
    val instruction: String,
    val modeLabel: String,
    val status: String,
    val timestamp: String,
    val whispersCount: Int,
    val transcript: List<ChatMessage>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("friendName", friendName)
        put("friendPhone", friendPhone)
        put("instruction", instruction)
        put("modeLabel", modeLabel)
        put("status", status)
        put("timestamp", timestamp)
        put("whispersCount", whispersCount)
        put("transcript", JSONArray().apply {
            transcript.forEach { put(it.toJson()) }
        })
    }

    companion object {
        fun fromJson(obj: JSONObject): CallRecord {
            val arr = obj.optJSONArray("transcript") ?: JSONArray()
            val msgs = buildList {
                for (i in 0 until arr.length()) {
                    add(ChatMessage.fromJson(arr.getJSONObject(i)))
                }
            }
            return CallRecord(
                id = obj.optString("id"),
                friendName = obj.optString("friendName"),
                friendPhone = obj.optString("friendPhone"),
                instruction = obj.optString("instruction"),
                modeLabel = obj.optString("modeLabel"),
                status = obj.optString("status"),
                timestamp = obj.optString("timestamp"),
                whispersCount = obj.optInt("whispersCount", 0),
                transcript = msgs
            )
        }
    }
}

data class AppSettings(
    val ownerName: String = "أحمد",
    val geminiApiKey: String = "",
    val backendUrl: String = "",
    val voiceEnabled: Boolean = true,
    val darkTheme: Boolean = true
)
