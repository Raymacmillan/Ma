package dev.ma.app.path

/** The metal of a seal. Earlier seals come quickly on purpose: early wins carry people. */
enum class Metal(val label: String, val kanji: String) {
    BRONZE("bronze", "銅"),
    SILVER("silver", "銀"),
    GOLD("gold", "金"),
    JADE("jade", "翠"),
}

data class Milestone(val days: Int, val title: String, val kanji: String, val metal: Metal, val line: String)

object Milestones {
    private val fixed = listOf(
        Milestone(1, "One day", "一日", Metal.BRONZE, "The first sunrise is the hardest one. It is behind you."),
        Milestone(3, "Three days", "三日", Metal.BRONZE, "Three mornings in a row. The body starts to notice."),
        Milestone(7, "One week", "七日", Metal.BRONZE, "A whole week. Every day of it was a choice."),
        Milestone(14, "Two weeks", "二週", Metal.SILVER, "Two weeks. The old pull is real, and so is this."),
        Milestone(30, "One moon", "一月", Metal.SILVER, "A full moon has turned since you began."),
        Milestone(60, "Two moons", "二月", Metal.SILVER, "Two moons. This is becoming who you are."),
        Milestone(90, "A season", "一季", Metal.GOLD, "A whole season. Ninety days is a real road."),
        Milestone(180, "Half a year", "半年", Metal.GOLD, "Half a year. Remember the first day, and how far that was."),
        Milestone(365, "One year", "一年", Metal.GOLD, "A year. Every season, met and kept."),
    )

    private val numerals = listOf("", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

    /** Every milestone up to ten years. */
    val all: List<Milestone> = fixed + (2..10).map { y ->
        Milestone(365 * y, if (y == 2) "Two years" else "$y years", "${numerals[y]}年", Metal.JADE,
            "$y years. Quiet, steady, yours.")
    }

    fun next(days: Int): Milestone? = all.firstOrNull { it.days > days }
    fun reached(days: Int): List<Milestone> = all.filter { it.days <= days }

    /** The highest milestone at or below [days] that has not yet been celebrated in this run. */
    fun uncelebrated(days: Int, celebratedDays: Int): Milestone? =
        all.lastOrNull { it.days in (celebratedDays + 1)..days }
}
