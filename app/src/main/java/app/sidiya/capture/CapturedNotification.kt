package app.sidiya.capture

import org.json.JSONArray
import org.json.JSONObject

/** Everything read from a notification. */
data class CapturedNotification(
    val packageName: String,
    val key: String,
    val postTime: Long,
    val receivedAt: Long,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    /** InboxStyle lines or MessagingStyle messages: each may be its own payment (§5.3). */
    val lines: List<Line> = emptyList(),
    val channel: String? = null,
)

/** [time] is known for messages only. */
data class Line(val text: String, val time: Long? = null)

object Lines {
    fun encode(lines: List<Line>): String? {
        if (lines.isEmpty()) return null
        val array = JSONArray()
        lines.forEach { l -> array.put(if (l.time == null) l.text else JSONObject().put("text", l.text).put("time", l.time)) }
        return array.toString()
    }

    /** Also reads what older versions saved: plain strings. */
    fun decode(json: String?): List<Line> {
        if (json == null) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).map { i ->
            val o = array.optJSONObject(i)
            if (o != null) Line(o.optString("text"), o.optLong("time").takeIf { it > 0 }) else Line(array.optString(i))
        }
    }

    /**
     * §5.4: a notification that collects messages is posted again with its old lines each time one is added.
     * [earlier] holds the lines of its previous versions, newest first. Returns only what was not there before.
     */
    fun fresh(lines: List<Line>, earlier: List<List<Line>>): List<Line> {
        if (lines.all { it.time != null }) {
            return lines.filter { l -> earlier.none { old -> old.any { it.text == l.text && (it.time == null || it.time == l.time) } } }
        }
        val last = earlier.firstOrNull().orEmpty()
        if (lines.size == 1 && last.size <= 1) return lines // the same single line, minutes later: a second identical payment
        val before = last.groupingBy { it.text }.eachCount().toMutableMap()
        return lines.filter { l ->
            val n = before[l.text] ?: 0
            if (n > 0) before[l.text] = n - 1
            n == 0
        }
    }
}
