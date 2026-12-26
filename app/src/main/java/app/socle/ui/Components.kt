package app.socle.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Text(
    text: String,
    style: TextStyle = Type.body,
    color: Color = LocalColors.current.ink,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
) = BasicText(
    text, modifier, style.copy(color = color, textAlign = align ?: TextAlign.Unspecified),
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/** Sélecteur à deux positions : Pochette / Visuel, Profils / Genres, Simple / 10 bandes. */
@Composable
fun Segments(options: List<String>, selected: Int, background: Color = Color(0x66000000), onSelect: (Int) -> Unit) {
    val c = LocalColors.current
    Row(Modifier.clip(CircleShape).background(background).height(44.dp).padding(horizontal = 4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.height(44.dp).clip(CircleShape)
                    .selectable(on, role = Role.Tab) { onSelect(i) }
                    .padding(vertical = 4.dp)
                    .background(if (on) c.up else Color.Transparent, CircleShape)
                    .padding(horizontal = 12.dp),
                Alignment.Center,
            ) { Text(o, Type.smallBold, maxLines = 1) }
        }
    }
}

/** Actif : fond à 30 % de la couleur d'accent. */
@Composable
fun Toggle(on: Boolean, label: String, onChange: () -> Unit) {
    val c = LocalColors.current
    val x by animateFloatAsState(if (on) 1f else 0f, tween(150), label = "interrupteur")
    Canvas(
        Modifier.size(56.dp, 44.dp).clip(CircleShape)
            .toggleable(on, role = Role.Switch) { onChange() }
            .semantics { contentDescription = label }
    ) {
        drawRoundRect(
            lerp(c.line, c.accent.copy(alpha = .3f), x), Offset(0f, 6.dp.toPx()), Size(size.width, 32.dp.toPx()),
            CornerRadius(16.dp.toPx()),
        )
        drawCircle(lerp(c.ink, lerp(Color.White, c.accent, .82f), x), 12.dp.toPx(), Offset((16 + 24 * x).dp.toPx(), 22.dp.toPx()))
    }
}

/** Curseur horizontal. [onChange] suit le doigt, [onDone] arrive quand il se lève. */
@Composable
fun Slider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null,
    step: Float = 0f,
    onDone: (Float) -> Unit = {},
    onChange: (Float) -> Unit,
) {
    val c = LocalColors.current
    val density = LocalDensity.current
    var width by remember { mutableIntStateOf(1) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val r = with(density) { 10.dp.toPx() }
    val span = (range.endInclusive - range.start).coerceAtLeast(1e-6f)
    fun at(x: Float): Float {
        val v = range.start + ((x - r) / (width - 2 * r).coerceAtLeast(1f)).coerceIn(0f, 1f) * span
        return if (step > 0) (range.start + Math.round((v - range.start) / step) * step).coerceIn(range) else v
    }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val valueAt by rememberUpdatedState(::at)
    val k = ((value - range.start) / span).coerceIn(0f, 1f)
    Canvas(
        modifier.height(44.dp).onSizeChanged { width = it.width }
            .alpha(if (enabled) 1f else .5f)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range)
                description?.let { stateDescription = it }
                if (enabled) setProgress { change(it.coerceIn(range)); done(it.coerceIn(range)); true } else disabled()
            }
            .then(
                if (!enabled) Modifier else Modifier
                    .pointerInput(Unit) { detectTapGestures { val v = valueAt(it.x); change(v); done(v) } }
                    .draggable(
                        rememberDraggableState { dragX += it; change(valueAt(dragX)) }, Orientation.Horizontal,
                        onDragStarted = { dragX = it.x; change(valueAt(dragX)) },
                        onDragStopped = { done(valueAt(dragX)) },
                    )
            )
    ) {
        val y = size.height / 2; val h = 4.dp.toPx(); val x = r + k * (size.width - 2 * r)
        drawRoundRect(c.line, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(c.accent, Offset(0f, y - h / 2), Size(x, h), CornerRadius(h / 2))
        drawCircle(c.ink, r, Offset(x, y))
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalColors.current
    Box(
        Modifier.height(44.dp).clip(CircleShape).background(if (on) c.accent else c.soft)
            .selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp),
        Alignment.Center,
    ) { Text(text, Type.of(15, 700), if (on) c.on else c.ink, maxLines = 1) }
}

/** Bouton principal, dans la couleur d'accent. */
@Composable
fun Cta(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier.fillMaxWidth(), height: Dp = 56.dp, onClick: () -> Unit) {
    val c = LocalColors.current
    Row(
        modifier.heightIn(min = height).clip(RoundedCornerShape(if (height < 56.dp) 14.dp else 28.dp)).background(c.accent)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 6.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, c.on) }
        Text(text, Type.of(17, 800), c.on, align = TextAlign.Center)
    }
}

/** Action secondaire : texte souligné. */
@Composable
fun TextAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).alpha(if (enabled) 1f else .4f)
            .clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Text(text, Type.bold.copy(textDecoration = TextDecoration.Underline)) }
}

@Composable
fun IconButton(
    icon: ImageVector, label: String, size: Dp = 48.dp, iconSize: Dp = 24.dp, tint: Color = LocalColors.current.ink,
    enabled: Boolean = true, background: Color = Color.Transparent, modifier: Modifier = Modifier, onClick: () -> Unit,
) = Box(
    modifier.size(size).alpha(if (enabled) 1f else .35f).clip(CircleShape).background(background)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label },
    Alignment.Center,
) { Icon(icon, tint, iconSize) }

@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) = Text(text, Type.smallBold, LocalColors.current.dim, modifier)

/** Ligne de réglage, avec son trait en dessous. */
@Composable
fun SettingRow(
    title: String, detail: String? = null, line: Boolean = true, modifier: Modifier = Modifier,
    enabled: Boolean = true, end: @Composable RowScope.() -> Unit,
) {
    val c = LocalColors.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).then(if (line) Modifier.bottomLine(c.line) else Modifier)
            .alpha(if (enabled) 1f else .55f),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (!detail.isNullOrEmpty()) Text(detail, Type.small, c.dim)
        }
        end()
    }
}

fun Modifier.bottomLine(color: Color) = drawBehind {
    val h = 1.dp.toPx()
    drawRect(color, Offset(0f, size.height - h), Size(size.width, h))
}
