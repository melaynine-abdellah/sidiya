package app.sidiya.classify

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import app.sidiya.MainActivity
import app.sidiya.R
import app.sidiya.data.dao.CategoryDao
import app.sidiya.data.dao.TransactionDao
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.ui.format.Format
import app.sidiya.ui.format.FormatFactory
import app.sidiya.ui.notify.Notifications
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Spec §7.2: "What was this for?", with the two likeliest categories one tap away. */
@Singleton
class ClassifyNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val txDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val suggestions: SuggestionEngine,
    private val formats: FormatFactory,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    suspend fun ask(txId: Long) {
        val item = txDao.item(txId) ?: return
        val ctx = formats.localized()
        val f = formats.create()
        val party = item.tx.counterpartyRaw?.let { f.masked(it) }?.let {
            ctx.getString(if (item.tx.direction == Direction.IN) R.string.ask_from else R.string.ask_to, it)
        }
        val builder = Notifications.builder(ctx, Notifications.ASK)
            .setContentTitle(title(ctx, f, item))
            .setContentText(listOfNotNull(party, ctx.getString(if (item.tx.amountMinor == null) R.string.ask_type_amount else R.string.ask_question)).joinToString(" · "))
            .setWhen(item.tx.occurredAt).setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP)
            .setContentIntent(openSheet(txId))
            // Amounts stay off the lock screen when the phone is set to hide them.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(Notifications.builder(ctx, Notifications.ASK).setContentTitle(ctx.getString(R.string.ask_hidden)).build())
        if (item.tx.amountMinor != null) {
            val likely = suggestions.suggest(item.tx, categoryDao.active())
            likely.forEach { c ->
                builder.addAction(0, "${c.emoji} ${f.category(c)}".trim(), classifyDirectly(txId, c.id, likely.map { it.id }))
            }
        }
        builder.addAction(0, ctx.getString(R.string.ask_other), openSheet(txId))
        Notifications.post(context, TAG, txId.toInt(), builder)
        updateGroup(ctx, f)
    }

    /** Runs as long as the process: a payment settled anywhere, on any screen, takes its question away. */
    suspend fun removeAnswered() {
        txDao.observePendingItems().map { items -> items.map { it.tx.id.toInt() }.toSet() }.distinctUntilChanged().collect { pending ->
            val shown = asked()
            shown.filter { it !in pending }.forEach { Notifications.cancel(context, TAG, it) }
            if (shown.none { it in pending }) Notifications.cancel(context, TAG_GROUP, 0)
        }
    }

    fun dismiss(txId: Long) = Notifications.cancel(context, TAG, txId.toInt())

    private fun asked(): List<Int> = runCatching { manager.activeNotifications.filter { it.tag == TAG }.map { it.id } }.getOrDefault(emptyList())

    /** §7.2: more than three open questions fold into one. */
    private fun updateGroup(ctx: Context, f: Format) {
        val n = asked().size
        if (n <= 3) return
        Notifications.post(
            context, TAG_GROUP, 0,
            Notifications.builder(ctx, Notifications.ASK)
                .setContentTitle(f.plural(R.plurals.review_waiting, n))
                .setGroup(GROUP).setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setContentIntent(MainActivity.open(context, MainActivity.REVIEW)),
        )
    }

    private fun title(ctx: Context, f: Format, item: TransactionListItem): String {
        val account = f.account(item)
        val amount = item.tx.amountMinor?.let(f::moneyWithCurrency) ?: return ctx.getString(R.string.ask_no_amount, account)
        val text = when (item.tx.direction) {
            Direction.OUT -> R.string.ask_paid
            Direction.IN -> R.string.ask_received
            Direction.UNKNOWN -> R.string.ask_payment
        }
        return ctx.getString(text, amount, account)
    }

    /** The address makes each intent its own: without it Android would reuse the extras of another payment. */
    private fun classifyDirectly(txId: Long, categoryId: Long, suggested: List<Long>): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ClassifyActionReceiver::class.java)
                .setData(Uri.parse("sidiya://classify/$txId/$categoryId"))
                .putExtra(ClassifyActionReceiver.TX, txId)
                .putExtra(ClassifyActionReceiver.CATEGORY, categoryId)
                .putExtra(ClassifyActionReceiver.SUGGESTED, suggested.toLongArray()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Straight to the activity: Android 12+ does not let a receiver open one. */
    private fun openSheet(txId: Long): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, ClassifyActivity::class.java)
                .setData(Uri.parse("sidiya://classify/$txId"))
                .putExtra(ClassifyActivity.TX, txId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private companion object {
        const val TAG = "tx"
        const val TAG_GROUP = "tx_group"
        const val GROUP = "pending_tx"
    }
}
