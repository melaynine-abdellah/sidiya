package app.sidiya.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sidiya.data.entity.CategoryEntity
import app.sidiya.ui.format.LocalFormat
import app.sidiya.ui.stage.inTurn
import app.sidiya.ui.theme.SidiyaColors
import app.sidiya.ui.three.Key
import app.sidiya.ui.three.Look
import app.sidiya.ui.three.pane

/** The 4-column category grid from the Classify design. Suggested tiles have an ember ring. In a sheet its rows come after [order] other things. */
@Composable
fun CategoryGrid(
    categories: List<CategoryEntity>,
    selected: Long?,
    suggested: Set<Long> = emptySet(),
    order: Int = 0,
    onPick: (CategoryEntity) -> Unit,
) {
    val format = LocalFormat.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.chunked(4).forEachIndexed { i, row ->
            // Names take one or two lines; the tiles of a row are as tall as the tallest.
            Row(Modifier.inTurn(order + i).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    val isSel = c.id == selected
                    val isSug = c.id in suggested
                    Key(
                        { onPick(c) }, Modifier.weight(1f).fillMaxHeight(), selected = isSel, radius = 14.dp,
                        look = if (isSel) Look.Ember else if (isSug) Look.Suggested else Look.Glass,
                    ) {
                      Column(Modifier.fillMaxHeight().padding(vertical = 13.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        LineIcon(CategoryIcons.of(c.icon), tint = if (isSel) Color.White else if (isSug) SidiyaColors.EmberLight else SidiyaColors.Text, size = 24.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            format.category(c), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            maxLines = 2, lineHeight = 15.sp, color = SidiyaColors.Text, overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val on = animateFloatAsState(if (selected) 1f else 0f, tween(220), label = "chip")
    val ink by animateColorAsState(if (selected) SidiyaColors.Text else SidiyaColors.Muted, tween(220), label = "ink")
    Box(
        modifier
            .heightIn(min = 42.dp)
            .clip(CircleShape)
            .drawBehind { pane(Look.Glass, 24.dp, 0.6f * (1 - on.value)); pane(Look.Bright, 24.dp, on.value) }
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ink, maxLines = 1)
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = SidiyaColors.Muted, modifier = modifier.fillMaxWidth().padding(bottom = 8.dp))
}
