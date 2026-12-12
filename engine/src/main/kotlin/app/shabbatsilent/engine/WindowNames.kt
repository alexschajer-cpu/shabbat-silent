package app.shabbatsilent.engine

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar.Parshah
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Names a quiet window after what it is: "Shabbat Mikeitz (Chanukah)", "Pesach",
 * "Rosh Hashana & Shabbat Ha'azinu". Spelled in the modern style (Shabbat, Sukkot) or the
 * Ashkenazi style (Shabbos, Succos), following [Settings.spelling].
 */
object WindowNames {

    fun title(window: QuietWindow, place: Place, settings: Settings): String =
        title(window.days, settings.israelCalendar(place), settings)

    /** @param israelCalendar one day of Yom Tov and the Israeli parsha cycle. */
    fun title(days: List<LocalDate>, israelCalendar: Boolean, settings: Settings = Settings()): String {
        val w = words(settings.spelling)
        val names = days.map { dayName(it, israelCalendar, settings) }.distinct()
        // "Pesach & Shabbat Chol Hamoed", not "Pesach & Shabbat Chol Hamoed Pesach".
        val cholHamoed = "${w.shabbat} ${w.cholHamoed}"
        return names.map { name ->
            val festival = name.removePrefix("$cholHamoed ")
            if (festival != name && festival in names) cholHamoed else name
        }.joinToString(" & ").ifEmpty { w.shabbat }
    }

    fun dayName(date: LocalDate, israelCalendar: Boolean, settings: Settings = Settings()): String {
        val w = words(settings.spelling)
        val jc = JewishCalendar(date).apply { inIsrael = israelCalendar }
        val yomTov = when (jc.yomTovIndex) {
            JewishCalendar.ROSH_HASHANA -> w.roshHashana
            JewishCalendar.YOM_KIPPUR -> "Yom Kippur"
            JewishCalendar.SUCCOS -> w.sukkot
            // In Israel they are the same day, and most people there call it Simchat Torah.
            JewishCalendar.SHEMINI_ATZERES -> if (israelCalendar) w.simchatTorah else w.sheminiAtzeret
            JewishCalendar.SIMCHAS_TORAH -> w.simchatTorah
            JewishCalendar.PESACH -> "Pesach"
            JewishCalendar.SHAVUOS -> w.shavuot
            else -> null
        }
        if (yomTov != null && jc.isYomTovAssurBemelacha) return yomTov
        if (date.dayOfWeek != DayOfWeek.SATURDAY) return yomTov ?: w.shabbat
        val base = when (jc.yomTovIndex) {
            JewishCalendar.CHOL_HAMOED_PESACH -> "${w.shabbat} ${w.cholHamoed} Pesach"
            JewishCalendar.CHOL_HAMOED_SUCCOS -> "${w.shabbat} ${w.cholHamoed} ${w.sukkot}"
            else -> w.parshah[jc.parshah]?.let { "${w.shabbat} $it" } ?: w.shabbat
        }
        if (!settings.specialShabbatTags) return base
        val tags = buildList {
            if (jc.isChanukah) add("Chanukah")
            TAGS[jc.specialShabbos]?.let(::add)
        }
        return if (tags.isEmpty()) base else "$base (${tags.joinToString(", ")})"
    }

    private class Words(
        val shabbat: String,
        val cholHamoed: String,
        val roshHashana: String,
        val sukkot: String,
        val sheminiAtzeret: String,
        val simchatTorah: String,
        val shavuot: String,
        val parshah: Map<Parshah, String>,
    )

    private fun words(spelling: Spelling) = if (spelling == Spelling.ASHKENAZI) ASHKENAZI else MODERN

    private val TAGS: Map<Parshah, String> = mapOf(
        Parshah.SHKALIM to "Shekalim", Parshah.ZACHOR to "Zachor", Parshah.PARA to "Parah",
        Parshah.HACHODESH to "Hachodesh", Parshah.HAGADOL to "Hagadol", Parshah.SHUVA to "Shuva",
        Parshah.SHIRA to "Shirah", Parshah.CHAZON to "Chazon", Parshah.NACHAMU to "Nachamu",
    )

    private val MODERN = Words(
        shabbat = "Shabbat", cholHamoed = "Chol Hamoed", roshHashana = "Rosh Hashana", sukkot = "Sukkot",
        sheminiAtzeret = "Shemini Atzeret", simchatTorah = "Simchat Torah", shavuot = "Shavuot",
        parshah = parshiot(
            "Bereshit", "Noach", "Lech Lecha", "Vayera", "Chayei Sarah", "Toldot", "Vayetzei", "Vayishlach",
            "Vayeshev", "Mikeitz", "Vayigash", "Vayechi", "Shemot", "Vaera", "Bo", "Beshalach", "Yitro",
            "Mishpatim", "Terumah", "Tetzaveh", "Ki Tisa", "Vayakhel", "Pekudei", "Vayikra", "Tzav", "Shemini",
            "Tazria", "Metzora", "Acharei Mot", "Kedoshim", "Emor", "Behar", "Bechukotai", "Bamidbar", "Naso",
            "Beha'alotcha", "Shelach", "Korach", "Chukat", "Balak", "Pinchas", "Matot", "Masei", "Devarim",
            "Vaetchanan", "Eikev", "Re'eh", "Shoftim", "Ki Teitzei", "Ki Tavo", "Nitzavim", "Vayeilech",
            "Ha'azinu", "Vezot Haberachah",
        ),
    )

