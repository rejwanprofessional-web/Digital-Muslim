package com.digitalmuslim.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Build
import android.util.Log
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure Canvas renderer for Waqt HUD.
 *
 * Produces:
 *  - High-precision circular prayer progress ring bitmaps (always 1:1 square, never stretched).
 *  - Optional single-line Bengali text bitmaps rendered with the bundled Kalpurush font.
 *
 * All generated bitmaps are sized to remain comfortably below Android's Binder transaction limit.
 */
internal object WaqtHudRenderer {
    private const val TAG = "WaqtHUD"
    private const val MAX_RING_PX = 260
    private const val MIN_RING_PX = 140

    private const val CYAN_MAIN = 0xFF26EEDF.toInt()
    private const val CYAN_MID = 0xFF14C2B8.toInt()
    private const val CYAN_SOFT = 0xFF0E8F90.toInt()
    private const val CYAN_GLOW = 0x4D26EEDF
    private const val CYAN_HALO = 0x1F26EEDF

    private const val RED_MAIN = 0xFFFF3B4E.toInt()
    private const val RED_MID = 0xFFD9263A.toInt()
    private const val RED_SOFT = 0xFFA31D2D.toInt()
    private const val RED_GLOW = 0x55FF3B4E
    private const val RED_HALO = 0x26FF3B4E

    private const val TRACK_BG = 0xFF10343E.toInt()
    private const val DIAL_INNER = 0xFF05151C.toInt()
    private const val DIAL_CENTER = 0xFF09232D.toInt()
    private const val TICK_COLOR = 0x5288C8CC
    private const val TICK_MAJOR_COLOR = 0x99A8E8EA.toInt()
    private const val TEXT_WHITE = 0xFFF2FAFA.toInt()
    private const val TEXT_SUBTLE = 0xFFB8D6DA.toInt()

    @Volatile
    private var cachedKalpurush: Typeface? = null

    /**
     * Renders the circular Waqt HUD progress ring.
     *
     * Strictly shows the uppercase English prayer name and remaining time (e.g., "02h 35m", "45m").
     * Never renders percentage values inside the ring.
     */
    fun renderRing(
        diameterPx: Int,
        prayerNameEnglish: String,
        remainingText: String,
        progress: Float,
        isEmergency: Boolean,
        showZawalWarningSegment: Boolean = false,
        statusSubLabel: String = ""
    ): Bitmap {
        val size = diameterPx.coerceIn(MIN_RING_PX, MAX_RING_PX)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = size / 2f
        val cy = size / 2f
        val strokeWidth = size * 0.088f
        val glowStroke = strokeWidth * 1.65f
        val ringRadius = (size / 2f) - (size * 0.095f)
        val innerDialRadius = ringRadius - strokeWidth * 0.72f

        val mainColor = if (isEmergency) RED_MAIN else CYAN_MAIN
        val midColor = if (isEmergency) RED_MID else CYAN_MID
        val softColor = if (isEmergency) RED_SOFT else CYAN_SOFT
        val glowColor = if (isEmergency) RED_GLOW else CYAN_GLOW
        val haloColor = if (isEmergency) RED_HALO else CYAN_HALO

        // 1. Subtle outer halo around the entire dial
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, size / 2f,
                intArrayOf(haloColor, Color.TRANSPARENT),
                floatArrayOf(0.62f, 1.0f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, size / 2f, haloPaint)

        // 2. Dark recessed inner dial
        val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy - innerDialRadius * 0.25f, innerDialRadius * 1.25f,
                intArrayOf(DIAL_CENTER, DIAL_INNER),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, innerDialRadius, dialPaint)

