package io.github.muhatuf.lhgo.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import io.github.muhatuf.lhgo.platform.LocalStore
import io.github.muhatuf.lhgo.platform.deviceLanguageIsFrench

/** French first; English for visitors. Kept in code: it is small and type-safe. */
val LocalFrench = compositionLocalOf { true }

@Composable
fun t(fr: String, en: String): String = if (LocalFrench.current) fr else en

object LangPrefs {
    fun load(): Boolean = when (LocalStore.read("lang")) {
        "fr" -> true
        "en" -> false
        else -> deviceLanguageIsFrench()
    }

    fun save(french: Boolean) = LocalStore.write("lang", if (french) "fr" else "en")
}

/** WMO weather codes, as Open-Meteo reports them. */
fun weatherEmoji(code: Int, day: Boolean = true): String = when (code) {
    0 -> if (day) "☀️" else "🌙"
    1 -> if (day) "🌤️" else "🌙"
    2 -> "⛅"
    3 -> "☁️"
    45, 48 -> "🌫️"
    51, 53, 55, 56, 57 -> "🌦️"
    61, 63, 66, 80, 81 -> "🌧️"
    65, 67, 82 -> "🌧️"
    71, 73, 75, 77, 85, 86 -> "🌨️"
    95, 96, 99 -> "⛈️"
    else -> "🌡️"
}

fun weatherLabel(code: Int, fr: Boolean): String = when (code) {
    0 -> if (fr) "Grand soleil" else "Clear sky"
    1 -> if (fr) "Plutôt dégagé" else "Mostly clear"
    2 -> if (fr) "Éclaircies" else "Partly cloudy"
    3 -> if (fr) "Ciel couvert" else "Overcast"
    45, 48 -> if (fr) "Brouillard" else "Fog"
    51, 53, 55 -> if (fr) "Bruine" else "Drizzle"
    56, 57 -> if (fr) "Bruine verglaçante" else "Freezing drizzle"
    61 -> if (fr) "Petite pluie" else "Light rain"
    63 -> if (fr) "Pluie" else "Rain"
    65 -> if (fr) "Forte pluie" else "Heavy rain"
    66, 67 -> if (fr) "Pluie verglaçante" else "Freezing rain"
    71, 73, 75, 77 -> if (fr) "Neige" else "Snow"
    80, 81 -> if (fr) "Averses" else "Showers"
    82 -> if (fr) "Grosses averses" else "Heavy showers"
    85, 86 -> if (fr) "Averses de neige" else "Snow showers"
    95, 96, 99 -> if (fr) "Orage" else "Thunderstorm"
    else -> if (fr) "Temps variable" else "Changeable"
}

/** The Indice Plage verdict, in the voice of someone from here. */
fun beachVerdict(score: Int, reason: String, fr: Boolean): String {
    if (reason == "night") return if (fr) "Il fait nuit. La plage vous attend demain." else "It's dark out. The beach will be there tomorrow."
    return when {
        score >= 9 -> if (fr) "Journée parfaite. Serviette, crème, et on file sur les galets." else "Perfect day. Towel, sunscreen, straight to the pebbles."
        score >= 7 -> if (fr) "Très bon plan plage. Prenez quand même un coupe-vent." else "Great beach day. Bring a windbreaker anyway."
        score >= 5 -> when (reason) {
            "breeze", "wind" -> if (fr) "Jouable, mais le vent souffle. Idéal pour une balade sur la digue." else "Doable, but it's windy. Better for a walk along the promenade."
            "showers" -> if (fr) "Entre deux averses, ça peut le faire." else "Possible, between the showers."
            else -> if (fr) "Bof. Une balade, oui. Une baignade, non." else "Meh. A stroll, yes. A swim, no."
        }
        score >= 3 -> when (reason) {
            "rain" -> if (fr) "La pluie gagne aujourd'hui. Direction le MuMa ?" else "Rain wins today. How about the MuMa?"
            "cold", "cool" -> if (fr) "Trop frais pour la plage. Un café face à la mer ?" else "Too chilly for the beach. Coffee with a sea view?"
            else -> if (fr) "Pas terrible. Gardez la plage pour un autre jour." else "Not great. Save the beach for another day."
        }
        else -> when (reason) {
            "storm" -> if (fr) "Tempête. On admire la mer depuis la fenêtre." else "Storm. Admire the sea from indoors."
            "rain" -> if (fr) "Déluge. Restez au sec." else "Downpour. Stay dry."
            else -> if (fr) "Oubliez la plage aujourd'hui." else "Forget the beach today."
        }
    }
}

