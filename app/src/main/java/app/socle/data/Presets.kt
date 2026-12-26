package app.socle.data

import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.util.Locale

/** Un réglage d'égaliseur nommé : dix gains en décibels, de 31 Hz à 16 kHz. */
@Serializable
data class Profile(val name: String, val gains: List<Float>)

/** Valeurs reprises telles quelles des constantes PRE et GEN de la maquette. */
object Presets {
    private fun p(name: String, vararg g: Number) = Profile(name, g.map { it.toFloat() })

    val profiles = listOf(
        p("Basses douces", -7, -6, -5, -3, -1, 0, 0, .5, 1, 1),
        p("Neutre", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        p("Soirée", 3, 4, 3, 0, -1, -1, 0, 2, 3, 3),
        p("Voix claires", -5, -4, -2, 0, 2, 3, 3, 2, 1, 0),
        p("Fin de soirée", -9, -7, -4, -1, 0, 1, 0, -1, -3, -4),
    )

    val genres = listOf(
        p("Pop", -1, 0, 1, 2, 3, 3, 2, 1, 1, 1),
        p("Rap", 5, 5, 3, 1, -1, -1, 1, 1, 2, 2),
        p("Électro", 5, 4, 2, 0, -2, 0, 1, 2, 4, 4),
        p("R&B", 4, 5, 3, 1, -1, 0, 1, 1, 2, 2),
        p("Rock", 4, 3, 1, -1, -2, -1, 1, 3, 3, 3),
        p("Métal", 4, 3, 0, -2, -3, -1, 2, 4, 4, 3),
        p("Jazz", 2, 2, 1, 1, -1, -1, 0, 1, 2, 3),
        p("Reggae", 4, 5, 2, 0, -1, -1, 1, 2, 1, 0),
        p("Classique", 2, 1, 0, 0, 0, 0, -1, -1, 1, 2),
        p("Acoustique", 1, 2, 2, 1, 1, 1, 2, 2, 2, 1),
    )
}

/** Texte sans accents ni majuscules, pour comparer et chercher. */
fun flat(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)

/**
 * Les fichiers portent des genres libres (« Deep House », « hip-hop », « Hard Rock »).
 * On les ramène à l'un des dix genres de Socle, ou à rien si on ne sait pas.
 */
object GenreMapper {
    // L'ordre compte : « Hard Rock » avant « Rock », « Electropop » avant « Pop ».
    private val rules = listOf(
        "Rock" to listOf("classic rock", "rock classique", "soft rock", "pop rock", "pop/rock"),
        "Pop" to listOf("indie pop", "pop indie", "pop latin"),
        "Métal" to listOf("metal", "hardcore", "grunge", "thrash", "djent"),
        "Reggae" to listOf("reggae", "ragga", "dancehall", "dub ", "ska", "roots"),
        "Rap" to listOf("rap", "hip hop", "hiphop", "trap", "drill", "grime", "boom bap"),
        "R&B" to listOf("r&b", "rnb", "r'n'b", "r n b", "soul", "funk", "motown", "neo soul"),
        "Électro" to listOf(
            "electro", "house", "techno", "trance", "dance", "edm", "dubstep", "drum & bass", "drum and bass",
            "dnb", "disco", "ambient", "club", "synthwave", "garage", "rave", "dub",
        ),
        "Classique" to listOf("classi", "opera", "baroque", "symphon", "orchest", "soundtrack", "score"),
        "Jazz" to listOf("jazz", "blues", "swing", "bossa", "bebop"),
        "Acoustique" to listOf("acoust", "folk", "country", "singer", "songwriter", "bluegrass", "unplugged"),
        "Rock" to listOf("rock", "punk", "indie", "alternative", "psychedel"),
        "Pop" to listOf("pop", "variete", "chanson", "top 40", "latin", "zouk", "afro"),
    )

    fun map(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val g = flat(raw).replace('-', ' ').replace('_', ' ')
        return rules.firstOrNull { (_, words) -> words.any { it in "$g " } }?.first
    }
}
