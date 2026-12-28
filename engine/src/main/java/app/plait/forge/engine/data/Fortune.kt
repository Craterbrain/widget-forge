package app.plait.forge.engine.data

import java.time.LocalDate

/**
 * A fortune for the day, the same all day and different tomorrow (nothing is sent anywhere): the line itself, a lucky number, a lucky color
 * and a mood. Variables: `{fortune}` (broken into short lines), `{fortune_wide}` (longer lines), `{fortune_line}` (one line), `{lucky_number}`, `{lucky_color}`, `{mood}`, `{mood_emoji}`, `{vibe}`.
 */
internal object Fortune {
    val LINES = listOf(
        "Something small and lovely is on its way.", "Today you are allowed to take it slow.", "A kind word from you will land softly.",
        "Say yes to the little adventure.", "Your next idea is a good one. Write it down.", "Someone is thinking of you right now.",
        "You already have what you were looking for.", "Wear the thing you've been saving.", "A good surprise waits in the afternoon.",
        "Be gentle with yourself; you're doing fine.", "Reach out to the friend you miss.", "Tonight's sky is worth looking up for.",
        "Trust the first feeling.", "Today's luck comes from asking.", "Make a plan, then make room to change it.",
        "A door you forgot about is still open.", "Drink some water and start again.", "Your laugh is today's good luck.",
        "Courage looks like a tiny step.", "Let someone help you.", "Good news is closer than it feels.",
        "You're growing, even when it's quiet.", "Pick the brave option, softly.", "Notice three good things before bed.",
        "A little patience, a lot of reward.", "Today is a clean page.", "You are someone's favorite person.",
        "Follow the song that's stuck in your head.", "Finish one thing and be proud of it.", "Your timing is better than you think.",
        "Take the photo. Keep the moment.", "Love arrives in ordinary clothes.", "Bake it, write it, draw it, share it.",
        "Rest is part of the plan.", "A hello can start something great.", "You can begin again at any hour.",
        "Dress for the day you want.", "Say the kind thing out loud.", "The path clears as you walk.",
        "Be curious about someone new.", "You are exactly on time.", "Something you planted is about to bloom.",
        "Choose joy first, then see.", "Go outside; the day has a gift for you.", "Your heart knows the way.",
        "Today, glitter is a reasonable response.", "The little win counts, too.", "You'll find what you misplaced.",
        "Believe the good thing you heard.", "Sleep, snacks and sunshine fix a lot.", "Dream bigger than the list.",
        "A bold color will cheer you up.", "Be the soft place someone lands.", "It's okay to change your mind.",
        "A friendship deepens today.", "Follow your own taste.", "You have more than enough time.",
        "Say thank you twice.", "Your next chapter has a good opening line.", "Magic is mostly paying attention.",
        "Put your phone down and look around.", "You're loved more than you know.",
    )
    private val COLORS = listOf("pink", "lilac", "butter yellow", "mint", "peach", "sky blue", "cherry red", "silver", "coral", "lavender", "sage", "rose gold")
    private val MOODS = listOf("Dreamy" to "🌙", "Glowing" to "✨", "Playful" to "🎀", "Calm" to "🫧", "Bold" to "🔥", "Cozy" to "🧸", "Sparkly" to "💫", "Sweet" to "🍓", "Free" to "🦋", "Bright" to "🌼")

    /** Breaks [s] at spaces into lines of about [width] characters, since text layers only break where told to. */
    fun wrap(s: String, width: Int): String {
        val out = StringBuilder(); var line = 0
        for (w in s.split(' ')) {
            if (line > 0 && line + 1 + w.length > width) { out.append('\n'); line = 0 } else if (line > 0) { out.append(' '); line++ }
            out.append(w); line += w.length
        }
        return out.toString()
    }

    fun vars(day: LocalDate): Map<String, String> {
        // a simple stable mix of the date, so each variable moves independently from day to day
        val n = day.toEpochDay()
        fun pick(salt: Long, size: Int) = (((n * 2654435761L + salt * 40503L) ushr 3) % size).toInt().let { if (it < 0) it + size else it }
        val mood = MOODS[pick(3, MOODS.size)]
        return mapOf(
            "fortune" to wrap(LINES[pick(1, LINES.size)], 16), "fortune_wide" to wrap(LINES[pick(1, LINES.size)], 32), "fortune_line" to LINES[pick(1, LINES.size)], "lucky_number" to "${pick(2, 99) + 1}", "lucky_color" to COLORS[pick(4, COLORS.size)],
            "mood" to mood.first, "mood_emoji" to mood.second, "vibe" to "${mood.second} ${mood.first}",
        )
    }
}
