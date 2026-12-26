package com.dailyframe.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

data class ReflectionEntry(
    val dateKey: String,
    val question: String,
    val answer: String,
    val updatedAtMillis: Long
)

/**
 * Local-first Daily Reflection repository storing optional Q&A reflections
 * keyed by photo date per profile, with bilingual question rotation.
 */
class ReflectionRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val questionsEn = listOf(
        "How was your day?",
        "What made you smile today?",
        "What are you grateful for today?",
        "What would you like to remember about today?",
        "What was the best moment of your day?",
        "How are you feeling right now?",
        "What is one thing you learned today?",
        "What do you want to achieve tomorrow?",
        "Who brought good energy into your day?",
        "What small win are you proud of today?",
        "Describe today in one short sentence.",
        "What surprised you today?",
        "What helped you relax today?",
        "If today had a theme, what would it be?",
        "What inspired you today?",
        "What are you looking forward to next?"
    )

    private val questionsAr = listOf(
        "كيف كان يومك اليوم؟",
        "شو الشي اللي خلاك تبتسم اليوم؟",
        "لشو إنت ممتن اليوم؟",
        "شو بتحب تتذكّر عن هاليوم؟",
        "شو كانت أحلى لحظة بيومك؟",
        "كيف حاسس حالك هلأ؟",
        "شو شغلة وحدة تعلّمتها اليوم؟",
        "شو بتتمنى تحقّق بكرا؟",
        "مين أعطاك طاقة حلوة اليوم؟",
        "شو الإنجاز الصغير اللي فخور فيه اليوم؟",
        "اوصف يومك بجملة وحدة قصيرة.",
        "شو الشي اللي فاجأك اليوم؟",
        "شو اللي ساعدك ترتاح اليوم؟",
        "لو ليومك عنوان، شو بيكون؟",
        "شو الشي اللي ألهمك اليوم؟",
        "شو أكتر شي متحمّس إلو الفترة الجاية؟"
    )

    fun pickQuestionForToday(): String {
        val isArabic = Locale.getDefault().language.startsWith("ar")
        val pool = if (isArabic) questionsAr else questionsEn
        val recentRaw = prefs.getString(KEY_RECENT_QUESTIONS, "") ?: ""
        val recent = recentRaw.split(",").mapNotNull { it.toIntOrNull() }.toMutableList()

        val candidates = pool.indices.filterNot { it in recent }
        val chosenIdx = if (candidates.isNotEmpty()) {
            candidates[Random.nextInt(candidates.size)]
        } else {
            Random.nextInt(pool.size)
        }

        recent.add(0, chosenIdx)
        val trimmed = recent.take(5)
        prefs.edit().putString(KEY_RECENT_QUESTIONS, trimmed.joinToString(",")).apply()
        return pool[chosenIdx]
    }

    private fun keyFor(profileId: String) = "reflections_$profileId"

    fun getAll(profileId: String): List<ReflectionEntry> {
        val raw = prefs.getString(keyFor(profileId), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<ReflectionEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ReflectionEntry(
                        dateKey = o.getString("dateKey"),
                        question = o.getString("question"),
                        answer = o.getString("answer"),
                        updatedAtMillis = o.optLong("updatedAt", 0L)
                    )
                )
            }
            list.sortedByDescending { it.dateKey }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getByDate(profileId: String, dateKey: String): ReflectionEntry? =
        getAll(profileId).find { it.dateKey == dateKey }

    fun save(profileId: String, dateKey: String, question: String, answer: String) {
        val clean = answer.trim()
        if (clean.isEmpty()) return
        val updated = getAll(profileId).filterNot { it.dateKey == dateKey }.toMutableList()
        updated.add(
            ReflectionEntry(
                dateKey = dateKey,
                question = question,
                answer = clean.take(MAX_LENGTH),
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        persist(profileId, updated)
    }

    fun delete(profileId: String, dateKey: String) {
        val remaining = getAll(profileId).filterNot { it.dateKey == dateKey }
        persist(profileId, remaining)
    }

    private fun persist(profileId: String, entries: List<ReflectionEntry>) {
        val arr = JSONArray()
        entries.sortedByDescending { it.dateKey }.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("dateKey", e.dateKey)
                    put("question", e.question)
                    put("answer", e.answer)
                    put("updatedAt", e.updatedAtMillis)
                }
            )
        }
        prefs.edit().putString(keyFor(profileId), arr.toString()).apply()
    }

    companion object {
        const val MAX_LENGTH = 280
        private const val PREFS_NAME = "visage_reflections"
        private const val KEY_RECENT_QUESTIONS = "recent_questions"
    }
}
