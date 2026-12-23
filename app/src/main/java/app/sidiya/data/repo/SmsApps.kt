package app.sidiya.data.repo

import android.content.Context
import android.provider.Telephony
import app.sidiya.parsing.TextNormalizer

/** §5.6: bank SMS arrive as notifications of the phone's messaging app. */
object SmsApps {
    val packages = setOf(
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.android.messaging",
        "com.samsung.android.messaging",
        "com.oneplus.mms",
        "com.simplemobiletools.smsmessenger",
        "org.fossify.messages",
    )

    fun isSmsApp(context: Context, packageName: String): Boolean =
        packageName in packages || packageName == runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()

    /** The notification's title is the sender. Phones may add to it: "Bankily (2)", "Bankily • SIM 1". */
    fun isFrom(title: String?, senders: Set<String>): Boolean {
        val name = normalize(title ?: return false)
        return senders.any { sender ->
            val s = normalize(sender)
            s.isNotEmpty() && name.startsWith(s) && name.getOrNull(s.length)?.isLetterOrDigit() != true
        }
    }

    private fun normalize(s: String) = TextNormalizer.forKeywords(s).trim()
        .let { if (it.any(Char::isLetter)) it else it.filter(Char::isDigit).removePrefix("00").removePrefix("222") }
}
