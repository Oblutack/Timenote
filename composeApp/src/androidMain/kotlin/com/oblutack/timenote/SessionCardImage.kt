package com.oblutack.timenote

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.oblutack.timenote.feature_history.domain.SessionCard
import com.oblutack.timenote.feature_history.presentation.CardStyle

private const val WIDTH = 1080
private const val PAD = 72f

/** Draws a [SessionCard] as a picture: date, title, folder and tags, the time worked, breaks and total, and the strip with its notes. */
fun renderSessionCard(card: SessionCard, style: CardStyle): Bitmap {
    fun text(color: Int, size: Float, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    val inner = (WIDTH - 2 * PAD).toInt()
    fun layout(s: String, paint: TextPaint, lines: Int) = StaticLayout.Builder.obtain(s, 0, s.length, paint, inner)
        .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()

    val dateLayout = layout(card.dateLine, text(style.textMuted, 36f), 1)
    val titleLayout = layout(card.title, text(style.text, 68f, bold = true), 3)
    val placeLayout = card.placeLine.takeIf { it.isNotBlank() }?.let { layout(it, text(style.textMuted, 38f), 1) }
    val focusPaint = text(style.text, 132f, bold = true)
    val labelPaint = text(style.textMuted, 34f)
    val valuePaint = text(style.text, 52f, bold = true)
    val ratingPaint = text(style.accent, 52f)
    val footerPaint = text(style.textMuted, 32f)

    val gap = 36f
    var height = PAD + dateLayout.height + 20f + titleLayout.height
    if (placeLayout != null) height += 20f + placeLayout.height
    height += gap * 2 + focusPaint.textSize + 24f + labelPaint.textSize          // the time worked and its label
    height += gap + labelPaint.textSize + 8f + valuePaint.textSize               // breaks and total
    height += gap * 1.5f + 36f                                                   // the strip with the dots of its notes
    if (card.rating != null) height += gap + ratingPaint.textSize
    height += gap * 1.5f + footerPaint.textSize + PAD

    val bitmap = Bitmap.createBitmap(WIDTH, height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(style.background)

    var y = PAD
    fun draw(l: StaticLayout) { canvas.save(); canvas.translate(PAD, y); l.draw(canvas); canvas.restore(); y += l.height }
    draw(dateLayout); y += 20f
    draw(titleLayout)
    if (placeLayout != null) { y += 20f; draw(placeLayout) }

    y += gap * 2 + focusPaint.textSize
    canvas.drawText(card.focus, PAD, y, focusPaint)
    y += 24f + labelPaint.textSize
    canvas.drawText("focus", PAD, y, labelPaint)

    y += gap + labelPaint.textSize
    val rightColumn = PAD + inner / 2f
    canvas.drawText("Breaks", PAD, y, labelPaint)
    canvas.drawText("Total", rightColumn, y, labelPaint)
    y += 8f + valuePaint.textSize
    canvas.drawText(card.breaks, PAD, y, valuePaint)
    canvas.drawText(card.total, rightColumn, y, valuePaint)

    // the strip: work and break stretches in the order they happened, a dot on every note
    y += gap * 1.5f
    val barTop = y + 4f
    val barHeight = 28f
    val total = card.strip.totalSeconds.coerceAtLeast(1)
    val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    val barRect = RectF(PAD, barTop, PAD + inner, barTop + barHeight)
    canvas.save()
    val clip = android.graphics.Path().apply { addRoundRect(barRect, barHeight / 2, barHeight / 2, android.graphics.Path.Direction.CW) }
    canvas.clipPath(clip)
    if (card.strip.segments.isEmpty()) {
        bar.color = style.work
        canvas.drawRect(barRect, bar)
    } else {
        var x = PAD
        card.strip.segments.forEach { seg ->
            val w = inner * seg.seconds / total.toFloat()
            bar.color = if (seg.kind == com.oblutack.timenote.feature_timer.domain.StripKind.WORK) style.work else style.pause
            canvas.drawRect(x, barTop, x + w, barTop + barHeight, bar)
            x += w
        }
    }
    canvas.restore()
    val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    card.strip.noteAtSeconds.forEach { at ->
        val cx = PAD + inner * at / total.toFloat()
        dot.color = style.background
        canvas.drawCircle(cx, barTop + barHeight / 2, 11f, dot)
        dot.color = style.text
        canvas.drawCircle(cx, barTop + barHeight / 2, 7f, dot)
    }
    y = barTop + barHeight

    card.rating?.let {
        y += gap + ratingPaint.textSize
        val outer = ratingPaint.textSize / 2
        val rating = it.coerceIn(1, 5)
        repeat(5) { index ->
            val star = starPath(PAD + outer + index * (outer * 2 + 12f), y - outer, outer)
            ratingPaint.style = if (index < rating) Paint.Style.FILL else Paint.Style.STROKE
            ratingPaint.strokeWidth = 4f
            canvas.drawPath(star, ratingPaint)
        }
    }

    y += gap * 1.5f + footerPaint.textSize
    canvas.drawText("Timenote", PAD, y, footerPaint)
    return bitmap
}

/** A five-pointed star with its points [radius] from the middle. */
private fun starPath(cx: Float, cy: Float, radius: Float) = android.graphics.Path().apply {
    repeat(10) { i ->
        val r = if (i % 2 == 0) radius else radius * 0.45f
        val angle = Math.PI / 5 * i - Math.PI / 2
        val x = cx + (r * kotlin.math.cos(angle)).toFloat()
        val y = cy + (r * kotlin.math.sin(angle)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