    private val ASHKENAZI = Words(
        shabbat = "Shabbos", cholHamoed = "Chol Hamoed", roshHashana = "Rosh Hashanah", sukkot = "Succos",
        sheminiAtzeret = "Shemini Atzeres", simchatTorah = "Simchas Torah", shavuot = "Shavuos",
        parshah = parshiot(
            "Bereishis", "Noach", "Lech Lecha", "Vayeira", "Chayei Sarah", "Toldos", "Vayeitzei", "Vayishlach",
            "Vayeishev", "Mikeitz", "Vayigash", "Vayechi", "Shemos", "Va'eira", "Bo", "Beshalach", "Yisro",
            "Mishpatim", "Terumah", "Tetzaveh", "Ki Sisa", "Vayakhel", "Pekudei", "Vayikra", "Tzav", "Shemini",
            "Tazria", "Metzora", "Acharei Mos", "Kedoshim", "Emor", "Behar", "Bechukosai", "Bamidbar", "Naso",
            "Beha'aloscha", "Shelach", "Korach", "Chukas", "Balak", "Pinchas", "Matos", "Masei", "Devarim",
            "Va'eschanan", "Eikev", "Re'eh", "Shoftim", "Ki Seitzei", "Ki Savo", "Nitzavim", "Vayeilech",
            "Ha'azinu", "Vezos Haberachah",
        ),
    )

    /** Builds the parsha map from the 54 single names in order, plus the joined ones. */
    private fun parshiot(vararg names: String): Map<Parshah, String> {
        val singles = listOf(
            Parshah.BERESHIS, Parshah.NOACH, Parshah.LECH_LECHA, Parshah.VAYERA, Parshah.CHAYEI_SARA,
            Parshah.TOLDOS, Parshah.VAYETZEI, Parshah.VAYISHLACH, Parshah.VAYESHEV, Parshah.MIKETZ,
            Parshah.VAYIGASH, Parshah.VAYECHI, Parshah.SHEMOS, Parshah.VAERA, Parshah.BO, Parshah.BESHALACH,
            Parshah.YISRO, Parshah.MISHPATIM, Parshah.TERUMAH, Parshah.TETZAVEH, Parshah.KI_SISA,
            Parshah.VAYAKHEL, Parshah.PEKUDEI, Parshah.VAYIKRA, Parshah.TZAV, Parshah.SHMINI, Parshah.TAZRIA,
            Parshah.METZORA, Parshah.ACHREI_MOS, Parshah.KEDOSHIM, Parshah.EMOR, Parshah.BEHAR,
            Parshah.BECHUKOSAI, Parshah.BAMIDBAR, Parshah.NASSO, Parshah.BEHAALOSCHA, Parshah.SHLACH,
            Parshah.KORACH, Parshah.CHUKAS, Parshah.BALAK, Parshah.PINCHAS, Parshah.MATOS, Parshah.MASEI,
            Parshah.DEVARIM, Parshah.VAESCHANAN, Parshah.EIKEV, Parshah.REEH, Parshah.SHOFTIM,
            Parshah.KI_SEITZEI, Parshah.KI_SAVO, Parshah.NITZAVIM, Parshah.VAYEILECH, Parshah.HAAZINU,
            Parshah.VZOS_HABERACHA,
        )
        require(names.size == singles.size)
        val map = singles.zip(names).toMap().toMutableMap()
        fun join(joined: Parshah, a: Parshah, b: Parshah) { map[joined] = "${map[a]}-${map[b]}" }
        join(Parshah.VAYAKHEL_PEKUDEI, Parshah.VAYAKHEL, Parshah.PEKUDEI)
        join(Parshah.TAZRIA_METZORA, Parshah.TAZRIA, Parshah.METZORA)
        join(Parshah.ACHREI_MOS_KEDOSHIM, Parshah.ACHREI_MOS, Parshah.KEDOSHIM)
        join(Parshah.BEHAR_BECHUKOSAI, Parshah.BEHAR, Parshah.BECHUKOSAI)
        join(Parshah.CHUKAS_BALAK, Parshah.CHUKAS, Parshah.BALAK)
        join(Parshah.MATOS_MASEI, Parshah.MATOS, Parshah.MASEI)
        join(Parshah.NITZAVIM_VAYEILECH, Parshah.NITZAVIM, Parshah.VAYEILECH)
        return map
    }
}
