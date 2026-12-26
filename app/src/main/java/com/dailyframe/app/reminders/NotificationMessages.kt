package com.dailyframe.app.reminders

import android.content.Context
import java.util.Locale
import kotlin.random.Random

/**
 * 120 rotating notification messages (4 personalities × 15 Arabic + 15 English)
 * with persistent last-5 anti-repetition history.
 */
object NotificationMessages {

    const val TONE_FRIENDLY = "friendly"
    const val TONE_PLAYFUL = "playful"
    const val TONE_GENTLE = "gentle"
    const val TONE_MINIMAL = "minimal"

    private const val PREFS_NAME = "visage_notif_rotation"
    private const val KEY_RECENT_IDS = "recent_msg_ids"
    private const val HISTORY_SIZE = 5

    data class SelectedMessage(
        val id: String,
        val text: String
    )

    private val arabicMessages: Map<String, List<String>> = mapOf(
        TONE_FRIENDLY to listOf(
            "وينك يا حلو؟ صورتك ناطرتك ❤️",
            "مش ناوي تتصور يا عمري؟",
            "صورتك اليوم بعدها ناطرتك 📸",
            "وين هالغيبة؟ خلينا نوثق يومك!",
            "دقيقة من وقتك، وصورة بتضل معك العمر كله.",
            "مساء الخير! جاهز لصورة اليوم الحلوة؟",
            "يا أهلاً! خلينا نحفظ لحظة من يومك.",
            "صورتك اليوم بتفرّحك بعد سنة!",
            "كيف كان يومك؟ وثّقه بصورة سريعة ❤️",
            "لا يروح يومك بلا ما نلتقط لك صورة حلوة.",
            "ابتسامتك اليوم بتستاهل تنحفظ 📸",
            "كل يوم حكاية، وصورتك اليوم صفحة جديدة.",
            "ناطرين طلتك الحلوة اليوم!",
            "خذ ثانية لنفسك وخلّي هاليوم بالذاكرة.",
            "شو رأيك بصورة لطيفة تكمّل سلسلتك؟"
        ),
        TONE_PLAYFUL to listOf(
            "يا حلو، الكاميرا اشتاقتلك!",
            "شو القصة؟ نسيت صورتك اليوم؟",
            "التصوير ناطرك، وينك؟",
            "لا تخلّي اليوم يمر بلا ذكرى!",
            "ناطرين هالصورة يا فنان 😎",
            "يا فنان، وين صورة اليوم؟",
            "الكاميرا عم تسأل عنك 📸",
            "أكيد اليوم طالع غير شكل… فرجينا!",
            "تصور ناطرك!",
            "شو رأيك بصورة حلوة اليوم؟",
            "العدسة جاهزة، ناقصها إنت بس ✨",
            "ثانية وحدة وبنحفظ هيبة اليوم!",
            "صورتك اليوم بعدها ناقصة!",
            "يلا على السريع، صورة وحدة وما منزعجك 😄",
            "الذكرى الحلوة بدها كبسة وحدة بس!",
            "بعتلي صورة مش قادر اتنفس"
        ),
        TONE_GENTLE to listOf(
            "يوم جديد، صورة جديدة.",
            "خذ لحظة لنفسك اليوم.",
            "كل يوم إله ذكرى تستاهل تنحفظ.",
            "صورتك اليوم بتكمل رحلتك.",
            "لحظة هادئة اليوم، وذكرى دافئة بكرا.",
            "خطوة صغيرة يومياً بتصنع قصة كبيرة.",
            "يوم جديد، وذكرى جديدة.",
            "وقف ثانية واحفظ كيف بتبدو اليوم.",
            "الوقت بيمشي بهدوء… خلّي Visage يحفظه.",
            "أحلى الذكريات بتبدأ بصورة بسيطة.",
            "إنت تستاهل لحظة تامل وتصوير اليوم.",
            "صورة اليوم هدية صغيرة إلك بالمستقبل.",
            "كل صورة بتروي جزء من قصتك.",
            "بكل بساطة، وثّق يومك اليوم.",
            "لا تنسى توثق هاليوم."
        ),
        TONE_MINIMAL to listOf(
            "وقت صورة اليوم 📸",
            "Visage • صورة اليوم جاهزة",
            "لا تنسَ صورة اليوم.",
            "لقطة واحدة اليوم.",
            "تذكير يومي: صورة جديدة.",
            "فريم اليوم بانتظارك.",
            "التقط صورة اليوم الآن.",
            "حفظ لحظة اليوم.",
            "صورة يومية • Visage",
            "دقيقة تصوير وذكرى بتدوم.",
            "تذكير لطيف بالتصوير.",
            "جاهز للقطة اليوم؟",
            "أضف فريم اليوم.",
            "يوم جديد • فريم جديد",
            "وثّق اليوم."
        )
    )

