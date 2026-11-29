package app.applier.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import app.applier.model.ApplicationStatus
import app.applier.ui.theme.Ap

@Composable
fun ApCard(
    modifier: Modifier = Modifier,
    shape: Shape = Ap.CardShape,
    color: Color = Ap.Card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val m = modifier.fillMaxWidth().clip(shape).background(color).let { if (onClick != null) it.clickable(onClick = onClick) else it }
    Column(m.padding(20.dp), content = content)
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(start = 12.dp, top = 24.dp, bottom = 8.dp),
    style = MaterialTheme.typography.labelMedium, color = Ap.Blue, letterSpacing = 0.4.sp,
)

/** One UI "grouped list" row: big outer radius on first/last item, tight radius between. */
@Composable
fun GroupRow(
    index: Int, count: Int, title: String, subtitle: String? = null, icon: ImageVector? = null,
    iconTint: Color = Ap.Blue, trailing: @Composable (() -> Unit)? = null, onClick: (() -> Unit)? = null,
) {
    val shape = when { count == 1 -> Ap.GroupSingle; index == 0 -> Ap.GroupTop; index == count - 1 -> Ap.GroupBottom; else -> Ap.GroupMid }
    Row(
        Modifier.padding(vertical = 1.dp).fillMaxWidth().clip(shape).background(Ap.Card)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ap.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
    }
}

@Composable
fun Chevron() = Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, null, tint = Ap.TextDim, modifier = Modifier.size(14.dp))

@Composable
fun Pill(text: String, fg: Color, bg: Color) = Box(
    Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 5.dp),
) { Text(text, color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold) }

@Composable
fun StatusPill(s: ApplicationStatus) = when (s) {
    ApplicationStatus.QUEUED -> Pill("Queued", Ap.TextDim, Ap.CardHigh)
    ApplicationStatus.IN_PROGRESS -> Pill("Applying…", Ap.Blue, Ap.BlueSoft)
    ApplicationStatus.NEEDS_INPUT -> Pill("Needs you", Ap.Amber, Ap.AmberSoft)
    ApplicationStatus.READY_TO_SUBMIT -> Pill("Ready to submit", Ap.Amber, Ap.AmberSoft)
    ApplicationStatus.APPLIED -> Pill("Applied", Ap.Green, Ap.GreenSoft)
    ApplicationStatus.FAILED -> Pill("Failed", Ap.Red, Ap.RedSoft)
    ApplicationStatus.SKIPPED -> Pill("Skipped", Ap.TextDim, Ap.CardHigh)
}

@Composable
fun MatchRing(score: Int, size: Int = 52) {
    val color = when { score >= 80 -> Ap.Green; score >= 60 -> Ap.Blue; else -> Ap.Amber }
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 5.dp.toPx(); val inset = w / 2
            val sz = Size(this.size.width - w, this.size.height - w)
            drawArc(Ap.CardHigh, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            drawArc(color, -90f, 360f * score / 100f, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("$score", color = Ap.Text, fontWeight = FontWeight.SemiBold, fontSize = (size / 3.6).sp)
    }
}

@Composable
fun StatTile(value: String, label: String, tint: Color, modifier: Modifier = Modifier) = Column(
    modifier.clip(Ap.CardShape).background(Ap.Card).padding(18.dp),
) {
    Text(value, style = MaterialTheme.typography.headlineMedium, color = tint)
    Text(label, style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, container: Color = Ap.Blue) =
    Button(
        onClick, modifier.fillMaxWidth().height(56.dp), enabled = enabled, shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = Color.White, disabledContainerColor = Ap.CardHigh, disabledContentColor = Ap.TextDim),
    ) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    OutlinedButton(onClick, modifier.height(48.dp), shape = RoundedCornerShape(50), border = BorderStroke(1.dp, Ap.Stroke),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ap.Blue)) { Text(text) }
