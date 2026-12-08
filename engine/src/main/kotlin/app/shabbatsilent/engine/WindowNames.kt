package app.shabbatsilent.engine

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar.Parshah
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Names a quiet window after what it is: "Shabbat Miketz", "Pesach",
 * "Rosh Hashana & Shabbat Ha'azinu". Spelled the way most English-speaking
 * communities write them today (Shabbat, Sukkot, Shavuot).
 */
object WindowNames {

    fun title(window: QuietWindow, inIsrael: Boolean): String = title(window.days, inIsrael)

    fun title(days: List<LocalDate>, inIsrael: Boolean): String {
        val names = days.map { dayName(it, inIsrael) }.distinct()
        // "Pesach & Shabbat Chol Hamoed", not "Pesach & Shabbat Chol Hamoed Pesach".
        return names.map { name ->
            val festival = name.removePrefix("$CHOL_HAMOED ")
            if (festival != name && festival in names) CHOL_HAMOED else name
        }.joinToString(" & ").ifEmpty { "Shabbat" }
    }

    private const val CHOL_HAMOED = "Shabbat Chol Hamoed"

    fun dayName(date: LocalDate, inIsrael: Boolean): String {
        val jc = JewishCalendar(date).apply { this.inIsrael = inIsrael }
        val yomTov = when (jc.yomTovIndex) {
            JewishCalendar.ROSH_HASHANA -> "Rosh Hashana"
            JewishCalendar.YOM_KIPPUR -> "Yom Kippur"
            JewishCalendar.SUCCOS -> "Sukkot"
            // In Israel they are the same day, and most people there call it Simchat Torah.
            JewishCalendar.SHEMINI_ATZERES -> if (inIsrael) "Simchat Torah" else "Shemini Atzeret"
            JewishCalendar.SIMCHAS_TORAH -> "Simchat Torah"
            JewishCalendar.PESACH -> "Pesach"
            JewishCalendar.SHAVUOS -> "Shavuot"
            else -> null
        }
        if (yomTov != null && jc.isYomTovAssurBemelacha) return yomTov
        if (date.dayOfWeek != DayOfWeek.SATURDAY) return yomTov ?: "Shabbat"
        return when (jc.yomTovIndex) {
            JewishCalendar.CHOL_HAMOED_PESACH -> "$CHOL_HAMOED Pesach"
            JewishCalendar.CHOL_HAMOED_SUCCOS -> "$CHOL_HAMOED Sukkot"
            else -> PARSHAH[jc.parshah]?.let { "Shabbat $it" } ?: "Shabbat"
        }
    }

    private val PARSHAH: Map<Parshah, String> = mapOf(
        Parshah.BERESHIS to "Bereshit", Parshah.NOACH to "Noach", Parshah.LECH_LECHA to "Lech Lecha",
        Parshah.VAYERA to "Vayera", Parshah.CHAYEI_SARA to "Chayei Sarah", Parshah.TOLDOS to "Toldot",
        Parshah.VAYETZEI to "Vayetzei", Parshah.VAYISHLACH to "Vayishlach", Parshah.VAYESHEV to "Vayeshev",
        Parshah.MIKETZ to "Miketz", Parshah.VAYIGASH to "Vayigash", Parshah.VAYECHI to "Vayechi",
        Parshah.SHEMOS to "Shemot", Parshah.VAERA to "Vaera", Parshah.BO to "Bo",
        Parshah.BESHALACH to "Beshalach", Parshah.YISRO to "Yitro", Parshah.MISHPATIM to "Mishpatim",
        Parshah.TERUMAH to "Terumah", Parshah.TETZAVEH to "Tetzaveh", Parshah.KI_SISA to "Ki Tisa",
        Parshah.VAYAKHEL to "Vayakhel", Parshah.PEKUDEI to "Pekudei", Parshah.VAYIKRA to "Vayikra",
        Parshah.TZAV to "Tzav", Parshah.SHMINI to "Shemini", Parshah.TAZRIA to "Tazria",
        Parshah.METZORA to "Metzora", Parshah.ACHREI_MOS to "Acharei Mot", Parshah.KEDOSHIM to "Kedoshim",
        Parshah.EMOR to "Emor", Parshah.BEHAR to "Behar", Parshah.BECHUKOSAI to "Bechukotai",
        Parshah.BAMIDBAR to "Bamidbar", Parshah.NASSO to "Naso", Parshah.BEHAALOSCHA to "Beha'alotcha",
        Parshah.SHLACH to "Shelach", Parshah.KORACH to "Korach", Parshah.CHUKAS to "Chukat",
        Parshah.BALAK to "Balak", Parshah.PINCHAS to "Pinchas", Parshah.MATOS to "Matot",
        Parshah.MASEI to "Masei", Parshah.DEVARIM to "Devarim", Parshah.VAESCHANAN to "Vaetchanan",
        Parshah.EIKEV to "Eikev", Parshah.REEH to "Re'eh", Parshah.SHOFTIM to "Shoftim",
        Parshah.KI_SEITZEI to "Ki Teitzei", Parshah.KI_SAVO to "Ki Tavo", Parshah.NITZAVIM to "Nitzavim",
        Parshah.VAYEILECH to "Vayeilech", Parshah.HAAZINU to "Ha'azinu",
        Parshah.VZOS_HABERACHA to "Vezot Haberachah",
        Parshah.VAYAKHEL_PEKUDEI to "Vayakhel-Pekudei", Parshah.TAZRIA_METZORA to "Tazria-Metzora",
        Parshah.ACHREI_MOS_KEDOSHIM to "Acharei Mot-Kedoshim", Parshah.BEHAR_BECHUKOSAI to "Behar-Bechukotai",
        Parshah.CHUKAS_BALAK to "Chukat-Balak", Parshah.MATOS_MASEI to "Matot-Masei",
        Parshah.NITZAVIM_VAYEILECH to "Nitzavim-Vayeilech",
    )
}