    private val englishMessages: Map<String, List<String>> = mapOf(
        TONE_FRIENDLY to listOf(
            "Hey you! Your photo is waiting ❤️",
            "Ready for today's quick photo? 📸",
            "One moment today, one memory forever.",
            "Don't let today disappear without a memory.",
            "How was your day? Let's capture it!",
            "Your future self will love today's photo.",
            "A quick smile goes a long way today.",
            "We saved a frame for you today ✨",
            "Hey friend, time to capture today!",
            "One photo keeps this day forever.",
            "You're doing great — add today's frame!",
            "Let's add another page to your story.",
            "Just a second for a lasting memory.",
            "Your daily snapshot is waiting for you.",
            "Make today count with one photo."
        ),
        TONE_PLAYFUL to listOf(
            "Missing today's photo? 😉",
            "Your camera misses you!",
            "Knock knock… it's photo time 📸",
            "Don't leave today empty-handed!",
            "Strike a quick pose, superstar 😎",
            "Today's frame is feeling lonely.",
            "One snap and we won't bug you!",
            "Camera is warmed up and waiting.",
            "Plot twist: you look great today!",
            "Quick! Freeze this moment forever.",
            "Your timeline wants one more photo.",
            "Blink and today is gone — snap it!",
            "Tag, you're it… take today's photo!",
            "Tiny effort, huge future glow-up.",
            "Time to show off today's vibe!"
        ),
        TONE_GENTLE to listOf(
            "A new day, a new photo.",
            "Take a quiet moment for yourself today.",
            "Every day holds a memory worth keeping.",
            "Today's photo continues your journey.",
            "Pause for a second and save today.",
            "Small daily steps create lasting stories.",
            "A calm reminder to capture today.",
            "Notice how far you've come.",
            "Your face changes quietly — keep a record.",
            "A simple photo is a gift to tomorrow.",
            "Keep your story growing, gently.",
            "Whenever you're ready, today's frame is here.",
            "Every chapter deserves a photo.",
            "Hold onto a small piece of today.",
            "Breathe, smile, and save this moment."
        ),
        TONE_MINIMAL to listOf(
            "Daily photo time 📸",
            "Visage • Today's frame",
            "Time for your photo.",
            "Capture today.",
            "One frame today.",
            "Daily reminder: Visage",
            "Add today's photo.",
            "Ready for today's shot?",
            "New day. New frame.",
            "Save today's moment.",
            "Your daily snapshot.",
            "Photo check-in.",
            "Document today.",
            "Today's frame awaits.",
            "Keep your timeline going."
        )
    )

    fun pickMessage(
        context: Context,
        @Suppress("UNUSED_PARAMETER") tone: String = "",
        excludeId: String? = null,
        persistHistory: Boolean = true
    ): SelectedMessage {
        val isArabic = Locale.getDefault().language.startsWith("ar")
        val langTag = if (isArabic) "ar" else "en"
        val map = if (isArabic) arabicMessages else englishMessages

        // Flatten all 4 personalities so the app always chooses a random style & message
        val allEntries = mutableListOf<SelectedMessage>()
        map.forEach { (t, list) ->
            list.forEachIndexed { idx, text ->
                allEntries.add(SelectedMessage("${langTag}_${t}_$idx", text))
            }
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recentRaw = prefs.getString(KEY_RECENT_IDS, "") ?: ""
        val recent = recentRaw.split(",").filter { it.isNotBlank() }.toMutableList()

        val candidates = allEntries.filter { it.id !in recent && it.id != excludeId }
        val chosen = when {
            candidates.isNotEmpty() -> candidates[Random.nextInt(candidates.size)]
            excludeId != null -> {
                val nonExcluded = allEntries.filter { it.id != excludeId }
                if (nonExcluded.isNotEmpty()) nonExcluded[Random.nextInt(nonExcluded.size)] else allEntries.first()
            }
            else -> allEntries[Random.nextInt(allEntries.size)]
        }

        if (persistHistory) {
            recent.remove(chosen.id)
            recent.add(0, chosen.id)
            prefs.edit().putString(KEY_RECENT_IDS, recent.take(HISTORY_SIZE).joinToString(",")).apply()
        }

        return chosen
    }
}