fun beachReasonLabel(reason: String, fr: Boolean): String = when (reason) {
    "perfect" -> if (fr) "Rien à redire" else "Nothing to complain about"
    "cold" -> if (fr) "Froid" else "Cold"
    "cool" -> if (fr) "Frais" else "Cool"
    "hot" -> if (fr) "Très chaud" else "Very hot"
    "storm" -> if (fr) "Tempête" else "Storm"
    "wind" -> if (fr) "Vent fort" else "Strong wind"
    "breeze" -> if (fr) "Vent" else "Breezy"
    "rain" -> if (fr) "Pluie" else "Rain"
    "showers" -> if (fr) "Averses" else "Showers"
    "waves" -> if (fr) "Grosses vagues" else "Big waves"
    "cold_water" -> if (fr) "Eau froide" else "Cold water"
    "night" -> if (fr) "Nuit" else "Night"
    else -> reason
}

fun aqiLabel(aqi: Double?, fr: Boolean): String = when {
    aqi == null -> "—"
    aqi <= 20 -> if (fr) "Très bon" else "Very good"
    aqi <= 40 -> if (fr) "Bon" else "Good"
    aqi <= 60 -> if (fr) "Moyen" else "Moderate"
    aqi <= 80 -> if (fr) "Médiocre" else "Poor"
    aqi <= 100 -> if (fr) "Mauvais" else "Very poor"
    else -> if (fr) "Très mauvais" else "Extremely poor"
}

fun pollenLabel(key: String, fr: Boolean): String = when (key) {
    "alder" -> if (fr) "aulne" else "alder"
    "birch" -> if (fr) "bouleau" else "birch"
    "grass" -> if (fr) "graminées" else "grass"
    "mugwort" -> if (fr) "armoise" else "mugwort"
    "olive" -> if (fr) "olivier" else "olive"
    "ragweed" -> if (fr) "ambroisie" else "ragweed"
    else -> key
}

fun fuelLabel(key: String): String = when (key) {
    "gazole" -> "Gazole"
    "sp95" -> "SP95"
    "e10" -> "SP95-E10"
    "sp98" -> "SP98"
    "e85" -> "E85"
    "gplc" -> "GPL"
    else -> key
}

fun categoryLabel(key: String, fr: Boolean): String = when (key) {
    "concerts" -> if (fr) "Concerts" else "Concerts"
    "expositions" -> if (fr) "Expos" else "Exhibitions"
    "festivals" -> if (fr) "Festivals" else "Festivals"
    "spectacles" -> if (fr) "Spectacles" else "Shows"
    "vide-greniers" -> if (fr) "Brocantes" else "Flea markets"
    "evenements-nautiques" -> if (fr) "Nautisme" else "On the water"
    else -> key
}

private val DAYS_FR = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")
private val DAYS_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val MONTHS_FR = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
private val MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

fun shortDate(date: kotlinx.datetime.LocalDate, fr: Boolean): String {
    val d = (if (fr) DAYS_FR else DAYS_EN)[date.dayOfWeek.ordinal]
    val m = (if (fr) MONTHS_FR else MONTHS_EN)[date.monthNumber - 1]
    return if (fr) "$d ${date.dayOfMonth} $m" else "$d ${date.dayOfMonth} $m"
}

fun monthShort(month: Int, fr: Boolean) = (if (fr) MONTHS_FR else MONTHS_EN)[month - 1]

/** A data source the data job flags as late ("stale"), named the way people would say it. */
fun staleSourceLabel(key: String, fr: Boolean): String = when (key) {
    "weather" -> if (fr) "météo" else "weather"
    "sea" -> if (fr) "mer et marées" else "sea and tides"
    "air" -> if (fr) "qualité de l'air" else "air quality"
    "fuel" -> if (fr) "carburants" else "fuel prices"
    "lia_alerts" -> if (fr) "infos réseau LiA" else "LiA network info"
    "voi" -> "Voi"
    else -> key
}
