package dev.djabari.growingexpensetracker.entry

/** What a user writes about something the app understood wrong, such as "no, 50k" or "bukan 50rb tapi 45rb". */
internal object Correction {
    private fun words(words: String) = "(?<![\\p{L}\\p{N}])(?:$words)(?![\\p{L}\\p{N}])"
    private const val NOT = "not|bukan"
    private val INSTEAD = Regex("^.*?${words(NOT)}.+?${words("but|tapi|tetapi|melainkan|harusnya|seharusnya")}\\s*(.+)$", RegexOption.IGNORE_CASE)
    private val RATHER_THAN = Regex("^(.+?)[\\s,]+${words(NOT)}\\s.+$", RegexOption.IGNORE_CASE)
    private val LEADING = Regex(
        "^[\\s,.:!]*${words("no|nope|not|wrong|sorry|actually|i mean|it was|it's|should be|make it|change it to|bukan|salah|eh|maaf|maksudnya|maksudku|harusnya|seharusnya|ganti(?: jadi)?|ubah(?: jadi)?|jadi|tidak|nggak|enggak|gak")}[\\s,.:!]*",
        RegexOption.IGNORE_CASE,
    )
    private val SUM = Regex(
        "[%@×*/]|${words("split|shared?|divided|each|times|half|off|discount|tip|dibagi|bagi|patungan|masing(?:-| )masing|kali|setengah|diskon|potongan|tambah|plus|ditambah")}|(?<=[0-9])x|x(?=[0-9])",
        RegexOption.IGNORE_CASE,
    )

    /** Only what is right, without the words around it. */
    fun of(text: String): String {
        var left = INSTEAD.find(text)?.groupValues?.get(1) ?: RATHER_THAN.find(text)?.groupValues?.get(1)?.takeIf { LEADING.replace(it, "").isNotBlank() } ?: text
        while (true) {
            val shorter = LEADING.replace(left, "")
            if (shorter == left || shorter.isBlank()) return left.trim()
            left = shorter
        }
    }

    /** Whether it says that something is wrong, and doesn't only add to it. */
    fun contradicts(text: String): Boolean = of(text) != text.trim()

    /** "Shared by 4" only means something together with what was said before. */
    fun needsTheRest(text: String): Boolean = SUM.containsMatchIn(text)
}
