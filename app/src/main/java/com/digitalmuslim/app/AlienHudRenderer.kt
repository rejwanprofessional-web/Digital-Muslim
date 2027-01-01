package com.digitalmuslim.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.text.TextPaint
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Native Android Canvas renderer for all 6 frosted-glass Alien-Tech HUD Home Screen widgets (#01–#06).
 *
 * Approximates frosted glass cleanly inside RemoteViews using ~72% opacity dark translucent gradients,
 * subtle specular top-left sheen, crisp inner rims, and transparent outer corners so the user's
 * real wallpaper shows softly behind every widget.
 *
 * Zero unsupported RemoteViews actions — rendered into a single Binder-safe ARGB_8888 Bitmap.
 */
internal object AlienHudRenderer {
    // Palette: Alien Observatory (matches v2 web preview default)
    private const val GLASS_TOP = 0xB80A1224.toInt()    // ~72% opacity dark navy glass
    private const val GLASS_BOTTOM = 0xCC040812.toInt() // ~80% opacity deep core
    private const val GLASS_PANEL = 0x8C060C18.toInt()  // ~55% recessed inner glass card
    private const val GLASS_SPECULAR = 0x1AFFFFFF
    private const val GLASS_RIM = 0x33FFFFFF

    private const val PRIMARY = 0xFF1CF7E8.toInt()      // Neon cyan
    private const val SECONDARY = 0xFF38BDF8.toInt()    // Electric blue
    private const val VOLUNTARY = 0xFFFBBF24.toInt()    // Solar gold
    private const val TERTIARY = 0xFF818CF8.toInt()     // Soft indigo
    private const val ALERT = 0xFFFF2E63.toInt()        // Crimson Zawal/emergency
    private const val TEXT_WHITE = 0xFFF8FAFC.toInt()
    private const val TEXT_MUTED = 0xFFB8C7DC.toInt()
    private const val TRACK = 0x2EFFFFFF

    private val RING_COLORS = intArrayOf(
        0xFF1CF7E8.toInt(), // Fajr
        0xFF38BDF8.toInt(), // Dhuhr
        0xFF6366F1.toInt(), // Asr
        0xFFFBBF24.toInt(), // Maghrib
        0xFF818CF8.toInt()  // Isha
    )

    @Volatile
    private var cachedKalpurush: Typeface? = null

    private fun uiTypeface(context: Context, lang: String, bold: Boolean = false): Typeface {
        if (lang == "bn") {
            val base = cachedKalpurush ?: runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.resources.getFont(R.font.kalpurush)
                } else {
                    Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
            }.getOrDefault(Typeface.SANS_SERIF).also { cachedKalpurush = it }
            return if (bold) Typeface.create(base, Typeface.BOLD) else base
        }
        return Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun accentFor(state: WaqtHudIntervalState?): Int = when {
        state == null -> PRIMARY
        state.isZawal || state.isEmergency -> ALERT
        state.activeId == "ishraq" || state.activeId == "duha" -> VOLUNTARY
        state.activeId == "isha" -> SECONDARY
        else -> PRIMARY
    }

    private fun ringNameFor(state: WaqtHudIntervalState?, lang: String): String {
        if (state == null) return "WAQT"
        return when (lang) {
            "bn" -> when (state.activeEnglishName) {
                "FAJR" -> "ফজর"
                "DHUHR" -> "যোহর"
                "ASR" -> "আসর"
                "MAGHRIB" -> "মাগরিব"
                "ISHA" -> "ইশা"
                "ISHRAQ" -> "ইশরাক"
                "DUHA" -> "দুহা"
                else -> "জাওয়াল"
            }
            "ur" -> when (state.activeEnglishName) {
                "FAJR" -> "فجر"
                "DHUHR" -> "ظہر"
                "ASR" -> "عصر"
                "MAGHRIB" -> "مغرب"
                "ISHA" -> "عشاء"
                "ISHRAQ" -> "اشراق"
                "DUHA" -> "چاشت"
                else -> "زوال"
            }
            else -> state.activeEnglishName
        }
    }

    private fun shortSubLabel(state: WaqtHudIntervalState?, lang: String): String {
        val raw = state?.ringSubLabel ?: "TIME LEFT"
        return when (lang) {
            "bn" -> when (raw) {
                "ISHRAQ IN" -> "ইশরাক বাকি"
                "DHUHR IN" -> "যোহর বাকি"
                "MAGHRIB IN" -> "মাগরিব বাকি"
                "VOLUNTARY" -> "নফল সময়"
                else -> "সময় বাকি"
            }
            "ur" -> when (raw) {
                "ISHRAQ IN" -> "اشراق میں"
                "DHUHR IN" -> "ظہر میں"
                "MAGHRIB IN" -> "مغرب میں"
                "VOLUNTARY" -> "نفلی وقت"
                else -> "باقی وقت"
            }
            else -> raw
        }
    }

    private fun locLabel(m: AlienHudRenderModel, key: String): String = when (m.lang) {
        "bn" -> when (key) {
            "sr" -> "উদয়"
            "ss" -> "অস্ত"
            "ish" -> "ইশরাক"
            "duh" -> "দুহা"
            "zawal" -> "জাওয়াল"
            "hum" -> "আর্দ্রতা"
            "win" -> "শুধু সময়ের অবস্থা · আদায় নয়"
            "bars" -> "৫ ফরজ বার"
            "day" -> "দিন"
            "unset" -> "অবস্থান নির্ধারিত হয়নি"
            "PAST" -> "শেষ"
            "NOW" -> "চলমান"
            "NEXT" -> "পরবর্তী"
            else -> "পরে"
        }
        "ur" -> when (key) {
            "sr" -> "طلوع"
            "ss" -> "غروب"
            "ish" -> "اشراق"
            "duh" -> "چاشت"
            "zawal" -> "زوال"
            "hum" -> "نمی"
            "win" -> "صرف وقت کی حالت · ادائیگی نہیں"
            "bars" -> "5 فرض بار"
            "day" -> "دن"
            "unset" -> "مقام منتخب کریں"
            "PAST" -> "گزر"
            "NOW" -> "جاری"
            "NEXT" -> "اگلی"
            else -> "بعد"
        }
        else -> when (key) {
            "sr" -> "SR"
            "ss" -> "SS"
            "ish" -> "Ishraq"
            "duh" -> "Duha"
            "zawal" -> "Zawal"
            "hum" -> "Hum"
            "win" -> "Time window only · not prayer completion"
            "bars" -> "5 FARD BARS"
            "day" -> "DAY"
            "unset" -> "Set location in app"
            else -> key
        }
    }

    private fun slotInitial(id: String): String = when (id) {
        "fajr" -> "F"
        "dhuhr" -> "D"
        "asr" -> "A"
        "maghrib" -> "M"
        else -> "I"
    }

    private fun tempHumCompact(m: AlienHudRenderModel): String {
        val bn = m.lang == "bn"
        val t = m.tempC?.let { WaqtHudPrayerCalculator.localizeDigits("${it.roundToInt()}°C", bn) } ?: "--°C"
        val h = m.humidityPct?.let { WaqtHudPrayerCalculator.localizeDigits("$it%", bn) } ?: "--%"
        return "$t · $h"
    }

    private fun ellipsize(text: String, paint: TextPaint, maxWidth: Float): String {
        if (maxWidth <= 4f) return ""
        return TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
    }

    /**
     * Scales textSize down cleanly so numeric dates, times, ALT and Qibla fit without
     * chopping mid-value, only falling back to ellipsis below [minSizePx].
     */
    private fun drawFittedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: TextPaint,
        maxWidth: Float,
        minSizePx: Float = 8f
    ) {
        if (maxWidth <= 4f || text.isEmpty()) return
        val savedSize = paint.textSize
        var size = savedSize
        while (size > minSizePx && paint.measureText(text) > maxWidth) {
            size = max(minSizePx, size - 1f)
            paint.textSize = size
        }
        canvas.drawText(ellipsize(text, paint, maxWidth), x, y, paint)
        paint.textSize = savedSize
    }

    private fun drawChamferedShell(canvas: Canvas, w: Float, h: Float, accent: Int, pad: Float = 3f) {
        val cut = min(w, h) * 0.085f
        val left = pad
        val top = pad
        val right = w - pad
        val bottom = h - pad

        val path = Path().apply {
            moveTo(left + cut, top)
            lineTo(right, top)
            lineTo(right, bottom - cut)
            lineTo(right - cut, bottom)
            lineTo(left, bottom)
            lineTo(left, top + cut)
            close()
        }

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(left, top, right, bottom, GLASS_TOP, GLASS_BOTTOM, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(path, fill)

        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(left, top, right * 0.55f, bottom * 0.55f, GLASS_SPECULAR, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(path, sheen)

        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = (accent and 0x00FFFFFF) or 0x77000000
        }
        canvas.drawPath(path, rim)

        // Subtle inner corner brackets
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = (accent and 0x00FFFFFF) or 0xCC000000.toInt()
        }
        val b = min(w, h) * 0.065f
        val ip = pad + 6f
        canvas.drawLine(right - ip - b, top + ip, right - ip, top + ip, bp)
        canvas.drawLine(right - ip, top + ip, right - ip, top + ip + b, bp)
        canvas.drawLine(left + ip, bottom - ip - b, left + ip, bottom - ip, bp)
        canvas.drawLine(left + ip, bottom - ip, left + ip + b, bottom - ip, bp)
    }

    private fun drawGlassCard(canvas: Canvas, rect: RectF, borderColor: Int = GLASS_RIM, radius: Float = 8f) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GLASS_PANEL }
        canvas.drawRoundRect(rect, radius, radius, fill)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = borderColor
        }
        canvas.drawRoundRect(rect, radius, radius, stroke)
    }

    private fun drawTicks(canvas: Canvas, cx: Float, cy: Float, rOuter: Float, count: Int, majorEvery: Int, accent: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until count) {
            val a = Math.toRadians(i * (360.0 / count) - 90.0)
            val maj = i % majorEvery == 0
            val len = if (maj) rOuter * 0.09f else rOuter * 0.045f
            p.color = if (maj) (accent and 0x00FFFFFF) or 0x99000000.toInt() else 0x38FFFFFF
            p.strokeWidth = if (maj) 1.9f else 1.0f
            canvas.drawLine(
                cx + (rOuter - len) * cos(a).toFloat(),
                cy + (rOuter - len) * sin(a).toFloat(),
                cx + rOuter * cos(a).toFloat(),
                cy + rOuter * sin(a).toFloat(),
                p
            )
        }
    }

    private fun drawDialCore(
        canvas: Canvas,
        context: Context,
        cx: Float,
        cy: Float,
        r: Float,
        m: AlienHudRenderModel,
        accent: Int,
        showClockCenter: Boolean,
        withOctagram: Boolean = false
    ) {
        // Recessed frosted dial core
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, r * 1.1f, intArrayOf(0xCC0C172B.toInt(), 0xE6040812.toInt()), null, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx, cy, r + 4f, bg)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = (accent and 0x00FFFFFF) or 0x99000000.toInt()
        }
        canvas.drawCircle(cx, cy, r + 4f, border)

        if (withOctagram) {
            val oct = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1f
                color = 0x1D1CF7E8
            }
            for (offset in listOf(0.0, 45.0)) {
                val path = Path()
                for (i in 0..3) {
                    val a = Math.toRadians(i * 90.0 + offset)
                    val x = cx + (r * 0.72f) * cos(a).toFloat()
                    val y = cy + (r * 0.72f) * sin(a).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, oct)
            }
        }

        drawTicks(canvas, cx, cy, r * 0.87f, if (withOctagram) 60 else 36, if (withOctagram) 5 else 9, accent)

        val rect = RectF(cx - r * 0.92f, cy - r * 0.92f, cx + r * 0.92f, cy + r * 0.92f)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(4f, r * 0.11f)
            color = TRACK
        }
        canvas.drawCircle(cx, cy, r * 0.92f, track)

        if (m.state?.activeId == "duha" && !m.state.isEmergency) {
            val zWarn = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = max(4f, r * 0.11f)
                color = 0xCCFF2E63.toInt()
            }
            canvas.drawArc(rect, -112f, 20f, false, zWarn)
        }

        val prog = (m.state?.progress ?: 0f).coerceIn(0f, 1f)
        val sweep = max(10f, prog * 360f)
        val arcP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = max(4.2f, r * 0.115f)
            color = accent
        }
        canvas.drawArc(rect, -90f, sweep, false, arcP)

        val tipRad = Math.toRadians(sweep - 90.0)
        val tx = cx + r * 0.92f * cos(tipRad).toFloat()
        val ty = cy + r * 0.92f * sin(tipRad).toFloat()
        canvas.drawCircle(tx, ty, max(3.5f, r * 0.08f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        // Center typography
        val topPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textAlign = Paint.Align.CENTER
            typeface = uiTypeface(context, m.lang, bold = true)
            textSize = r * 0.19f
        }
        val midPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_WHITE
            textAlign = Paint.Align.CENTER
            typeface = uiTypeface(context, m.lang, bold = true)
            textSize = r * (if (showClockCenter) 0.34f else 0.28f)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textAlign = Paint.Align.CENTER
            typeface = uiTypeface(context, m.lang, bold = false)
            textSize = r * 0.15f
        }

        val bn = m.lang == "bn"
        val topTxt = ringNameFor(m.state, m.lang)
        val midTxt = if (showClockCenter) {
            WaqtHudPrayerCalculator.localizeDigits(m.clockNoAmPm, bn)
        } else {
            WaqtHudPrayerCalculator.localizeDigits(m.state?.remainingText ?: "--m", bn)
        }
        val subTxt = if (showClockCenter) {
            "${m.nextObligatoryLabel} -${WaqtHudPrayerCalculator.localizeDigits(m.nextObligatoryRemText, bn)}"
        } else {
            shortSubLabel(m.state, m.lang)
        }

        canvas.drawText(topTxt, cx, cy - r * 0.26f, topPaint)
        canvas.drawText(midTxt, cx, cy + r * 0.12f, midPaint)
        canvas.drawText(subTxt, cx, cy + r * 0.37f, subPaint)
    }

    private fun drawDotMatrixRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        progress: Float,
        color: Int,
        label: String,
        sub: String = "",
        context: Context,
        lang: String
    ) {
        val segs = 18
        val lit = (progress.coerceIn(0f, 1f) * segs).roundToInt()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until segs) {
            val a = Math.toRadians(i * (360.0 / segs) - 90.0)
            p.color = if (i < lit) color else 0x2BFFFFFF
            p.strokeWidth = if (i < lit) max(2.2f, r * 0.14f) else max(1.1f, r * 0.08f)
            canvas.drawLine(
                cx + (r * 0.80f) * cos(a).toFloat(),
                cy + (r * 0.80f) * sin(a).toFloat(),
                cx + r * cos(a).toFloat(),
                cy + r * sin(a).toFloat(),
                p
            )
        }
        val lp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = if (lit > 0) TEXT_WHITE else TEXT_MUTED
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = r * 0.56f
        }
        canvas.drawText(label, cx, cy + (if (sub.isBlank()) r * 0.2f else 0f), lp)
        if (sub.isNotBlank()) {
            val sp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textAlign = Paint.Align.CENTER
                typeface = uiTypeface(context, lang, bold = true)
                textSize = r * 0.28f
            }
            canvas.drawText(sub, cx, cy + r * 0.42f, sp)
        }
    }

    fun render(context: Context, m: AlienHudRenderModel): Bitmap {
        val w = max(200, m.widthPx)
        val h = max(100, m.heightPx)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val accent = accentFor(m.state)
        when (m.design) {
            AlienHudDesign.ASTROLABE_01 -> render01Astrolabe(canvas, context, m, accent)
            AlienHudDesign.TELEMETRY_02 -> render02Telemetry(canvas, context, m, accent)
            AlienHudDesign.RAIL_03 -> render03Rail(canvas, context, m, accent)
            AlienHudDesign.QUANTUM_04 -> render04Quantum(canvas, context, m, accent)
            AlienHudDesign.OBSERVATORY_05 -> render05Observatory(canvas, context, m, accent)
            AlienHudDesign.VISOR_06 -> render06Visor(canvas, context, m, accent)
        }
        return bmp
    }

    // ─── #01: CELESTIAL ASTROLABE CORE (Keyhole Pill + 60-tick Octagram Dial) ───
    private fun render01Astrolabe(c: Canvas, ctx: Context, m: AlienHudRenderModel, acc: Int) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val bn = m.lang == "bn"
        val loc = if (m.hasLocation) m.locationName else locLabel(m, "unset")

        if (w / h > 1.35f) {
            // Horizontal Keyhole Pill + Overlapping Astrolabe Dial
            val dialR = min(h * 0.44f, w * 0.21f)
            val dialCx = w - dialR - 6f
            val dialCy = h / 2f
            val pillRight = dialCx - dialR * 0.15f
            val pillTop = h * 0.10f
            val pillBottom = h * 0.90f
            val cut = (pillBottom - pillTop) * 0.24f
            val pill = Path().apply {
                moveTo(cut, pillTop)
                lineTo(pillRight, pillTop)
                lineTo(pillRight, pillBottom)
                lineTo(cut, pillBottom)
                lineTo(3f, (pillTop + pillBottom) / 2f)
                close()
            }
            c.drawPath(pill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, pillTop, pillRight, pillBottom, GLASS_TOP, GLASS_BOTTOM, Shader.TileMode.CLAMP)
            })
            c.drawPath(pill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 1.5f; color = (acc and 0x00FFFFFF) or 0x77000000
            })

            val x = cut * 0.62f
            val maxTxtW = max(70f, dialCx - dialR - x - 8f)
            val tp1 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = acc; typeface = uiTypeface(ctx, m.lang, true); textSize = h * 0.088f }
            val tp2 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = h * 0.10f }
            val tp3 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = uiTypeface(ctx, m.lang, false); textSize = h * 0.076f }
            val tp4 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = SECONDARY; typeface = Typeface.MONOSPACE; textSize = h * 0.070f }
            val pH = pillBottom - pillTop

            drawFittedText(c, "${m.hijriFull} · ${m.gregShort}", x, pillTop + pH * 0.24f, tp1, maxTxtW, 9f)
            drawFittedText(c, loc, x, pillTop + pH * 0.46f, tp2, maxTxtW, 9.5f)
            drawFittedText(c, "${tempHumCompact(m)} · ${locLabel(m, "sr")} ${m.sunriseText} · ${locLabel(m, "ss")} ${m.sunsetText}", x, pillTop + pH * 0.67f, tp3, maxTxtW, 8.5f)
            val altStr = m.solarAltDeg?.let { String.format("ALT %+.1f° · ", it) } ?: ""
            drawFittedText(c, "${locLabel(m, "ish")} ${m.ishraqText} · ${altStr}QBL ${m.qiblaText}", x, pillTop + pH * 0.86f, tp4, maxTxtW, 8f)

            drawDialCore(c, ctx, dialCx, dialCy, dialR, m, acc, showClockCenter = true, withOctagram = true)
            return
        }

        // Large / Small square layout
        drawChamferedShell(c, w, h, acc)
        val pad = w * 0.055f
        val tpTop = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = max(12f, h * 0.044f) }
        val tpSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = acc; typeface = uiTypeface(ctx, m.lang, false); textSize = max(10f, h * 0.036f) }
        c.drawText(ellipsize(loc, tpTop, w * 0.62f), pad, pad + tpTop.textSize, tpTop)
        c.drawText(ellipsize("${m.gregFull} · ${m.hijriFull}", tpSub, w * 0.72f), pad, pad + tpTop.textSize + tpSub.textSize * 1.25f, tpSub)
        val tpW = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; textAlign = Paint.Align.RIGHT; typeface = Typeface.MONOSPACE; textSize = max(10f, h * 0.036f) }
        c.drawText(tempHumCompact(m), w - pad, pad + tpTop.textSize, tpW)

        val dialR = min(w * 0.30f, h * 0.27f)
        drawDialCore(c, ctx, w / 2f, h * 0.49f, dialR, m, acc, showClockCenter = true, withOctagram = true)

        if (h >= w * 0.78f && m.state != null) {
            val srRect = RectF(pad, h * 0.77f, w - pad, h * 0.845f)
            drawGlassCard(c, srRect)
            val srP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, false); textSize = max(9f, h * 0.032f) }
            c.drawText("${locLabel(m, "sr")} ${m.sunriseText} · ${locLabel(m, "ish")} ${m.ishraqText} · ${locLabel(m, "duh")} ${m.duhaText} · ${locLabel(m, "ss")} ${m.sunsetText}", w / 2f, srRect.centerY() + srP.textSize * 0.35f, srP)

            val colW = (w - pad * 2f) / 5f
            val baseY = h * 0.90f
            m.state.slots.forEachIndexed { i, slot ->
                val cx = pad + colW * (i + 0.5f)
                val np = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (slot.isActive) RING_COLORS[i] else TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, true); textSize = max(9f, h * 0.033f) }
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (slot.isActive) TEXT_WHITE else TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; textSize = max(9f, h * 0.033f) }
                c.drawText(slot.displayName, cx, baseY, np)
                c.drawText(slot.startTimeText, cx, baseY + tp.textSize * 1.3f, tp)
            }
        }
    }

    // ─── #02: ORBITAL TELEMETRY BRIDGE (Chamfered Deck + Radar Lens + Strip) ───
    private fun render02Telemetry(c: Canvas, ctx: Context, m: AlienHudRenderModel, acc: Int) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val bn = m.lang == "bn"
        val loc = if (m.hasLocation) m.locationName else locLabel(m, "unset")
        drawChamferedShell(c, w, h, acc)
        val pad = min(w, h) * 0.065f

        val isLarge = h >= w * 0.72f
        val isSmall = w / h < 1.25f && !isLarge
        if (isSmall) {
            val topP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = h * 0.085f }
            c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.clockText, bn), pad, pad + topP.textSize, topP)
            val wp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = acc; textAlign = Paint.Align.RIGHT; typeface = Typeface.MONOSPACE; textSize = h * 0.065f }
            c.drawText(tempHumCompact(m), w - pad, pad + topP.textSize, wp)
            drawDialCore(c, ctx, w / 2f, h * 0.50f, min(w, h) * 0.30f, m, acc, showClockCenter = false)
            val fp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, false); textSize = h * 0.06f }
            c.drawText(ellipsize("${m.hijriShort} · $loc", fp, w - pad * 2f), w / 2f, h - pad * 0.9f, fp)
            return
        }

        val dialR = if (isLarge) min(w * 0.19f, h * 0.16f) else min(h * 0.27f, w * 0.145f)
        val dialCx = w - pad - dialR - 4f
        val dialCy = if (isLarge) h * 0.25f else h * 0.38f
        drawDialCore(c, ctx, dialCx, dialCy, dialR, m, acc, showClockCenter = false)

        val leftW = dialCx - dialR - pad - 10f
        val clockP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = if (isLarge) h * 0.10f else h * 0.165f }
        val dateP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = uiTypeface(ctx, m.lang, false); textSize = if (isLarge) h * 0.042f else h * 0.068f }
        val locP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = if (isLarge) h * 0.044f else h * 0.070f }
        val metaP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = SECONDARY; typeface = Typeface.MONOSPACE; textSize = if (isLarge) h * 0.036f else h * 0.056f }

        var y = pad + clockP.textSize * 0.9f
        c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.clockText, bn), pad, y, clockP)
        y += dateP.textSize * 1.4f
        c.drawText(ellipsize("${m.gregFull} · ${m.hijriFull}", dateP, leftW), pad, y, dateP)
        y += locP.textSize * 1.35f
        c.drawText(ellipsize(loc, locP, leftW), pad, y, locP)
        y += metaP.textSize * 1.4f
        c.drawText(ellipsize("${tempHumCompact(m)} · ${locLabel(m, "sr")} ${m.sunriseText} · ${locLabel(m, "ss")} ${m.sunsetText}", metaP, leftW), pad, y, metaP)
        y += metaP.textSize * 1.35f
        val altStr = m.solarAltDeg?.let { String.format("ALT %+.1f° · ", it) } ?: ""
        c.drawText(ellipsize("${altStr}TRN ${m.transitText} · QBL ${m.qiblaText}", metaP, leftW), pad, y, metaP)

        if (isLarge) {
            val cardsTop = h * 0.50f
            val cardsBot = h * 0.67f
            val cw = (w - pad * 2f - 12f) / 3f
            val triple = listOf(
                Triple(locLabel(m, "ish"), m.ishraqText, VOLUNTARY),
                Triple(locLabel(m, "duh"), m.duhaText, TERTIARY),
                Triple(locLabel(m, "zawal"), m.zawalText, ALERT)
            )
            triple.forEachIndexed { idx, (lbl, tm, col) ->
                val l = pad + idx * (cw + 6f)
                val r = RectF(l, cardsTop, l + cw, cardsBot)
                drawGlassCard(c, r, (col and 0x00FFFFFF) or 0x66000000)
                val lp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, false); textSize = h * 0.036f }
                val vp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = col; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; textSize = h * 0.048f }
                c.drawText(lbl, r.centerX(), r.centerY() - h * 0.015f, lp)
                c.drawText(tm, r.centerX(), r.centerY() + h * 0.04f, vp)
            }
        }

        // Bottom 5-Fard strip
        if (m.state != null) {
            val stripTop = if (isLarge) h * 0.72f else h * 0.72f
            val stripBot = h - pad
            val cw = (w - pad * 2f - 12f) / 5f
            m.state.slots.forEachIndexed { idx, slot ->
                val l = pad + idx * (cw + 3f)
                val r = RectF(l, stripTop, l + cw, stripBot)
                if (slot.isActive) {
                    drawGlassCard(c, r, RING_COLORS[idx], 6f)
                }
                val np = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (slot.isActive) RING_COLORS[idx] else TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, true); textSize = if (isLarge) h * 0.04f else h * 0.062f }
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (slot.isActive) TEXT_WHITE else TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; textSize = if (isLarge) h * 0.042f else h * 0.064f }
                c.drawText(slot.displayName, r.centerX(), r.centerY() - tp.textSize * 0.25f, np)
                c.drawText(slot.startTimeText, r.centerX(), r.centerY() + tp.textSize * 0.95f, tp)
            }
        }
    }

    // ─── #03: PHASE-LOCK RAIL (Conduit Timeline + Hex Nodes + 3 Mini Rings) ───
    private fun render03Rail(c: Canvas, ctx: Context, m: AlienHudRenderModel, acc: Int) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val bn = m.lang == "bn"
        val loc = if (m.hasLocation) m.locationName else locLabel(m, "unset")
        drawChamferedShell(c, w, h, acc)
        val pad = min(w, h) * 0.065f
        val isVert = h >= w * 0.72f || w / h < 1.25f

        val cp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = if (isVert) h * 0.07f else h * 0.14f }
        val nextP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = acc; textAlign = Paint.Align.RIGHT; typeface = uiTypeface(ctx, m.lang, true); textSize = if (isVert) h * 0.045f else h * 0.075f }
        c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.clockText, bn), pad, pad + cp.textSize * 0.9f, cp)
        c.drawText("${m.nextObligatoryLabel} -${WaqtHudPrayerCalculator.localizeDigits(m.nextObligatoryRemText, bn)}", w - pad, pad + cp.textSize * 0.7f, nextP)

        val dp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = uiTypeface(ctx, m.lang, false); textSize = if (isVert) h * 0.036f else h * 0.064f }
        c.drawText(ellipsize("${m.hijriFull} · ${m.gregShort} · $loc", dp, w - pad * 2f), pad, pad + cp.textSize + dp.textSize * 1.1f, dp)

        if (m.state == null) return

        if (isVert) {
            var y = h * 0.23f
            val rowH = (h * 0.49f) / 5f
            m.state.slots.forEachIndexed { i, slot ->
                val st = AlienHudTelemetry.slotTemporalState(slot, m.nowMs, m.nextObligatoryKey)
                val col = RING_COLORS[i]
                val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (st == "NOW") col else if (st == "PAST") 0x5594A3B8 else col and 0x88FFFFFF.toInt(); strokeWidth = 4f }
                c.drawLine(pad, y, pad, y + rowH - 6f, bar)
                if (st == "NOW") c.drawRect(pad + 2f, y, w - pad, y + rowH - 6f, Paint().apply { color = (col and 0x00FFFFFF) or 0x24000000 })
                val np = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (st == "PAST") TEXT_MUTED else TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = h * 0.044f }
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (st == "NOW") col else TEXT_MUTED; textAlign = Paint.Align.RIGHT; typeface = Typeface.MONOSPACE; textSize = h * 0.042f }
                c.drawText(slot.displayName, pad + 12f, y + rowH * 0.56f, np)
                c.drawText("${locLabel(m, st)} · ${slot.startTimeText}", w - pad - 6f, y + rowH * 0.56f, tp)
                y += rowH
            }
            val footY = h * 0.85f
            val rMini = min(w * 0.09f, h * 0.075f)
            val wp = m.state.progress
            val sp = if (m.sunriseMs != null && m.sunsetMs != null && m.nowMs in m.sunriseMs..m.sunsetMs) {
                ((m.nowMs - m.sunriseMs).toFloat() / max(1L, m.sunsetMs - m.sunriseMs)).coerceIn(0f, 1f)
            } else 0f
            val hp = m.hijriDay.toFloat() / max(1, m.hijriDaysInMonth).toFloat()
            drawDotMatrixRing(c, w - pad - rMini * 5.2f, footY, rMini, wp, acc, "W", "", ctx, m.lang)
            drawDotMatrixRing(c, w - pad - rMini * 3.0f, footY, rMini, sp, VOLUNTARY, "S", "", ctx, m.lang)
            drawDotMatrixRing(c, w - pad - rMini * 0.8f, footY, rMini, hp, TERTIARY, "H", "", ctx, m.lang)
            val infoP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = uiTypeface(ctx, m.lang, false); textSize = h * 0.036f }
            c.drawText(tempHumCompact(m), pad, footY - h * 0.015f, infoP)
            c.drawText("${locLabel(m, "sr")} ${m.sunriseText} · ${locLabel(m, "ss")} ${m.sunsetText}", pad, footY + h * 0.03f, infoP)
            return
        }

        // Horizontal laser conduit rail
        val railRect = RectF(pad, h * 0.42f, w - pad, h * 0.78f)
        drawGlassCard(c, railRect)
        val railY = railRect.top + railRect.height() * 0.30f
        val rLeft = railRect.left + 20f
        val rRight = railRect.right - 20f
        c.drawLine(rLeft, railY, rRight, railY, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF; strokeWidth = 5f })

        val fStart = m.state.slots.first().startEpochMs
        val iStart = m.state.slots.last().startEpochMs
        val span = max(1L, iStart - fStart)
        val pct = ((m.nowMs - fStart).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val markerX = rLeft + (rRight - rLeft) * pct
        c.drawLine(rLeft, railY, markerX, railY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 5f
            shader = LinearGradient(rLeft, railY, rRight, railY, PRIMARY, TERTIARY, Shader.TileMode.CLAMP)
        })
        c.drawLine(markerX, railY - 12f, markerX, railY + 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 2.5f })

        val cw = (railRect.width() - 16f) / 5f
        m.state.slots.forEachIndexed { i, slot ->
            val cx = railRect.left + 8f + cw * (i + 0.5f)
            val np = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (slot.isActive) RING_COLORS[i] else TEXT_WHITE; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, true); textSize = h * 0.068f }
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; textSize = h * 0.062f }
            c.drawText(slot.displayName, cx, railRect.top + railRect.height() * 0.64f, np)
            c.drawText(slot.startTimeText, cx, railRect.top + railRect.height() * 0.88f, tp)
        }

        val footP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = Typeface.MONOSPACE; textSize = h * 0.062f }
        c.drawText("${tempHumCompact(m)} · ${locLabel(m, "sr")} ${m.sunriseText} · ${locLabel(m, "ish")} ${m.ishraqText} · ${locLabel(m, "ss")} ${m.sunsetText}", pad, h - pad * 0.8f, footP)
    }

    // ─── #04: QUANTUM RING ARRAY (5 Broken Eccentric Arcs + 5 Dot-Matrix Pods) ───
    private fun render04Quantum(c: Canvas, ctx: Context, m: AlienHudRenderModel, acc: Int) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val bn = m.lang == "bn"
        val loc = if (m.hasLocation) m.locationName else locLabel(m, "unset")
        drawChamferedShell(c, w, h, acc)
        val pad = min(w, h) * 0.065f
        val isLarge = h >= w * 0.72f

        val ringCx = if (isLarge) w / 2f else pad + min(h * 0.40f, w * 0.21f)
        val ringCy = if (isLarge) h * 0.43f else h / 2f
        val maxR = if (isLarge) min(w * 0.30f, h * 0.23f) else min(h * 0.38f, w * 0.19f)

        drawTicks(c, ringCx, ringCy, maxR + 5f, 24, 6, acc)
        val slots = m.state?.slots.orEmpty()
        slots.forEachIndexed { i, slot ->
            val st = AlienHudTelemetry.slotTemporalState(slot, m.nowMs, m.nextObligatoryKey)
            val r = maxR - i * (maxR * 0.115f)
            if (r > 12f) {
                val rect = RectF(ringCx - r, ringCy - r, ringCx + r, ringCy + r)
                val startDeg = -90f + i * 28f
                c.drawArc(rect, startDeg, 290f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(3f, maxR * 0.07f); color = 0x24FFFFFF })
                val prog = if (st == "PAST") 1f else if (st == "NOW") max(0.08f, AlienHudTelemetry.slotProgress(slot, m.nowMs)) else 0.02f
                c.drawArc(rect, startDeg, 290f * prog, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = max(3f, maxR * 0.07f)
                    color = if (st == "PAST") (RING_COLORS[i] and 0x00FFFFFF) or 0x55000000 else RING_COLORS[i]
                })
            }
        }
        val midP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, true); textSize = maxR * 0.26f }
        c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.state?.remainingText ?: "--m", bn), ringCx, ringCy + midP.textSize * 0.3f, midP)

        val infoX = if (isLarge) pad else ringCx + maxR + 18f
        val infoW = if (isLarge) w - pad * 2f else w - infoX - pad
        val topP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = if (isLarge) h * 0.075f else h * 0.13f }
        val subP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = uiTypeface(ctx, m.lang, false); textSize = if (isLarge) h * 0.036f else h * 0.058f }

        c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.clockText, bn), infoX, if (isLarge) pad + topP.textSize * 0.9f else pad + topP.textSize, topP)
        c.drawText(ellipsize("${m.hijriShort} · ${m.gregShort} · ${tempHumCompact(m)}", subP, infoW), infoX, if (isLarge) pad + topP.textSize + subP.textSize * 1.2f else pad + topP.textSize + subP.textSize * 1.3f, subP)
        c.drawText(ellipsize(loc, subP, infoW), infoX, if (isLarge) pad + topP.textSize + subP.textSize * 2.5f else pad + topP.textSize + subP.textSize * 2.6f, subP)

        // 5 dot-matrix time-window status pods
        val podTop = if (isLarge) h * 0.70f else h * 0.48f
        val podH = if (isLarge) h * 0.18f else h * 0.34f
        val podW = (infoW - 12f) / 5f
        slots.forEachIndexed { i, slot ->
            val st = AlienHudTelemetry.slotTemporalState(slot, m.nowMs, m.nextObligatoryKey)
            val l = infoX + i * (podW + 3f)
            val rect = RectF(l, podTop, l + podW, podTop + podH)
            val col = if (st == "PAST") 0xFF94A3B8.toInt() else RING_COLORS[i]
            drawGlassCard(c, rect, if (st == "NOW") col else GLASS_RIM, 6f)
            val pVal = if (st == "PAST") 1f else AlienHudTelemetry.slotProgress(slot, m.nowMs)
            drawDotMatrixRing(c, rect.centerX(), rect.centerY(), min(rect.width(), rect.height()) * 0.42f, pVal, col, slotInitial(slot.id), locLabel(m, st), ctx, m.lang)
        }

        val discP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = if (isLarge) Paint.Align.CENTER else Paint.Align.LEFT; typeface = uiTypeface(ctx, m.lang, false); textSize = if (isLarge) h * 0.032f else h * 0.052f }
        c.drawText(ellipsize(locLabel(m, "win"), discP, infoW), if (isLarge) w / 2f else infoX, h - pad * 0.8f, discP)
    }

    // ─── #05: EXO-SOLAR OBSERVATORY (True Solar Curve + Bars + Hijri Matrix) ───
    private fun render05Observatory(c: Canvas, ctx: Context, m: AlienHudRenderModel, acc: Int) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val bn = m.lang == "bn"
        val loc = if (m.hasLocation) m.locationName else locLabel(m, "unset")
        drawChamferedShell(c, w, h, acc)
        val pad = min(w, h) * 0.06f
        val isLarge = h >= w * 0.72f

        val cp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = if (isLarge) h * 0.072f else h * 0.125f }
        val sp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = acc; textAlign = Paint.Align.RIGHT; typeface = Typeface.MONOSPACE; textSize = if (isLarge) h * 0.036f else h * 0.06f }
        c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.clockText, bn), pad, pad + cp.textSize * 0.9f, cp)
        val altStr = m.solarAltDeg?.let { String.format("ALT %+.1f° · ", it) } ?: ""
        c.drawText("${altStr}${tempHumCompact(m)}", w - pad, pad + cp.textSize * 0.75f, sp)

        val dp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = uiTypeface(ctx, m.lang, false); textSize = if (isLarge) h * 0.035f else h * 0.056f }
        c.drawText(ellipsize("${m.hijriFull} · ${m.gregShort} · $loc", dp, w - pad * 2f), pad, pad + cp.textSize + dp.textSize * 1.15f, dp)

        // True solar altitude curve
        val curveRect = RectF(pad, if (isLarge) h * 0.21f else h * 0.34f, if (isLarge) w - pad else w * 0.62f, if (isLarge) h * 0.46f else h * 0.78f)
        drawGlassCard(c, curveRect)
        val aToY = { alt: Double -> curveRect.bottom - 8f - (((alt + 25.0) / 85.0).coerceIn(0.0, 1.0)).toFloat() * (curveRect.height() - 16f) }
        c.drawLine(curveRect.left + 4f, aToY(-0.833), curveRect.right - 4f, aToY(-0.833), Paint().apply { color = 0x44FFFFFF; strokeWidth = 1f })
        c.drawLine(curveRect.left + 4f, aToY(4.5), curveRect.right - 4f, aToY(4.5), Paint().apply { color = 0x55FBBF24; strokeWidth = 1f })

        if (m.latDeg != null && m.lonDeg != null) {
            val dayStart = Calendar.getInstance().apply {
                timeInMillis = m.nowMs; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val path = Path()
            for (i in 0..48) {
                val t = dayStart + i * 1_800_000L
                val px = curveRect.left + 4f + (i / 48f) * (curveRect.width() - 8f)
                val py = aToY(AlienHudTelemetry.solarAltitudeDeg(m.latDeg, m.lonDeg, t))
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f; color = acc })
            val frac = ((m.nowMs - dayStart).toFloat() / 86_400_000f).coerceIn(0f, 1f)
            val cx = curveRect.left + 4f + frac * (curveRect.width() - 8f)
            val curAlt = m.solarAltDeg ?: 0.0
            c.drawCircle(cx, aToY(curAlt), 5.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (curAlt >= 0) VOLUNTARY else SECONDARY })
            c.drawCircle(cx, aToY(curAlt), 2.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        }

        // 5-Fard Duration Bars
        val barsRect = if (isLarge) RectF(pad, h * 0.50f, w * 0.49f, h * 0.85f) else RectF(w * 0.645f, h * 0.34f, w - pad, h * 0.78f)
        drawGlassCard(c, barsRect)
        val lblP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = uiTypeface(ctx, m.lang, true); textSize = max(9f, barsRect.height() * 0.11f) }
        c.drawText(locLabel(m, "bars"), barsRect.left + 8f, barsRect.top + lblP.textSize * 1.25f, lblP)
        val slots = m.state?.slots.orEmpty()
        val maxDur = slots.maxOfOrNull { max(1L, it.endEpochMs - it.startEpochMs) } ?: 1L
        val bw = (barsRect.width() - 16f) / 5f
        val botY = barsRect.bottom - 18f
        val availH = max(12f, botY - barsRect.top - lblP.textSize * 2.1f)
        slots.forEachIndexed { i, slot ->
            val dur = max(1L, slot.endEpochMs - slot.startEpochMs)
            val bh = max(availH * 0.18f, availH * (dur.toFloat() / maxDur.toFloat()))
            val bx = barsRect.left + 8f + bw * (i + 0.5f)
            val col = if (m.nowMs >= slot.endEpochMs) (RING_COLORS[i] and 0x00FFFFFF) or 0x55000000 else RING_COLORS[i]
            c.drawRect(bx - 5f, botY - bh, bx + 5f, botY, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
            val ip = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; textSize = max(8f, barsRect.height() * 0.10f) }
            c.drawText(slotInitial(slot.id), bx, barsRect.bottom - 5f, ip)
        }

        // Dynamic Hijri Reticle Calendar Matrix (on Large)
        if (isLarge) {
            val calRect = RectF(w * 0.51f, h * 0.50f, w - pad, h * 0.85f)
            drawGlassCard(c, calRect)
            val hmP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = SECONDARY; typeface = uiTypeface(ctx, m.lang, true); textSize = max(9f, calRect.height() * 0.11f) }
            c.drawText("${m.hijriMonthName} ${WaqtHudPrayerCalculator.localizeDigits(m.hijriYear.toString(), bn)}", calRect.left + 8f, calRect.top + hmP.textSize * 1.25f, hmP)
            val cellW = (calRect.width() - 12f) / 7f
            val cellH = (calRect.height() - hmP.textSize * 2.0f) / 5.5f
            val startY = calRect.top + hmP.textSize * 2.1f
            for (d in 1..m.hijriDaysInMonth) {
                val idx = m.hijriStartWeekday + (d - 1)
                val row = idx / 7
                val col = idx % 7
                val cx = calRect.left + 6f + col * cellW + cellW / 2f
                val cy = startY + row * cellH + cellH / 2f
                val isToday = d == m.hijriDay
                if (isToday) {
                    c.drawRect(cx - cellW * 0.4f, cy - cellH * 0.42f, cx + cellW * 0.4f, cy + cellH * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f; color = acc })
                }
                val dp2 = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (isToday) acc else TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; textSize = max(8f, min(cellW, cellH) * 0.56f) }
                c.drawText(WaqtHudPrayerCalculator.localizeDigits(d.toString(), bn), cx, cy + dp2.textSize * 0.35f, dp2)
            }
        }

        val footP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = Typeface.MONOSPACE; textSize = if (isLarge) h * 0.036f else h * 0.056f }
        val dayTxt = WaqtHudPrayerCalculator.localizeDigits(WaqtHudPrayerCalculator.formatRemaining(m.daylightMin * 60_000L), bn)
        c.drawText(ellipsize("${locLabel(m, "sr")} ${m.sunriseText} · ${locLabel(m, "ss")} ${m.sunsetText} · ${locLabel(m, "day")} $dayTxt · QBL ${m.qiblaText}", footP, w - pad * 2f), pad, h - pad * 0.7f, footP)
    }

    // ─── #06: STEALTH KEYHOLE VISOR (Slim Frosted Pill + Floating Reticle) ───
    private fun render06Visor(c: Canvas, ctx: Context, m: AlienHudRenderModel, acc: Int) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val bn = m.lang == "bn"
        val loc = if (m.hasLocation) m.locationName else locLabel(m, "unset")

        if (w / h > 1.35f) {
            val r = min(h * 0.44f, w * 0.16f)
            val cx = w - r - 6f
            val cy = h / 2f
            val barRight = cx - r * 0.2f
            val bTop = h * 0.12f
            val bBot = h * 0.88f
            val cut = (bBot - bTop) * 0.26f
            val pill = Path().apply {
                moveTo(cut, bTop); lineTo(barRight, bTop); lineTo(barRight, bBot)
                lineTo(cut, bBot); lineTo(4f, (bTop + bBot) / 2f); close()
            }
            c.drawPath(pill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, bTop, barRight, bBot, GLASS_TOP, GLASS_BOTTOM, Shader.TileMode.CLAMP)
            })
            c.drawPath(pill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 1.5f; color = (acc and 0x00FFFFFF) or 0x77000000
            })
            val x = cut * 0.9f
            val mw = max(50f, cx - r - x - 6f)
            val cp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, true); textSize = (bBot - bTop) * 0.28f }
            val dp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = acc; typeface = uiTypeface(ctx, m.lang, false); textSize = (bBot - bTop) * 0.14f }
            val lp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; typeface = uiTypeface(ctx, m.lang, false); textSize = (bBot - bTop) * 0.15f }
            val mp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; typeface = Typeface.MONOSPACE; textSize = (bBot - bTop) * 0.13f }
            c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.clockText, bn), x, bTop + (bBot - bTop) * 0.30f, cp)
            val wp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = Paint.Align.RIGHT; typeface = Typeface.MONOSPACE; textSize = (bBot - bTop) * 0.13f }
            c.drawText(tempHumCompact(m), cx - r - 10f, bTop + (bBot - bTop) * 0.25f, wp)
            drawFittedText(c, "${m.gregShort} · ${m.hijriFull}", x, bTop + (bBot - bTop) * 0.50f, dp, mw, 8.5f)
            drawFittedText(c, loc, x, bTop + (bBot - bTop) * 0.69f, lp, mw, 8.5f)
            drawFittedText(c, "${locLabel(m, "sr")} ${m.sunriseText} · ${locLabel(m, "ss")} ${m.sunsetText} · ${m.nextObligatoryLabel} -${WaqtHudPrayerCalculator.localizeDigits(m.nextObligatoryRemText, bn)}", x, bTop + (bBot - bTop) * 0.88f, mp, mw, 8f)

            drawDialCore(c, ctx, cx, cy, r, m, acc, showClockCenter = false)
            return
        }

        // Square / Large layout
        drawChamferedShell(c, w, h, acc)
        val pad = min(w, h) * 0.06f
        val cp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_WHITE; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, true); textSize = h * 0.105f }
        val sp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = acc; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, false); textSize = h * 0.045f }
        c.drawText(WaqtHudPrayerCalculator.localizeDigits(m.clockText, bn), w / 2f, pad + cp.textSize * 0.9f, cp)
        c.drawText(ellipsize("${m.gregShort} · ${m.hijriShort} · ${tempHumCompact(m)}", sp, w - pad * 2f), w / 2f, pad + cp.textSize + sp.textSize * 1.2f, sp)
        drawDialCore(c, ctx, w / 2f, h * 0.55f, min(w, h) * 0.28f, m, acc, showClockCenter = false)
        val fp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textAlign = Paint.Align.CENTER; typeface = uiTypeface(ctx, m.lang, false); textSize = h * 0.042f }
        c.drawText(ellipsize(loc, fp, w - pad * 2f), w / 2f, h - pad * 0.8f, fp)
    }
}
