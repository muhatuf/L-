package io.github.muhatuf.lhgo.data

/** Reports from this many different people take a post off the feed until a moderator looks at it. */
const val HIDE_AFTER_REPORTS = 3

/** The [FirebaseError] code for text [WordFilter] turns down. */
const val BAD_WORDS = "BAD_WORDS"

/**
 * Words a post, a place, a name or a bio may not contain: slurs, hard insults
 * and porn, in French and English. They match as whole words, in any case.
 * The server refuses them too: the same list is in firebase/firestore.rules
 * (clean()), so keep the two in step.
 */
internal object WordFilter {
    val WORDS = listOf(
        // French
        "connard", "connards", "connasse", "connasses", "salope", "salopes", "salaud", "salauds",
        "pute", "putes", "pétasse", "pétasses", "petasse", "pouffiasse", "pouffiasses",
        "enculé", "enculés", "enculée", "encule", "encules", "enculer", "enculeur",
        "fdp", "ntm", "nique", "niquer", "niquez", "suceuse", "suceuses",
        "pd", "pédé", "pédés", "pede", "pedes", "tarlouze", "tarlouzes", "gouine", "gouines",
        "négro", "négros", "negro", "negros", "nègre", "nègres", "negre", "negres",
        "bougnoule", "bougnoules", "bicot", "bicots", "youpin", "youpins", "youpine",
        "chinetoque", "chinetoques", "bamboula", "crouille", "crouilles", "niakoué", "niakoue",
        "sale arabe", "sales arabes", "sale juif", "sales juifs", "sale noir", "sales noirs", "sale noire",
        "heil hitler", "sieg heil",
        // English
        "fuck", "fucks", "fucking", "fucked", "fucker", "motherfucker", "cunt", "cunts", "twat",
        "nigger", "niggers", "nigga", "niggas", "faggot", "faggots", "fag", "fags",
        "whore", "whores", "slut", "sluts", "bitch", "bitches",
        "kike", "kikes", "spic", "spics", "chink", "chinks", "paki", "pakis", "wetback", "tranny",
        // Porn
        "porn", "porno", "pornographie", "pornography", "xxx", "onlyfans", "nudes",
    )

    /** What counts as part of a word on either side: letters (accented too) and digits. */
    private const val LETTER = "a-z0-9à-ÿœ"

    private val pattern = Regex("(^|[^$LETTER])(${WORDS.joinToString("|")})([^$LETTER]|$)")

    fun flagged(text: String): Boolean = pattern.containsMatchIn(text.lowercase())

    /** The rule for firestore.rules: the same test as a full-string RE2 match on the lower-cased text. */
    fun rulesRegex(): String = "(?s)(.*[^$LETTER])?(${WORDS.joinToString("|")})([^$LETTER].*)?"
}
