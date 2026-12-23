package app.sidiya.capture

import androidx.room.withTransaction
import app.sidiya.data.dao.RawNotificationDao
import app.sidiya.data.dao.SourceAppDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.db.AppDatabase
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.RawNotificationEntity
import app.sidiya.data.entity.RawStatus
import app.sidiya.data.entity.TransactionEntity
import app.sidiya.data.entity.TxStatus
import app.sidiya.parsing.ParseResult
import app.sidiya.parsing.TextNormalizer
import app.sidiya.parsing.TransactionParser
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Spec §5.5: dedupe, save raw, parse, create pending transactions, all in one database transaction. */
@Singleton
class IngestPipeline @Inject constructor(
    private val db: AppDatabase,
    private val rawDao: RawNotificationDao,
    private val txDao: TransactionDao,
    private val sourceDao: SourceAppDao,
    private val parser: TransactionParser,
    private val redaction: Redaction,
) {
    private class Payment(val parsed: ParseResult, val at: Long)
    private class Reading(val status: RawStatus, val payments: List<Payment> = emptyList())

    /** Returns the ids of the new pending transactions. */
    suspend fun ingest(n: CapturedNotification): List<Long> = db.withTransaction {
        val hash = contentHash(n)
        // Catching up after a reconnect sees what is still in the shade: nothing new to record.
        if (rawDao.countExact(n.key, n.postTime, hash) > 0) return@withTransaction emptyList()
        val raw = n.toEntity(hash)
        if (rawDao.countHashInWindow(hash, n.postTime - RAW_WINDOW_MS, n.postTime + RAW_WINDOW_MS) > 0) {
            rawDao.insert(raw.copy(status = RawStatus.DUPLICATE))
            return@withTransaction emptyList()
        }
        val reading = read(raw, beforeId = Long.MAX_VALUE)
        val rawId = rawDao.insert(raw.copy(status = reading.status))
        reading.payments.map { txDao.insert(it.toEntity(rawId, raw.packageName)) }
    }

    /**
     * §4.2: reads the saved texts again after the rules improved. A payment the user has touched is never changed.
     * Returns how many notifications were read again.
     */
    suspend fun reprocessOutdated(): Int {
        val old = rawDao.outdated(TransactionParser.VERSION)
        old.forEach { reprocess(it.id) }
        return old.size
    }

    suspend fun reprocess(rawId: Long) = db.withTransaction {
        val raw = rawDao.get(rawId) ?: return@withTransaction
        if (raw.title == null && raw.body() == null) return@withTransaction // restored without its text
        val existing = txDao.forRaw(rawId)
        if (existing.any { it.userEdited || it.status != TxStatus.PENDING }) {
            rawDao.update(raw.copy(parserVersion = TransactionParser.VERSION))
            return@withTransaction
        }
        val reading = read(raw, beforeId = rawId)
        reading.payments.forEachIndexed { i, p ->
            val new = p.toEntity(rawId, raw.packageName)
            existing.getOrNull(i)?.let { txDao.update(new.copy(id = it.id, note = it.note, createdAt = it.createdAt)) } ?: txDao.insert(new)
        }
        existing.drop(reading.payments.size).forEach { txDao.delete(it.id) }
        rawDao.update(raw.copy(status = reading.status, parserVersion = TransactionParser.VERSION))
    }

    /** "This is a payment" in the capture log: the user overrules the parser. Returns the new transaction. */
    suspend fun markAsPayment(rawId: Long): Long? = db.withTransaction {
        val raw = rawDao.get(rawId) ?: return@withTransaction null
        txDao.forRaw(rawId).firstOrNull()?.let { return@withTransaction it.id }
        val payment = Payment(parser.extract(join(raw.title, raw.body())), raw.postTime)
        rawDao.update(raw.copy(status = RawStatus.PARSED, parserVersion = TransactionParser.VERSION))
        txDao.insert(payment.toEntity(rawId, raw.packageName).copy(userEdited = true))
    }

    private suspend fun read(raw: RawNotificationEntity, beforeId: Long): Reading {
        if (redaction.isHidden(raw.text) || redaction.isHidden(raw.bigText)) return Reading(RawStatus.FAILED)
        val promo = isPromoChannel(raw.channel)
        val parsed = segments(raw, beforeId).map { Payment(parser.parse(join(raw.title, it.text), promo), it.time ?: raw.postTime) }
        if (parsed.isEmpty()) return Reading(RawStatus.DUPLICATE) // every line was seen before
        val payments = parsed.filter { it.parsed.status == RawStatus.PARSED }
        val new = payments.filterNot { isSeenElsewhere(it, raw.packageName) }
        return when {
            new.isNotEmpty() -> Reading(RawStatus.PARSED, new)
            payments.isNotEmpty() -> Reading(RawStatus.DUPLICATE) // the same payment by SMS and from the app
            parsed.all { it.parsed.status == RawStatus.FAILED } -> Reading(RawStatus.FAILED)
            else -> Reading(RawStatus.NOT_TRANSACTION)
        }
    }

    /** What to parse: each new message on its own, or one text when the lines only describe one payment. */
    private suspend fun segments(raw: RawNotificationEntity, beforeId: Long): List<Line> {
        val lines = Lines.decode(raw.textLinesJson)
        if (lines.isEmpty()) return listOf(Line(raw.body().orEmpty()))
        val earlier = rawDao.earlierForKey(raw.notificationKey, raw.postTime - HISTORY_MS, raw.postTime, beforeId)
        val fresh = Lines.fresh(lines, earlier.map { Lines.decode(it.textLinesJson) }.filter { it.isNotEmpty() })
        if (fresh.isEmpty() || fresh.all { it.time != null }) return fresh
        // "Montant: 500 MRU" / "Solde: 3 000 MRU" on two lines is one payment, not two.
        val withAmount = fresh.count { line -> parser.parse(join(raw.title, line.text)).let { it.status == RawStatus.PARSED && it.amountMinor != null } }
        return if (withAmount > 1) fresh else listOf(Line(fresh.joinToString("\n") { it.text }))
    }

    private suspend fun isSeenElsewhere(p: Payment, packageName: String): Boolean {
        val amount = p.parsed.amountMinor ?: return false
        if (p.parsed.direction == Direction.UNKNOWN) return false
        val fromSms = sourceDao.get(packageName)?.isSmsApp ?: return false
        return txDao.findSamePayment(amount, p.parsed.direction, fromSms, p.at - TX_WINDOW_MS, p.at + TX_WINDOW_MS) != null
    }

    private fun Payment.toEntity(rawId: Long, packageName: String): TransactionEntity {
        val now = System.currentTimeMillis()
        return TransactionEntity(
            rawNotificationId = rawId,
            sourcePackage = packageName,
            occurredAt = at,
            amountMinor = parsed.amountMinor,
            feeMinor = parsed.feeMinor,
            direction = parsed.direction,
            counterpartyRaw = parsed.counterpartyRaw,
            counterpartyKey = parsed.counterpartyKey,
            categoryId = null,
            status = TxStatus.PENDING,
            classifiedBy = null,
            classifiedAt = null,
            amountConfidence = parsed.confidence,
            balanceAfterMinor = parsed.balanceMinor,
            createdAt = now,
            updatedAt = now,
        )
    }

    private fun CapturedNotification.toEntity(hash: String) = RawNotificationEntity(
        packageName = packageName,
        notificationKey = key,
        postTime = postTime,
        receivedAt = receivedAt,
        title = title,
        text = text,
        bigText = bigText,
        subText = subText,
        textLinesJson = Lines.encode(lines),
        contentHash = hash,
        status = RawStatus.PARSED,
        parserVersion = TransactionParser.VERSION,
        channel = channel,
    )

    companion object {
        private const val RAW_WINDOW_MS = 2 * 60_000L
        private const val TX_WINDOW_MS = 3 * 60_000L
        private const val HISTORY_MS = 3 * 24 * 60 * 60_000L
        private val PROMO = listOf("promo", "marketing", "advert", "publicit", "offer", "offre", "campaign", "عروض", "ترويج", "إعلان")

        fun join(title: String?, body: String?): String =
            listOfNotNull(title?.takeIf(String::isNotBlank), body?.takeIf(String::isNotBlank)).joinToString("\n")

        fun RawNotificationEntity.body(): String? {
            val lines = Lines.decode(textLinesJson)
            return if (lines.isNotEmpty()) lines.joinToString("\n") { it.text } else bigText?.takeIf(String::isNotBlank) ?: text
        }

        fun isPromoChannel(channel: String?): Boolean = channel != null && PROMO.any { channel.contains(it, ignoreCase = true) }

        /** The posting time is left out on purpose, so a re-posted notification matches itself (§5.4). */
        fun contentHash(n: CapturedNotification): String {
            val body = TextNormalizer.forKeywords(
                listOfNotNull(n.title, n.text, n.bigText).joinToString("\n") + n.lines.joinToString("\n") { it.text + (it.time ?: "") },
            )
            val digest = MessageDigest.getInstance("SHA-256").digest("${n.packageName}|$body".toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
