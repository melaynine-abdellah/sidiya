package app.sidiya.capture

import android.annotation.SuppressLint
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** §13: from Android 15 the system hides the text of notifications it thinks hold a code. Such a payment cannot be read. */
@Singleton
class Redaction @Inject constructor(@ApplicationContext private val context: Context) {

    fun isHidden(text: String?): Boolean = text != null && text.trim() in phrases

    private val phrases: Set<String> by lazy { KNOWN + listOfNotNull(fromSystem()) }

    @SuppressLint("DiscouragedApi") // The phrase is the system's own, in the phone's language.
    private fun fromSystem(): String? = runCatching {
        val id = context.resources.getIdentifier("redacted_notification_message", "string", "android")
        if (id != 0) context.resources.getString(id) else null
    }.getOrNull()

    private companion object {
        val KNOWN = setOf("Sensitive notification content hidden", "تم إخفاء المحتوى الحساس في الإشعار")
    }
}
