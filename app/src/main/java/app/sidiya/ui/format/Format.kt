package app.sidiya.ui.format

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.staticCompositionLocalOf
import app.sidiya.R
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryTotal
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.data.prefs.AppPrefs
import app.sidiya.data.repo.Accounts
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the app writes with digits or names in it. One place decides the language and the look. */
class Format(private val res: Resources, val style: MoneyStyle = MoneyStyle()) {
    val arabic: Boolean = res.configuration.locales[0].language == "ar"
    private val digits = arabic && style.arabicDigits
    private val locale: Locale = if (arabic) Locale.forLanguageTag("ar-MR-u-nu-latn") else Locale.ENGLISH
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** For the clock, which writes its digits itself. */
    val clock: Locale = if (digits) Locale.forLanguageTag("ar-MR-u-nu-arab") else locale

    val currency: String = res.getString(if (style.oldOuguiya) R.string.currency_old else R.string.currency)

    /** Digits are set apart from the text around them, so a sign or a separator keeps its side in Arabic. */
    fun money(minor: Long, sign: String = ""): String = apart(sign + Money.format(minor, style.copy(arabicDigits = digits)))

    fun moneyWithCurrency(minor: Long): String = res.getString(R.string.amount_currency, money(minor), currency)

    fun number(n: Number): String = n.toString().let { if (digits) Money.toArabicDigits(it) else it }

    fun time(at: Long): String = date(at, "HH:mm")
    fun time(minuteOfDay: Int): String = write(DateTimeFormatter.ofPattern("HH:mm", locale).format(LocalTime.of(minuteOfDay / 60 % 24, minuteOfDay % 60)))
    fun day(at: Long): String = day(dateOf(at))
    fun day(day: LocalDate): String {
        val year = if (day.year != LocalDate.now(zone).year) " yyyy" else ""
        return write(DateTimeFormatter.ofPattern((if (arabic) "d MMMM" else "MMM d") + year, locale).format(day))
    }
    fun dayTime(at: Long): String = res.getString(R.string.day_time, day(at), time(at))
    fun month(month: YearMonth): String = write(DateTimeFormatter.ofPattern("MMMM", locale).format(month))
    fun monthYear(month: YearMonth): String = write(DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(month))

    /** "Today", "Yesterday", or "Monday, Dec 8". */
    fun dayTitle(day: LocalDate): String {
        val today = LocalDate.now(zone)
        return when (day) {
            today -> res.getString(R.string.today)
            today.minusDays(1) -> res.getString(R.string.yesterday)
            else -> weekday(day)
        }
    }

    fun letter(day: DayOfWeek): String = day.getDisplayName(TextStyle.NARROW, locale)
    fun weekday(day: LocalDate): String = res.getString(R.string.weekday_day, DateTimeFormatter.ofPattern("EEEE", locale).format(day), day(day))

    fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
        val minutes = ((now - at) / 60_000).coerceAtLeast(0).toInt()
        return when {
            minutes < 1 -> res.getString(R.string.just_now)
            minutes < 60 -> plural(R.plurals.minutes_ago, minutes)
            minutes < 60 * 24 -> plural(R.plurals.hours_ago, minutes / 60)
            else -> plural(R.plurals.days_ago, minutes / (60 * 24))
        }
    }

    fun plural(id: Int, n: Int, vararg more: Any): String = res.getQuantityString(id, n, number(n), *more)

    // ---- names

    fun category(c: CategoryEntity): String = name(if (arabic) c.nameAr else c.nameEn)
    fun category(c: CategoryTotal): String = name(if (arabic) c.nameAr else c.nameEn)
    fun category(i: TransactionListItem): String? = (if (arabic) i.categoryAr else i.categoryEn)?.let(::name)

    fun account(key: String?, label: String?): String = when {
        key == Accounts.CASH -> res.getString(R.string.cash)
        label != null -> name(label)
        key == "debug.simulator" -> res.getString(R.string.simulator)
        key == "com.android.shell" -> "adb"
        key == null -> res.getString(R.string.unknown_account)
        else -> name(key)
    }

    fun account(i: TransactionListItem): String = account(i.tx.sourcePackage, i.sourceLabel)

    /** A phone number for places others can see, such as a notification: 22•••• 45 (§7.2). */
    fun masked(party: String): String =
        if (party.length == 8 && party.all(Char::isDigit)) apart(write(party.take(2) + "••••" + party.takeLast(2))) else name(party)

    /** Names and numbers from a notification may run in the other direction than the text around them. */
    fun party(raw: String): String = if (raw.all { it.isDigit() || it in "+*•" }) apart(write(raw)) else name(raw)

    /** A Latin name in Arabic text, or the reverse, would pull the numbers next to it to its own side. */
    private fun name(s: String) = if (s.any { if (arabic) it in 'A'..'z' else it in '\u0600'..'\u06FF' }) "\u2068$s\u2069" else s
    private fun apart(s: String) = "\u2066$s\u2069"
    private fun write(s: String) = if (digits) Money.toArabicDigits(s) else s
    private fun date(at: Long, pattern: String) = write(DateTimeFormatter.ofPattern(pattern, locale).format(Instant.ofEpochMilli(at).atZone(zone)))
    private fun dateOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
}

/** First and last moment of the month in the phone's time zone (§4.2); the end belongs to the next month. */
fun YearMonth.bounds(zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> =
    atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

/** Set by SidiyaTheme. */
val LocalFormat = staticCompositionLocalOf<Format> { error("No Format: wrap the screen in SidiyaTheme") }

/** The same formats outside the screens, for notifications. */
@Singleton
class FormatFactory @Inject constructor(@ApplicationContext private val context: Context, private val prefs: AppPrefs) {
    /** The application context in the language chosen for the app. */
    fun localized(): Context = AppLanguage.wrap(context)

    suspend fun create(): Format = Format(localized().resources, prefs.current().money)
}