        // Subtle inner bezel rim
        val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = if (isEmergency) 0x38FF3B4E else 0x3026EEDF
            this.strokeWidth = size * 0.008f
        }
        canvas.drawCircle(cx, cy, innerDialRadius, bezelPaint)

        // 3. 24 calibration ticks around the inner track
        val tickOuterR = innerDialRadius - size * 0.018f
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 24) {
            val angleRad = Math.toRadians((i * 15.0) - 90.0)
            val isMajor = (i % 6 == 0)
            val tickLen = if (isMajor) size * 0.036f else size * 0.022f
            tickPaint.color = if (isMajor) {
                if (isEmergency) 0xAAFF7A88.toInt() else TICK_MAJOR_COLOR
            } else {
                TICK_COLOR
            }
            tickPaint.strokeWidth = if (isMajor) size * 0.010f else size * 0.006f
            val x1 = cx + (tickOuterR - tickLen) * cos(angleRad).toFloat()
            val y1 = cy + (tickOuterR - tickLen) * sin(angleRad).toFloat()
            val x2 = cx + tickOuterR * cos(angleRad).toFloat()
            val y2 = cy + tickOuterR * sin(angleRad).toFloat()
            canvas.drawLine(x1, y1, x2, y2, tickPaint)
        }

        val arcBounds = RectF(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)

        // 4. Background track circle
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = TRACK_BG
            this.strokeWidth = strokeWidth
        }
        canvas.drawCircle(cx, cy, ringRadius, trackPaint)

        // 4b. Distinct red warning segment on the track indicating upcoming precautionary Zawal window
        if (showZawalWarningSegment && !isEmergency) {
            val zawalTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                color = 0xAAFF3B4E.toInt()
                this.strokeWidth = strokeWidth * 0.92f
            }
            // Place clearly at the final ~18° leading into the 12 o'clock boundary
            canvas.drawArc(arcBounds, -108f, 18f, false, zawalTrackPaint)
        }

        // 5. Progress arc (starts at 12 o'clock = -90 deg)
        val clamped = progress.coerceIn(0f, 1f)
        val sweep = (clamped * 360f).coerceAtLeast(if (clamped > 0f) 4f else 0f)

        if (sweep > 0f) {
            // Soft outer glow pass
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                color = glowColor
                this.strokeWidth = glowStroke
            }
            canvas.drawArc(arcBounds, -90f, sweep, false, glowPaint)

            // Crisp luminous progress arc
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                this.strokeWidth = strokeWidth
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(mainColor, softColor, midColor, mainColor),
                    floatArrayOf(0f, 0.25f, 0.65f, 1f)
                )
            }
            canvas.save()
            canvas.rotate(-90f, cx, cy)
            canvas.drawArc(arcBounds, 0f, sweep, false, arcPaint)
            canvas.restore()

            // 6. Luminous progress leading indicator dot
            val tipRad = Math.toRadians(sweep.toDouble() - 90.0)
            val tipX = cx + ringRadius * cos(tipRad).toFloat()
            val tipY = cy + ringRadius * sin(tipRad).toFloat()

            val dotHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = mainColor
                alpha = 110
            }
            canvas.drawCircle(tipX, tipY, strokeWidth * 0.85f, dotHalo)

            val dotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = mainColor
            }
            canvas.drawCircle(tipX, tipY, strokeWidth * 0.48f, dotOuter)

            val dotCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            canvas.drawCircle(tipX, tipY, strokeWidth * 0.24f, dotCore)
        }

        // 7. Center HUD Typography (NO PERCENTAGE!)
        val prayerText = prayerNameEnglish.uppercase()
        val subText = statusSubLabel.trim().uppercase()
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mainColor
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = if (prayerText.length >= 9) 0.05f else 0.08f
            textSize = size * when {
                prayerText.length >= 9 -> 0.068f
                prayerText.length >= 7 -> 0.085f
                else -> 0.098f
            }
        }

        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            textSize = size * if (remainingText.length >= 6) 0.136f else 0.172f
        }

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isEmergency) 0xCCFF9AA4.toInt() else TEXT_SUBTLE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.06f
            textSize = size * if (subText.length >= 10) 0.050f else 0.056f
        }

        val labelMetrics = labelPaint.fontMetrics
        val timeMetrics = timePaint.fontMetrics
        val gap = size * 0.020f
        val showSub = subText.isNotEmpty() && size >= 150
        val subMetrics = if (showSub) subPaint.fontMetrics else null
        val subGap = if (showSub) size * 0.018f else 0f
        val subHeight = if (subMetrics != null) (subMetrics.descent - subMetrics.ascent) + subGap else 0f
        val totalHeight = (labelMetrics.descent - labelMetrics.ascent) + gap +
            (timeMetrics.descent - timeMetrics.ascent) + subHeight
        val topY = cy - totalHeight / 2f

        val labelBaseline = topY - labelMetrics.ascent
        val timeBaseline = labelBaseline + labelMetrics.descent + gap - timeMetrics.ascent

        canvas.drawText(prayerText, cx, labelBaseline, labelPaint)
        canvas.drawText(remainingText, cx, timeBaseline, timePaint)
        if (showSub && subMetrics != null) {
            val subBaseline = timeBaseline + timeMetrics.descent + subGap - subMetrics.ascent
            canvas.drawText(subText, cx, subBaseline, subPaint)
        }

        return bitmap
    }

    /**
     * Loads the bundled Kalpurush Bengali font safely.
     */
    fun getKalpurushTypeface(context: Context): Typeface? {
        cachedKalpurush?.let { return it }
        return runCatching {
            val tf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.resources.getFont(R.font.kalpurush)
            } else {
                Typeface.DEFAULT
            }
            cachedKalpurush = tf
            tf
        }.onFailure {
            Log.w(TAG, "Failed to load bundled Kalpurush font; falling back to system font", it)
        }.getOrNull()
    }

    /**
     * Renders a crisp single-line Bengali text bitmap using the bundled Kalpurush font.
     * Returns null if text is blank or bitmap creation fails so caller can fall back to TextView.
     */
    fun renderBengaliTextLine(
        context: Context,
        text: String,
        textSizePx: Float,
        color: Int,
        maxWidthPx: Int = 520
    ): Bitmap? {
        if (text.isBlank()) return null
        return runCatching {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                this.textSize = textSizePx
                typeface = getKalpurushTypeface(context) ?: Typeface.DEFAULT
            }
            val measured = paint.measureText(text).toInt().coerceAtLeast(1)
            val width = measured.coerceAtMost(maxWidthPx.coerceAtLeast(60)) + 6
            val fm = paint.fontMetrics
            val height = (fm.descent - fm.ascent).toInt().coerceAtLeast(1) + 4
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val baseline = 2f - fm.ascent
            val display = if (measured > maxWidthPx) {
                var trimmed = text
                while (trimmed.length > 1 && paint.measureText("$trimmed…") > maxWidthPx) {
                    trimmed = trimmed.dropLast(1)
                }
                "$trimmed…"
            } else {
                text
            }
            canvas.drawText(display, 2f, baseline, paint)
            bmp
        }.onFailure {
            Log.w(TAG, "Bengali text bitmap fallback triggered for '$text'", it)
        }.getOrNull()
    }

    fun dpToPx(context: Context, dp: Int): Int {
        val density = context.resources.displayMetrics.density
        return (dp * density).toInt().coerceAtLeast(1)
    }
}
