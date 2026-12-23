package com.oblutack.timenote.feature_history.presentation

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oblutack.timenote.feature_history.domain.MentionView
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.ui.theme.BackgroundDark
import com.oblutack.timenote.ui.theme.SurfaceDark
import com.oblutack.timenote.ui.theme.TextPrimary
import com.oblutack.timenote.ui.theme.TextSecondary
import com.oblutack.timenote.ui.theme.TnShape
import com.oblutack.timenote.ui.theme.TnTheme
import com.oblutack.timenote.ui.theme.TnType

/** Shows `@[Title](id)` as a chip-like `@Title` while the text underneath stays as it is stored. */
private class MentionTransformation(private val accent: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val view = MentionView(text.text)
        val shown = buildAnnotatedString {
            append(view.shown)
            view.spans.forEach { addStyle(SpanStyle(color = accent, background = accent.copy(alpha = 0.15f), fontWeight = FontWeight.Medium), it.shownStart, it.shownEnd) }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = view.toShown(offset).coerceIn(0, view.shown.length)
            override fun transformedToOriginal(offset: Int) = view.toOriginal(offset).coerceIn(0, text.length)
        }
        return TransformedText(shown, mapping)
    }
}

/** The text of a session, edited where it is read: no sheet, no Save. Changes are kept as they are made (the screen autosaves). */
@Composable
fun InlineDescriptionEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    accent: Color,
    focusRequester: FocusRequester,
    pageBottomPx: Int = 0,
    keepVisible: suspend (topPx: Float, bottomPx: Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    // the page follows the cursor: while writing, and when the keyboard or the bar moves the end of the page ([pageBottomPx]).
    // [keepVisible] gets the place of the cursor's line in the window; a BringIntoViewRequester loses its request when the page shrinks
    val field = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val transformation = remember(accent) { MentionTransformation(accent) }
    val marginPx = with(LocalDensity.current) { 12.dp.toPx() }
    val showCursor by rememberUpdatedState<suspend () -> Unit> {
        val shown = layout ?: return@rememberUpdatedState
        val at = transformation.filter(AnnotatedString(value.text)).offsetMapping.originalToTransformed(value.selection.end)
        val line = shown.getCursorRect(at.coerceIn(0, shown.layoutInput.text.length))
        val top = field[0]?.takeIf { it.isAttached }?.positionInWindow()?.y ?: return@rememberUpdatedState
        keepVisible(top + line.top - marginPx, top + line.bottom + marginPx)
    }
    LaunchedEffect(value.text, value.selection, layout) { withFrameNanos { }; showCursor() }
    // the keyboard slides in over many frames: only its last position counts
    LaunchedEffect(pageBottomPx) { delay(120); showCursor() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 120.dp).onGloballyPositioned { field[0] = it }.focusRequester(focusRequester),
        onTextLayout = { layout = it },
        textStyle = TextStyle(fontSize = TnType.BodyLarge, color = TextPrimary, lineHeight = 24.sp),
        cursorBrush = SolidColor(accent),
        visualTransformation = transformation,
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty()) Text("Start typing...", color = TextSecondary, fontSize = TnType.BodyLarge)
                inner()
            }
        }
    )
}

/**
 * The bar above the keyboard while the text is edited: bold, italic, heading, checklist, bullet, undo, redo and Done. With a
 * `@` typed, the sessions that match are offered above it.
 */
@Composable
fun EditorBar(
    suggestions: List<Timenote>,
    canUndo: Boolean,
    canRedo: Boolean,
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onHeading: () -> Unit,
    onChecklist: () -> Unit,
    onBullet: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPickSuggestion: (Timenote) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().background(SurfaceDark)) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(TextSecondary.copy(alpha = 0.15f)))
        suggestions.forEach { s ->
            Text(
                s.title.ifBlank { "Untitled session" }, color = TextPrimary, fontSize = TnType.Body, maxLines = 1,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPickSuggestion(s) }.padding(horizontal = 24.dp, vertical = 12.dp)
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarButton("Bold", onBold) { Icon(Icons.Default.FormatBold, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp)) }
            BarButton("Italic", onItalic) { Icon(Icons.Default.FormatItalic, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp)) }
            BarButton("Heading", onHeading) { Icon(Icons.Default.Title, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp)) }
            BarButton("Checklist item", onChecklist) { Icon(Icons.Default.CheckBox, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp)) }
            BarButton("Bullet", onBullet) { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp)) }
            BarButton("Undo", onUndo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = if (canUndo) TextPrimary else TextSecondary.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
            }
            BarButton("Redo", onRedo, enabled = canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null, tint = if (canRedo) TextPrimary else TextSecondary.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
            }
        }
        Text(
            "Done", color = TnTheme.colors.accent, fontWeight = FontWeight.Bold, fontSize = TnType.Body,
            modifier = Modifier.clip(TnShape.Pill).clickable(role = Role.Button, onClick = onDone).padding(horizontal = 14.dp, vertical = 10.dp)
        )
        }
    }
}

@Composable
private fun BarButton(description: String, onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.size(44.dp).clip(TnShape.Medium).background(BackgroundDark)
            .border(1.dp, TextSecondary.copy(alpha = 0.15f), TnShape.Medium)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { content() }
}
