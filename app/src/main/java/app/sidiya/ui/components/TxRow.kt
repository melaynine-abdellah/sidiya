package app.sidiya.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.R
import app.sidiya.data.entity.ClassifiedBy
import app.sidiya.data.entity.Direction
import app.sidiya.data.entity.TransactionListItem
import app.sidiya.data.entity.TxStatus
import app.sidiya.ui.format.Format
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.rememberTouch
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.glass

/** "+2,500", "-300", or a dash when the notification had no amount. */
fun Format.signed(item: TransactionListItem): String {
    val sign = when (item.tx.direction) { Direction.IN -> "+"; Direction.OUT -> "-"; Direction.UNKNOWN -> "" }
    return item.tx.amountMinor?.let { money(it, sign) } ?: "—"
}

/** The best name for a payment: who, else the note, else its category, else the account. */
fun Format.titleOf(item: TransactionListItem): String =
    item.tx.counterpartyRaw?.let(::party) ?: item.tx.note ?: category(item) ?: account(item)

@Composable
fun TxRow(item: TransactionListItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val format = LocalFormat.current
    val tx = item.tx
    val incoming = tx.direction == Direction.IN
    val touch = rememberTouch()
    Row(
        modifier.then(touch.place).fillMaxWidth().clip(RoundedCornerShape(14.dp)).glass(strength = 0.75f).clickable { touch(); onClick() }.then(touch.content).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Token(if (incoming) SidiyaColors.Green else if (tx.status == TxStatus.PENDING) SidiyaColors.Amber else SidiyaColors.Text) { tint ->
            val icon = if (item.categoryIcon != null) CategoryIcons.of(item.categoryIcon) else if (incoming) R.drawable.ic_in else R.drawable.ic_out
            LineIcon(icon, tint = tint, size = 20.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(format.titleOf(item), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                format.dayTime(tx.occurredAt) + " · " + format.account(item),
                fontSize = 12.sp, color = SidiyaColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(format.signed(item), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (incoming) SidiyaColors.Green else SidiyaColors.Text)
            when {
                tx.status == TxStatus.PENDING -> Pill(stringResource(R.string.to_review), SidiyaColors.Amber, Modifier.padding(top = 4.dp))
                tx.classifiedBy == ClassifiedBy.AUTO -> Pill(stringResource(R.string.automatic), SidiyaColors.Muted, Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** The dark round ground of an icon. */
@Composable
fun Token(tint: Color, size: Dp = 42.dp, content: @Composable (Color) -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF15110F)).glass(size / 2, 0.9f), contentAlignment = Alignment.Center) { content(tint) }
}
