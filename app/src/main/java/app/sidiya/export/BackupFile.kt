package app.sidiya.export

import app.sidiya.data.entity.CategoryEntity
import app.sidiya.data.entity.CategoryKind
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Confidence
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.LabelEventEntity
import app.sidiya.data.entity.RawNotificationEntity
import app.sidiya.data.entity.RawStatus
import app.sidiya.data.entity.SourceAppEntity
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.entity.TxStatus
import org.json.JSONArray
import org.json.JSONObject

class NewerBackupException : Exception()

/** What a backup holds. Ids are those of the phone it came from. */
data class BackupFile(
    val createdAt: Long,
    val categories: List<CategoryEntity>,
    val sources: List<SourceAppEntity>,
    val raws: List<RawNotificationEntity>,
    val transactions: List<TransactionEntity>,
    val labels: List<LabelEventEntity>,
    val smsSenders: Set<String>,
) {
    fun toJson(): String = JSONObject()
        .put("version", VERSION)
        .put("createdAt", createdAt)
        .put("categories", array(categories) { c ->
            put("id", c.id).put("nameAr", c.nameAr).put("nameEn", c.nameEn).put("emoji", c.emoji).put("icon", c.icon).put("kind", c.kind.name)
                .put("countsInTotals", c.countsInTotals).put("sortOrder", c.sortOrder).put("archived", c.archived).put("isSystem", c.isSystem)
        })
        .put("sources", array(sources) { s ->
            put("packageName", s.packageName).put("label", s.label).put("enabled", s.enabled).put("isSmsApp", s.isSmsApp).put("addedAt", s.addedAt)
        })
        .put("notifications", array(raws) { r ->
            put("id", r.id).put("packageName", r.packageName).put("notificationKey", r.notificationKey).put("postTime", r.postTime)
                .put("receivedAt", r.receivedAt).putOpt("title", r.title).putOpt("text", r.text).putOpt("bigText", r.bigText)
                .putOpt("subText", r.subText).putOpt("lines", r.textLinesJson).put("contentHash", r.contentHash)
                .put("status", r.status.name).put("parserVersion", r.parserVersion).putOpt("channel", r.channel)
        })
        .put("transactions", array(transactions) { t ->
            put("id", t.id).putOpt("rawNotificationId", t.rawNotificationId).putOpt("sourcePackage", t.sourcePackage).put("occurredAt", t.occurredAt)
                .putOpt("amountMinor", t.amountMinor).putOpt("feeMinor", t.feeMinor).put("currency", t.currency).put("direction", t.direction.name)
                .putOpt("counterpartyRaw", t.counterpartyRaw).putOpt("counterpartyKey", t.counterpartyKey).putOpt("categoryId", t.categoryId)
                .put("status", t.status.name).putOpt("classifiedBy", t.classifiedBy?.name).putOpt("classifiedAt", t.classifiedAt)
                .put("amountConfidence", t.amountConfidence.name).put("userEdited", t.userEdited).putOpt("balanceAfterMinor", t.balanceAfterMinor)
                .putOpt("note", t.note).put("createdAt", t.createdAt).put("updatedAt", t.updatedAt)
        })
        .put("labels", array(labels) { l ->
            put("transactionId", l.transactionId).put("categoryId", l.categoryId).putOpt("previousCategoryId", l.previousCategoryId)
                .put("source", l.source.name).putOpt("suggested", l.suggestedCategoryIds).put("at", l.at)
        })
        .put("smsSenders", JSONArray(smsSenders.toList()))
        .toString()

    companion object {
        private const val VERSION = 1

        fun fromJson(json: String): BackupFile {
            val o = JSONObject(json)
            if (o.getInt("version") > VERSION) throw NewerBackupException()
            return BackupFile(
                createdAt = o.getLong("createdAt"),
                categories = o.list("categories") {
                    CategoryEntity(
                        id = getLong("id"), nameAr = getString("nameAr"), nameEn = getString("nameEn"), emoji = getString("emoji"), icon = getString("icon"),
                        kind = CategoryKind.valueOf(getString("kind")), countsInTotals = getBoolean("countsInTotals"), sortOrder = getInt("sortOrder"),
                        archived = getBoolean("archived"), isSystem = getBoolean("isSystem"),
                    )
                },
                sources = o.list("sources") {
                    SourceAppEntity(getString("packageName"), getString("label"), getBoolean("enabled"), getBoolean("isSmsApp"), getLong("addedAt"))
                },
                raws = o.list("notifications") {
                    RawNotificationEntity(
                        id = getLong("id"), packageName = getString("packageName"), notificationKey = getString("notificationKey"), postTime = getLong("postTime"),
                        receivedAt = getLong("receivedAt"), title = text("title"), text = text("text"), bigText = text("bigText"), subText = text("subText"),
                        textLinesJson = text("lines"), contentHash = getString("contentHash"), status = RawStatus.valueOf(getString("status")),
                        parserVersion = getInt("parserVersion"), channel = text("channel"),
                    )
                },
                transactions = o.list("transactions") {
                    TransactionEntity(
                        id = getLong("id"), rawNotificationId = number("rawNotificationId"), sourcePackage = text("sourcePackage"), occurredAt = getLong("occurredAt"),
                        amountMinor = number("amountMinor"), feeMinor = number("feeMinor"), currency = getString("currency"),
                        direction = Direction.valueOf(getString("direction")), counterpartyRaw = text("counterpartyRaw"), counterpartyKey = text("counterpartyKey"),
                        categoryId = number("categoryId"), status = TxStatus.valueOf(getString("status")),
                        classifiedBy = text("classifiedBy")?.let(ClassifiedBy::valueOf), classifiedAt = number("classifiedAt"),
                        amountConfidence = Confidence.valueOf(getString("amountConfidence")), userEdited = getBoolean("userEdited"),
                        balanceAfterMinor = number("balanceAfterMinor"), note = text("note"), createdAt = getLong("createdAt"), updatedAt = getLong("updatedAt"),
                    )
                },
                labels = o.list("labels") {
                    LabelEventEntity(
                        transactionId = getLong("transactionId"), categoryId = getLong("categoryId"), previousCategoryId = number("previousCategoryId"),
                        source = ClassifiedBy.valueOf(getString("source")), suggestedCategoryIds = text("suggested"), at = getLong("at"),
                    )
                },
                smsSenders = o.getJSONArray("smsSenders").let { a -> (0 until a.length()).map(a::getString).toSet() },
            )
        }

        private fun <T> array(items: List<T>, write: JSONObject.(T) -> Unit) = JSONArray().apply { items.forEach { put(JSONObject().apply { write(it) }) } }
        private fun <T> JSONObject.list(key: String, read: JSONObject.() -> T): List<T> =
            getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONObject(it).read() } }
        private fun JSONObject.text(key: String): String? = if (has(key)) getString(key) else null
        private fun JSONObject.number(key: String): Long? = if (has(key)) getLong(key) else null
    }
}
