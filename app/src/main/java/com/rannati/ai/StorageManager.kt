package com.rannati.ai

import android.content.Context
import org.json.JSONArray

class StorageManager(context: Context) {
    private val prefs = context.getSharedPreferences("rannati_ai_prefs", Context.MODE_PRIVATE)

    fun loadFriends(): List<Friend> {
        val raw = prefs.getString("friends_json", null)
        if (raw.isNullOrBlank()) return defaultFriends()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(Friend.fromJson(arr.getJSONObject(i)))
                }
            }
        }.getOrElse { defaultFriends() }
    }

    fun saveFriends(friends: List<Friend>) {
        val arr = JSONArray()
        friends.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("friends_json", arr.toString()).apply()
    }

    fun loadHistory(): List<CallRecord> {
        val raw = prefs.getString("history_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(CallRecord.fromJson(arr.getJSONObject(i)))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(records: List<CallRecord>) {
        val arr = JSONArray()
        records.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }

    fun loadSettings(): AppSettings = AppSettings(
        ownerName = prefs.getString("owner_name", "أحمد") ?: "أحمد",
        geminiApiKey = prefs.getString("gemini_api_key", "") ?: "",
        backendUrl = prefs.getString("backend_url", "") ?: "",
        voiceEnabled = prefs.getBoolean("voice_enabled", true),
        darkTheme = prefs.getBoolean("dark_theme", true)
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString("owner_name", settings.ownerName)
            .putString("gemini_api_key", settings.geminiApiKey)
            .putString("backend_url", settings.backendUrl)
            .putBoolean("voice_enabled", settings.voiceEnabled)
            .putBoolean("dark_theme", settings.darkTheme)
            .apply()
    }

    private fun defaultFriends(): List<Friend> = listOf(
        Friend(
            id = "ali",
            name = "علي حسن",
            phone = "+9647700000001",
            relation = "صديق مقرب",
            tone = "عراقي ودي وخفيف الظل",
            notes = "يتأخر عادةً 10 دقائق عن الموعد ويحب القهوة"
        ),
        Friend(
            id = "omar",
            name = "عمر خالد",
            phone = "+9647800000002",
            relation = "زميل عمل",
            tone = "رسمي لطيف ومباشر",
            notes = "يفضل الرسائل المختصرة والمواعيد المحددة بالوقت"
        ),
        Friend(
            id = "noor",
            name = "نور الدين",
            phone = "+9647500000003",
            relation = "صديق دراسة",
            tone = "متوازن ومرح",
            notes = "يتجاوب بسرعة بعد الساعة 6 مساءً"
        )
    )
}
