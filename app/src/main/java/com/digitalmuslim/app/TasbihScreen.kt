package com.digitalmuslim.app

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

private val UthmaniArabicFont = FontFamily(Font(R.font.amiri_regular))

private enum class BeadWood(
    val labelEn: String,
    val labelBn: String,
    val labelUr: String,
    val isGlass: Boolean = false
) {
    WALNUT("Walnut", "আখরোট", "اخروٹ"),
    OLIVE("Olive", "জলপাই", "زیتون"),
    EMERALD_GLASS("Emerald", "পান্না গ্লাস", "زمرد شیشہ", isGlass = true),
    SAPPHIRE_GLASS("Sapphire", "নীলা গ্লাস", "نیلم شیشہ", isGlass = true),
    RUBY_GLASS("Ruby", "রুবি গ্লাস", "یاقوت شیشہ", isGlass = true)
}

private object TasbihHaptics {
    private fun vibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    fun tickGrab(context: Context, view: View, enabled: Boolean) {
        if (!enabled) return
        val vib = vibrator(context)
        if (vib?.hasVibrator() == true) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                    return
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createOneShot(10L, 48))
                    return
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(8L)
                    return
                }
            } catch (_: Exception) { }
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun tickThreshold(context: Context, view: View, enabled: Boolean) {
        if (!enabled) return
        val vib = vibrator(context)
        if (vib?.hasVibrator() == true) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                    return
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createOneShot(14L, 70))
                    return
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(12L)
                    return
                }
            } catch (_: Exception) { }
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun clickBead(context: Context, view: View, enabled: Boolean) {
        if (!enabled) return
        val vib = vibrator(context)
        if (vib?.hasVibrator() == true) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                    return
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createOneShot(20L, 120))
                    return
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(16L)
                    return
                }
            } catch (_: Exception) { }
        }
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    fun completeTarget(context: Context, view: View, enabled: Boolean) {
        if (!enabled) return
        val vib = vibrator(context)
        if (vib?.hasVibrator() == true) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 24L, 55L, 40L),
                            intArrayOf(0, 135, 0, 200),
                            -1
                        )
                    )
                    return
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(longArrayOf(0L, 24L, 55L, 38L), -1)
                    return
                }
            } catch (_: Exception) { }
        }
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}

private fun elasticClamp(value: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    return (limit * tanh((value / limit).toDouble())).toFloat()
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Generates 8 unique high-detail procedural 3D wooden bead sphere textures
 * with domain-warped organic wood grain, directional warm studio lighting,
 * glossy Blinn-Phong specular highlight, rim bounce light and crisp cord-hole AO.
 */
private fun generateWoodBeadBitmaps(wood: BeadWood, sizePx: Int = 160): List<ImageBitmap> {
    val lightX = -0.42f
    val lightY = -0.50f
    val lightZ = 0.758f
    val halfX = lightX * 0.5f
    val halfY = lightY * 0.5f
    val halfZ = (lightZ + 1f) * 0.5f
    val halfLen = sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ)
    val hx = halfX / halfLen
    val hy = halfY / halfLen
    val hz = halfZ / halfLen

    val rimX = 0.58f
    val rimY = 0.62f
    val rimZ = 0.528f

    return List(8) { variant ->
        val seed = variant * 1.73f + 0.61f
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(sizePx * sizePx)
        val center = sizePx * 0.5f
        val radius = sizePx * 0.485f

        val knotX = sin(seed * 3.1f) * 0.36f
        val knotY = sin(seed * 2.3f + 1.4f) * 0.32f

        for (y in 0 until sizePx) {
            val ny = (y + 0.5f - center) / radius
            val ny2 = ny * ny
            for (x in 0 until sizePx) {
                val nx = (x + 0.5f - center) / radius
                val r2 = nx * nx + ny2
                if (r2 >= 1.0f) {
                    pixels[y * sizePx + x] = 0
                    continue
                }
                val r = sqrt(r2)
                val alpha = ((1f - smoothStep(0.958f, 1.0f, r)) * 255f).roundToInt().coerceIn(0, 255)
                val nz = sqrt(max(0f, 1f - r2))

                val wrap = 0.62f + 0.38f * nz
                val u = nx / wrap
                val v = ny / wrap

                val dkX = u - knotX
                val dkY = v - knotY
                val knotDist = sqrt(dkX * dkX + dkY * dkY)
                val knotInfluence = exp(-knotDist * knotDist * 14f) * 0.55f

                val warp1 = sin(v * 3.6f + seed * 1.9f) * 0.38f + sin(u * 5.2f - seed) * 0.14f
                val ringCoord = (u * 8.2f + warp1 + knotDist * (if (variant % 2 == 0) 6.4f else 4.8f) + seed * 2.7f)
                val ringPrimary = (sin(ringCoord) * 0.5f + 0.5f)
                val ringFine = (sin(ringCoord * 2.35f + sin(v * 8.5f + seed) * 0.9f) * 0.5f + 0.5f)
                val grain = (ringPrimary * 0.68f + ringFine * 0.32f - knotInfluence * 0.38f).coerceIn(0f, 1f)
                val darkVein = smoothStep(0.18f, 0.58f, grain)

                val outR: Int
                val outG: Int
                val outB: Int
                if (wood.isGlass) {
                    val baseR: Float
                    val baseG: Float
                    val baseB: Float
                    val coreGlowR: Float
                    val coreGlowG: Float
                    val coreGlowB: Float
                    when (wood) {
                        BeadWood.EMERALD_GLASS -> {
                            baseR = 8f; baseG = 72f; baseB = 52f
                            coreGlowR = 26f; coreGlowG = 165f; coreGlowB = 112f
                        }
                        BeadWood.SAPPHIRE_GLASS -> {
                            baseR = 12f; baseG = 46f; baseB = 118f
                            coreGlowR = 38f; coreGlowG = 112f; coreGlowB = 225f
                        }
                        else -> {
                            baseR = 96f; baseG = 16f; baseB = 34f
                            coreGlowR = 198f; coreGlowG = 42f; coreGlowB = 74f
                        }
                    }

                    val swirl = (sin(u * 4.2f + seed * 1.4f + cos(v * 3.1f)) * 0.5f + 0.5f) * 0.14f
                    val ndotl = max(0f, nx * lightX + ny * lightY + nz * lightZ)
                    val ndoth = max(0f, nx * hx + ny * hy + nz * hz)

                    val sharpSpec = ndoth.pow(95f) * 0.96f
                    val secondarySpec = ndoth.pow(16f) * 0.28f

                    val causticDist = sqrt((nx - 0.30f) * (nx - 0.30f) + (ny - 0.38f) * (ny - 0.38f))
                    val caustic = exp(-causticDist * causticDist * 7.5f) * 0.75f
                    val fresnel = (1f - nz).pow(2.8f) * 0.48f

                    val topHole = exp(-((nx * nx) * 28f + (ny + 0.92f) * (ny + 0.92f) * 38f))
                    val botHole = exp(-((nx * nx) * 28f + (ny - 0.92f) * (ny - 0.92f) * 38f))
                    val holeAo = 1f - 0.72f * max(topHole, botHole)

                    val depthShade = (0.38f + 0.65f * ndotl.pow(1.05f) + swirl) * holeAo
                    val rimR = (baseR * 0.6f + coreGlowR * 0.4f) * fresnel
                    val rimG = (baseG * 0.6f + coreGlowG * 0.4f) * fresnel
                    val rimB = (baseB * 0.6f + coreGlowB * 0.4f) * fresnel

                    outR = (baseR * depthShade + coreGlowR * caustic * holeAo + rimR + (sharpSpec * 255f) + (secondarySpec * 215f))
                        .roundToInt().coerceIn(0, 255)
                    outG = (baseG * depthShade + coreGlowG * caustic * holeAo + rimG + (sharpSpec * 255f) + (secondarySpec * 235f))
                        .roundToInt().coerceIn(0, 255)
                    outB = (baseB * depthShade + coreGlowB * caustic * holeAo + rimB + (sharpSpec * 255f) + (secondarySpec * 255f))
                        .roundToInt().coerceIn(0, 255)
                } else {
                    val baseR: Float
                    val baseG: Float
                    val baseB: Float
                    when (wood) {
                        BeadWood.WALNUT -> {
                            baseR = 64f + darkVein * 138f
                            baseG = 35f + darkVein * 86f
                            baseB = 18f + darkVein * 44f
                        }
                        else -> {
                            baseR = 72f + darkVein * 164f
                            baseG = 48f + darkVein * 148f
                            baseB = 22f + darkVein * 92f
                        }
                    }

                    val ndotl = max(0f, nx * lightX + ny * lightY + nz * lightZ)
                    val diffuse = 0.23f + 0.86f * ndotl.pow(1.08f)

                    val ndoth = max(0f, nx * hx + ny * hy + nz * hz)
                    val specular = ndoth.pow(40f) * (if (wood == BeadWood.OLIVE) 0.72f else 0.58f)
                    val softSheen = ndoth.pow(8f) * 0.14f

                    val ndotRim = max(0f, nx * rimX + ny * rimY + nz * rimZ)
                    val rimBounce = ndotRim.pow(2.4f) * (1f - nz) * 0.34f

                    val edgeAo = 0.34f + 0.66f * nz.pow(0.56f)

                    val topHole = exp(-((nx * nx) * 28f + (ny + 0.92f) * (ny + 0.92f) * 38f))
                    val botHole = exp(-((nx * nx) * 28f + (ny - 0.92f) * (ny - 0.92f) * 38f))
                    val holeAo = 1f - 0.68f * max(topHole, botHole)

                    val shading = diffuse * edgeAo * holeAo

                    outR = (baseR * shading + baseR * rimBounce * 0.9f + (specular + softSheen) * 255f)
                        .roundToInt().coerceIn(0, 255)
                    outG = (baseG * shading + baseG * rimBounce * 0.78f + (specular + softSheen) * 238f)
                        .roundToInt().coerceIn(0, 255)
                    outB = (baseB * shading + baseB * rimBounce * 0.52f + (specular + softSheen) * 204f)
                        .roundToInt().coerceIn(0, 255)
                }

                pixels[y * sizePx + x] = (alpha shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        bitmap.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        bitmap.asImageBitmap()
    }
}

@Composable
internal fun TasbihScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val bn = LocalDmLanguage.current == "bn"
    val prefs = remember { context.getSharedPreferences("tasbih", Context.MODE_PRIVATE) }
    val items = remember { dhikrLibrary }
    var selectedId by rememberSaveable {
        mutableStateOf(items.first().id)
    }
    var count by remember(selectedId) {
        mutableIntStateOf(prefs.getInt("new_" + selectedId, 0).coerceAtLeast(0))
    }
    var hapticsEnabled by remember {
        mutableStateOf(prefs.getBoolean("haptics_enabled", true))
    }
    var woodName by remember {
        mutableStateOf(prefs.getString("bead_wood", BeadWood.WALNUT.name) ?: BeadWood.WALNUT.name)
    }
    val selectedWood = remember(woodName) {
        runCatching { BeadWood.valueOf(woodName) }.getOrDefault(BeadWood.WALNUT)
    }
    var showReset by remember { mutableStateOf(false) }

    val selected = items.firstOrNull { it.id == selectedId } ?: items.first()
    val fixedTarget = selected.target // null means unlimited / as many times as desired

    fun save(next: Int) {
        count = next.coerceAtLeast(0)
        prefs.edit().putInt("new_" + selected.id, count).apply()
    }

    fun countOne() {
        if (fixedTarget == null || count < fixedTarget) {
            val next = count + 1
            save(next)
            if (fixedTarget != null && next == fixedTarget) {
                TasbihHaptics.completeTarget(context, view, hapticsEnabled)
            } else if (selected.id == "tasbih_fatimah" && (next == 33 || next == 66)) {
                TasbihHaptics.completeTarget(context, view, hapticsEnabled)
            }
        }
    }

    fun toggleHaptics() {
        val next = !hapticsEnabled
        hapticsEnabled = next
        prefs.edit().putBoolean("haptics_enabled", next).apply()
        if (next) TasbihHaptics.tickGrab(context, view, true)
    }

    fun toggleWood() {
        val entries = BeadWood.entries
        val next = entries[(entries.indexOf(selectedWood) + 1) % entries.size]
        woodName = next.name
        prefs.edit().putString("bead_wood", next.name).apply()
        TasbihHaptics.tickGrab(context, view, hapticsEnabled)
    }

    val isDarkTheme = DmColors.isDark

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // MAIN INTERACTIVE AREA: Scrollable Dhikr selector (left) + 3D Threaded Tasbih Counter (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // LEFT: Supplied Dhikr entries (NO separate title/name; large Uthmani Arabic & readable Bengali)
            Column(
                modifier = Modifier
                    .weight(1.06f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items.forEach { item ->
                    val active = item.id == selectedId
                    val bg by animateColorAsState(
                        targetValue = if (active) {
                            DmColors.primary.copy(alpha = if (isDarkTheme) 0.22f else 0.12f)
                        } else {
                            DmColors.surface
                        },
                        animationSpec = tween(180),
                        label = "dhikr_selection_color"
                    )
                    val savedForItem = if (active) count else prefs.getInt("new_" + item.id, 0).coerceAtLeast(0)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!active) {
                                    TasbihHaptics.tickGrab(context, view, hapticsEnabled)
                                    selectedId = item.id
                                    count = prefs.getInt("new_" + item.id, 0).coerceAtLeast(0)
                                }
                            },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = bg),
                        border = if (active) BorderStroke(1.6.dp, DmColors.accent)
                        else BorderStroke(1.dp, DmColors.onSurface.copy(alpha = 0.08f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (item.arabic.isNotBlank()) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = item.arabic,
                                        fontFamily = UthmaniArabicFont,
                                        fontSize = 20.sp,
                                        lineHeight = 31.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) DmColors.primary else DmColors.onSurface,
                                        textAlign = TextAlign.Right,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Text(
                                    text = if (bn) "আরবি পাঠ অপেক্ষমাণ" else "Arabic text pending",
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = DmColors.accent,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Text(
                                text = if (bn) item.benefitBn else item.benefitEn,
                                fontSize = if (bn) 14.5.sp else 12.5.sp,
                                lineHeight = if (bn) 21.sp else 18.sp,
                                color = DmColors.onSurface.copy(alpha = 0.82f),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (bn) item.repetitionBn else item.repetitionEn,
                                    fontSize = if (bn) 12.5.sp else 11.sp,
                                    color = DmColors.onSurface.copy(alpha = 0.68f),
                                    fontWeight = FontWeight.Medium
                                )
                                val badgeText = if (item.target != null) {
                                    "$savedForItem / ${item.target}"
                                } else {
                                    "$savedForItem"
                                }
                                Text(
                                    text = badgeText,
                                    fontSize = 13.sp,
                                    color = if (active) DmColors.accent else DmColors.primary.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // RIGHT: Counter + Sharp 3D Threaded Wooden-Bead Tasbih Strand
            Card(
                modifier = Modifier
                    .weight(0.94f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = DmColors.surface),
                border = BorderStroke(1.dp, DmColors.accent.copy(alpha = 0.44f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AnimatedContent(
                        targetState = count,
                        transitionSpec = {
                            (slideInVertically(tween(170)) { h -> h / 2 } + fadeIn(tween(150)))
                                .togetherWith(slideOutVertically(tween(130)) { h -> -h / 2 } + fadeOut(tween(110)))
                        },
                        label = "tasbih_count_roll"
                    ) { value ->
                        Text(
                            text = value.toString(),
                            fontSize = 38.sp,
                            lineHeight = 40.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            color = DmColors.primary
                        )
                    }

                    Text(
                        text = if (fixedTarget != null) {
                            "/ $fixedTarget"
                        } else {
                            if (bn) "যতবার ইচ্ছা" else "Unlimited"
                        },
                        fontSize = 12.sp,
                        color = DmColors.onSurface.copy(alpha = 0.68f)
                    )

                    val dhikrContrastColor = if (isDarkTheme) DmColors.accent else DmColors.primary
                    if (selected.id == "tasbih_fatimah") {
                        val (phaseArabic, phaseCountText) = when {
                            count < 33 -> "سُبْحَانَ اللَّهِ" to "$count / 33"
                            count < 66 -> "الْحَمْدُ لِلَّهِ" to "${count - 33} / 33"
                            count < 100 -> "اللَّهُ أَكْبَرُ" to "${count - 66} / 34"
                            else -> tx3("Completed", "সম্পন্ন", "مکمل") to "100 / 100"
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = phaseArabic,
                                fontFamily = UthmaniArabicFont,
                                fontSize = 18.sp,
                                lineHeight = 26.sp,
                                color = dhikrContrastColor,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                        Text(
                            text = phaseCountText,
                            fontSize = 11.sp,
                            color = DmColors.primary.copy(alpha = 0.85f),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (fixedTarget != null) {
                        LinearProgressIndicator(
                            progress = { (count.toFloat() / fixedTarget.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = dhikrContrastColor,
                            trackColor = DmColors.primary.copy(alpha = 0.14f)
                        )
                        if (selected.id == "tasbih_fatimah") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth(0.86f)
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(33, 66, 100).forEach { milestone ->
                                    val reached = count >= milestone
                                    val bg = when {
                                        reached && milestone == 100 -> DmBrandColors.Success
                                        reached -> DmColors.primary
                                        else -> DmColors.primary.copy(alpha = 0.10f)
                                    }
                                    val fg = if (reached) Color.White else DmColors.onSurface.copy(alpha = 0.65f)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(bg)
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (milestone == 100 && reached) "✓ 100" else "$milestone",
                                            fontSize = 9.sp,
                                            fontWeight = if (reached) FontWeight.Bold else FontWeight.Medium,
                                            color = fg
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 1.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TasbihTinyChip(
                            label = if (bn) "হ্যাপটিক" else "Haptics",
                            active = hapticsEnabled,
                            onClick = { toggleHaptics() }
                        )
                        TasbihTinyChip(
                            label = when (LocalDmLanguage.current) {
                                "bn" -> selectedWood.labelBn
                                "ur" -> selectedWood.labelUr
                                else -> selectedWood.labelEn
                            },
                            active = true,
                            onClick = { toggleWood() }
                        )
                    }

                    // Clearly visible 1-tap wood & glass bead color swatches
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val swatches = listOf(
                            BeadWood.WALNUT to Color(0xFF7A4424),
                            BeadWood.OLIVE to Color(0xFF9E7B3A),
                            BeadWood.EMERALD_GLASS to Color(0xFF0E6B4D),
                            BeadWood.SAPPHIRE_GLASS to Color(0xFF1447A6),
                            BeadWood.RUBY_GLASS to Color(0xFF8C1D3A)
                        )
                        swatches.forEach { (option, swatchColor) ->
                            val active = (selectedWood == option)
                            Box(
                                modifier = Modifier
                                    .size(if (active) 22.dp else 18.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (option.isGlass) {
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    swatchColor.copy(alpha = 0.72f),
                                                    swatchColor,
                                                    swatchColor.copy(alpha = 0.96f)
                                                )
                                            )
                                        } else {
                                            Brush.linearGradient(listOf(swatchColor, swatchColor))
                                        }
                                    )
                                    .clickable {
                                        woodName = option.name
                                        prefs.edit().putString("bead_wood", option.name).apply()
                                        TasbihHaptics.tickGrab(context, view, hapticsEnabled)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (active) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.92f))
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(1.dp))

                    // Interactive 3D Threaded Wooden-Bead Strand
                    Tasbih3DThreadedStrand(
                        count = count,
                        fixedTarget = fixedTarget,
                        wood = selectedWood,
                        hapticsEnabled = hapticsEnabled,
                        surfaceColor = DmColors.surface,
                        isDark = isDarkTheme,
                        onCountOne = { countOne() },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (count > 0) {
                                    TasbihHaptics.tickGrab(context, view, hapticsEnabled)
                                    save(count - 1)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            enabled = count > 0
                        ) {
                            Text(if (bn) "পূর্বেরটি" else "Undo", fontSize = if (bn) 13.5.sp else 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showReset = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                        ) {
                            Text(if (bn) "রিসেট" else "Reset", fontSize = if (bn) 13.5.sp else 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text(tx3("Reset this dhikr?", "এই যিকিরের গণনা রিসেট করবেন?", "کیا اس ذکر کی گنتی ری سیٹ کریں؟")) },
            text = { Text(tx3("Only this dhikr's saved count will be reset.", "শুধু এই যিকিরের সংরক্ষিত গণনা শূন্য হবে।", "صرف اس ذکر کی محفوظ شدہ گنتی صفر ہو جائے گی۔")) },
            confirmButton = {
                TextButton(onClick = {
                    TasbihHaptics.tickThreshold(context, view, hapticsEnabled)
                    save(0)
                    showReset = false
                }) { Text(tx3("Reset", "রিসেট", "ری سیٹ")) }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) { Text(tx3("Cancel", "বাতিল", "منسوخ")) }
            }
        )
    }
}

@Composable
private fun TasbihTinyChip(label: String, active: Boolean, onClick: () -> Unit) {
    val bn = LocalDmLanguage.current == "bn"
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (active) DmColors.accent.copy(alpha = 0.16f)
                else DmColors.onSurface.copy(alpha = 0.06f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(
                    color = if (active) DmColors.accent else DmColors.onSurface.copy(alpha = 0.35f),
                    shape = CircleShape
                )
        )
        Text(
            text = label,
            fontSize = if (bn) 12.sp else 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) DmColors.onSurface else DmColors.onSurface.copy(alpha = 0.62f)
        )
    }
}

/**
 * Evaluates a smooth continuous horizontal displacement along the flexible Tasbih string
 * centered at (anchorY) with lateral deflection (bowX). Every bead center is sampled from
 * this EXACT curve so the string always passes cleanly through the center of every bead.
 */
private fun stringCurveX(y: Float, centerX: Float, anchorY: Float, bowX: Float, h: Float): Float {
    if (abs(bowX) < 0.05f || h <= 1f) return centerX
    val span = (h * 0.56f).coerceAtLeast(1f)
    val norm = ((y - anchorY) / span).coerceIn(-1.2f, 1.2f)
    // Smooth Gaussian-like bell curve clamped cleanly at top/bottom anchors
    val weight = exp(-(norm * norm) * 2.15f)
    return centerX + bowX * weight
}

private fun stringTangentAngleDeg(y: Float, centerX: Float, anchorY: Float, bowX: Float, h: Float): Float {
    val eps = 6f
    val dx = stringCurveX(y + eps, centerX, anchorY, bowX, h) - stringCurveX(y - eps, centerX, anchorY, bowX, h)
    val dy = eps * 2f
    // Slight negative sign so tilting aligns visually with hanging gravity feel
    val deg = (-atan2(dx, dy) * 180.0 / PI).toFloat()
    return deg.coerceIn(-12f, 12f)
}

@Composable
private fun Tasbih3DThreadedStrand(
    count: Int,
    fixedTarget: Int?,
    wood: BeadWood,
    hapticsEnabled: Boolean,
    surfaceColor: Color,
    isDark: Boolean,
    onCountOne: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val beadBitmaps = remember(wood) { generateWoodBeadBitmaps(wood, sizePx = 160) }

    val pullProgress = remember { Animatable(0f) }   // 0 = top of gap, 1 = landed on lower stack
    val stretchX = remember { Animatable(0f) }       // horizontal elastic swing of string (px)
    val stretchY = remember { Animatable(0f) }       // vertical rubber-band over-stretch (px)
    val beadTiltDeg = remember { Animatable(0f) }    // natural slight rotation on drag & settle
    val stackRecoil = remember { Animatable(0f) }    // lower stack spring catch ripple
    val holdScale = remember { Animatable(1f) }      // subtle grab enlargement
    val advanceShift = remember { Animatable(0f) }   // smooth upper stack step-down after commit

    var animatingCommit by remember { mutableStateOf(false) }

    val cordShadow = Color(0xFF140A04).copy(alpha = if (isDark) 0.78f else 0.36f)
    val cordDarkEdge = if (wood == BeadWood.OLIVE) Color(0xFF6B4E2B) else Color(0xFF4F341D)
    val cordCoreColor = if (wood == BeadWood.OLIVE) Color(0xFFB38B56) else Color(0xFF8C643C)
    val cordLitColor = if (wood == BeadWood.OLIVE) Color(0xFFE7CA94) else Color(0xFFD0A370)

    Box(
        modifier = modifier
            .pointerInput(count, fixedTarget, hapticsEnabled) {
                var isAnimating = false
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (isAnimating || animatingCommit) return@awaitEachGesture
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    val startPos = down.position
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val radius = min(w * 0.28f, h * 0.095f).coerceAtLeast(22f)
                    val gapHeight = max(radius * 2.25f, h * 0.21f)
                    val maxBowX = w * 0.28f
                    val maxOverY = radius * 0.95f

                    var thresholdCrossed = false
                    var movedBeyondSlop = false
                    val touchSlop = viewConfiguration.touchSlop

                    TasbihHaptics.tickGrab(context, view, hapticsEnabled)
                    scope.launch {
                        holdScale.animateTo(1.06f, spring(stiffness = Spring.StiffnessMedium))
                    }

                    var pointerUp = false
                    var lastPull = 0f

                    while (!pointerUp) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            pointerUp = true
                            break
                        }
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        if (!movedBeyondSlop && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                            movedBeyondSlop = true
                        }

                        val bowedX = elasticClamp(dx, maxBowX)
                        val pullF: Float
                        val overY: Float
                        if (dy >= 0f) {
                            pullF = (dy / gapHeight).coerceIn(0f, 1f)
                            overY = if (dy > gapHeight) elasticClamp(dy - gapHeight, radius * 0.55f) else 0f
                        } else {
                            pullF = 0f
                            overY = elasticClamp(dy, maxOverY)
                        }
                        lastPull = pullF

                        // Subtle natural wooden bead rotation tied to lateral displacement (clamped ±11°)
                        val tiltTarget = ((bowedX / maxBowX) * 10.5f).coerceIn(-11f, 11f)

                        if (!thresholdCrossed && pullF >= 0.48f) {
                            thresholdCrossed = true
                            TasbihHaptics.tickThreshold(context, view, hapticsEnabled)
                        } else if (thresholdCrossed && pullF < 0.36f) {
                            thresholdCrossed = false
                        }

                        scope.launch {
                            pullProgress.snapTo(pullF)
                            stretchX.snapTo(bowedX)
                            stretchY.snapTo(overY)
                            beadTiltDeg.snapTo(tiltTarget)
                        }
                    }

                    val velocityY = velocityTracker.calculateVelocity().y
                    val canCount = fixedTarget == null || count < fixedTarget
                    val shouldCommit = canCount && (
                        !movedBeyondSlop || // quick tap smoothly pulls one bead down
                        lastPull >= 0.46f ||
                        (velocityY > 680f && lastPull > 0.16f)
                    )

                    if (shouldCommit) {
                        isAnimating = true
                        animatingCommit = true
                        scope.launch { holdScale.animateTo(1f, tween(90)) }
                        scope.launch {
                            stretchX.animateTo(
                                0f,
                                spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            stretchY.animateTo(
                                0f,
                                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                        scope.launch {
                            beadTiltDeg.animateTo(
                                0f,
                                spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            pullProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = if (movedBeyondSlop) 95 else 160,
                                    easing = FastOutSlowInEasing
                                )
                            )
                            TasbihHaptics.clickBead(context, view, hapticsEnabled)
                            stackRecoil.snapTo(1f)
                            launch {
                                stackRecoil.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)
                                )
                            }
                            onCountOne()
                            pullProgress.snapTo(0f)
                            advanceShift.snapTo(-1f)
                            advanceShift.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                            )
                            animatingCommit = false
                            isAnimating = false
                        }
                    } else {
                        // Gentle gravity/elastic damping back to center with slight swing, zero exaggeration
                        scope.launch { holdScale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium)) }
                        scope.launch {
                            pullProgress.animateTo(
                                0f,
                                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            stretchX.animateTo(
                                0f,
                                spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            stretchY.animateTo(
                                0f,
                                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            beadTiltDeg.animateTo(
                                0f,
                                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerX = w * 0.5f

            val radius = min(w * 0.285f, h * 0.092f).coerceAtLeast(20f)
            val spacing = radius * 2.06f
            val gapHeight = max(radius * 2.25f, h * 0.21f)

            val upperRestY = h * 0.48f - gapHeight * 0.5f
            val lowerRestY = h * 0.48f + gapHeight * 0.5f

            val pull = pullProgress.value
            val bowX = stretchX.value
            val overY = stretchY.value
            val userTilt = beadTiltDeg.value
            val recoil = stackRecoil.value
            val activeScale = holdScale.value
            val upperStep = advanceShift.value

            val activeY = upperRestY + pull * (lowerRestY - upperRestY) + overY + upperStep * spacing
            val activeX = stringCurveX(activeY, centerX, activeY, bowX, h)

            // Subtle ambient studio warmth behind the pull gap
            val ambientGlowColor = when (wood) {
                BeadWood.OLIVE -> Color(0xFFD9AE6A)
                BeadWood.EMERALD_GLASS -> Color(0xFF199B6D)
                BeadWood.SAPPHIRE_GLASS -> Color(0xFF2872E0)
                BeadWood.RUBY_GLASS -> Color(0xFFB82B4C)
                else -> Color(0xFFB47A46)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ambientGlowColor.copy(alpha = if (isDark) 0.16f else 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(activeX, h * 0.48f),
                    radius = max(w, h) * 0.40f
                ),
                radius = max(w, h) * 0.40f,
                center = Offset(activeX, h * 0.48f)
            )

            // ------------------------------------------------------------------
            // SHARP CONTINUOUS BRAIDED STRING (passes strictly through every bead)
            // ------------------------------------------------------------------
            val stretchFactor = (abs(bowX) + abs(overY)) / (radius * 3.8f)
            val cordWidth = (radius * 0.145f * (1f - 0.12f * stretchFactor.coerceIn(0f, 1f))).coerceIn(4.8f, 8.8f)

            val sampleCount = 72
            val cordPoints = Array(sampleCount + 1) { i ->
                val y = -radius + (h + radius * 2f) * (i.toFloat() / sampleCount)
                val x = stringCurveX(y, centerX, activeY, bowX, h)
                Offset(x, y)
            }
            val cordPath = Path().apply {
                moveTo(cordPoints[0].x, cordPoints[0].y)
                for (i in 1 until cordPoints.size) {
                    lineTo(cordPoints[i].x, cordPoints[i].y)
                }
            }
            val shadowPath = Path().apply {
                moveTo(cordPoints[0].x + 1.8f, cordPoints[0].y)
                for (i in 1 until cordPoints.size) {
                    lineTo(cordPoints[i].x + 1.8f, cordPoints[i].y)
                }
            }
            val litPath = Path().apply {
                moveTo(cordPoints[0].x - cordWidth * 0.22f, cordPoints[0].y)
                for (i in 1 until cordPoints.size) {
                    lineTo(cordPoints[i].x - cordWidth * 0.22f, cordPoints[i].y)
                }
            }

            // Pass 1: Crisp directional drop shadow behind cord
            drawPath(
                path = shadowPath,
                color = cordShadow,
                style = Stroke(width = cordWidth * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Pass 2: Dark outer outline for razor-sharp visual definition
            drawPath(
                path = cordPath,
                color = cordDarkEdge,
                style = Stroke(width = cordWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Pass 3: Solid braided cord core
            drawPath(
                path = cordPath,
                color = cordCoreColor,
                style = Stroke(width = cordWidth * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Pass 4: Cylindrical warm light strip on the key-lit side of the cord
            drawPath(
                path = litPath,
                color = cordLitColor.copy(alpha = 0.70f),
                style = Stroke(width = cordWidth * 0.28f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Pass 5: Crisp perpendicular twisted-braid notches aligned to exact tangent
            val tickStepPx = max(5.5f, cordWidth * 1.08f)
            var yWalk = -radius * 0.5f
            var tickIdx = 0
            while (yWalk < h + radius * 0.5f) {
                val px = stringCurveX(yWalk, centerX, activeY, bowX, h)
                val nx = stringCurveX(yWalk + 4f, centerX, activeY, bowX, h)
                val dx = nx - px
                val dy = 4f
                val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                val tx = dx / len
                val ty = dy / len
                val perpX = -ty
                val perpY = tx
                val slant = if (tickIdx % 2 == 0) 0.34f else -0.34f
                val halfSpan = cordWidth * 0.42f
                drawLine(
                    color = if (tickIdx % 2 == 0) cordLitColor.copy(alpha = 0.85f) else cordDarkEdge.copy(alpha = 0.65f),
                    start = Offset(px - perpX * halfSpan + tx * halfSpan * slant, yWalk - perpY * halfSpan + ty * halfSpan * slant),
                    end = Offset(px + perpX * halfSpan - tx * halfSpan * slant, yWalk + perpY * halfSpan - ty * halfSpan * slant),
                    strokeWidth = max(1.1f, cordWidth * 0.18f),
                    cap = StrokeCap.Round
                )
                yWalk += tickStepPx
                tickIdx++
            }

            // ------------------------------------------------------------------
            // UPPER WAITING STACK (strictly centered on stringCurveX)
            // ------------------------------------------------------------------
            for (slot in 4 downTo 1) {
                val baseY = upperRestY - slot * spacing + upperStep * spacing
                if (baseY < -radius * 1.6f) continue
                val chainFactor = exp(-slot * 0.72f)
                val pullFollow = if (overY < 0f) overY * chainFactor * 0.65f else pull * spacing * 0.13f * chainFactor
                val beadY = baseY + pullFollow
                val beadX = stringCurveX(beadY, centerX, activeY, bowX, h)
                val beadAngle = stringTangentAngleDeg(beadY, centerX, activeY, bowX, h) * 0.85f
                val distFade = (1f - ((slot - 1) * 0.14f)).coerceIn(0.48f, 1f)
                val perspectiveScale = (1f - slot * 0.028f).coerceIn(0.85f, 1f)
                val bitmapIndex = Math.floorMod(count + slot, beadBitmaps.size)

                drawThreaded3DBead(
                    bitmap = beadBitmaps[bitmapIndex],
                    center = Offset(beadX, beadY),
                    radius = radius * perspectiveScale,
                    alpha = distFade,
                    rotationDeg = beadAngle,
                    shadowColor = cordShadow,
                    cordWidth = cordWidth,
                    glintShift = Offset(-bowX * 0.03f, -overY * 0.03f),
                    isActive = false
                )
            }

            // ------------------------------------------------------------------
            // LOWER PULLED STACK (strictly centered on stringCurveX)
            // ------------------------------------------------------------------
            for (slot in 0..3) {
                val baseY = lowerRestY + slot * spacing
                if (baseY > h + radius * 1.6f) continue
                val recoilOffset = recoil * radius * 0.20f * exp(-slot * 0.68f)
                val overFollow = if (overY > 0f) overY * exp(-slot * 0.78f) * 0.50f else 0f
                val beadY = baseY + recoilOffset + overFollow
                val beadX = stringCurveX(beadY, centerX, activeY, bowX, h)
                val beadAngle = stringTangentAngleDeg(beadY, centerX, activeY, bowX, h) * 0.75f
                val distFade = (1f - (slot * 0.14f)).coerceIn(0.48f, 1f)
                val perspectiveScale = (1f - slot * 0.025f).coerceIn(0.85f, 1f)
                val bitmapIndex = Math.floorMod(count - 1 - slot, beadBitmaps.size)

                drawThreaded3DBead(
                    bitmap = beadBitmaps[bitmapIndex],
                    center = Offset(beadX, beadY),
                    radius = radius * perspectiveScale,
                    alpha = distFade,
                    rotationDeg = beadAngle,
                    shadowColor = cordShadow,
                    cordWidth = cordWidth,
                    glintShift = Offset.Zero,
                    isActive = false
                )
            }

            // ------------------------------------------------------------------
            // ACTIVE THREADED BEAD (smooth 2D elastic swing + subtle rotation)
            // ------------------------------------------------------------------
            val activeBitmapIndex = Math.floorMod(count, beadBitmaps.size)
            drawThreaded3DBead(
                bitmap = beadBitmaps[activeBitmapIndex],
                center = Offset(activeX, activeY),
                radius = radius * activeScale * (1.03f + pull * 0.025f),
                alpha = 1f,
                rotationDeg = userTilt,
                shadowColor = cordShadow,
                cordWidth = cordWidth,
                glintShift = Offset(-bowX * 0.08f, -overY * 0.05f),
                isActive = true
            )

            // Soft top/bottom atmospheric depth fade matching active theme surface
            val vignetteHeight = h * 0.14f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(surfaceColor, surfaceColor.copy(alpha = 0f)),
                    startY = 0f,
                    endY = vignetteHeight
                ),
                size = Size(w, vignetteHeight)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(surfaceColor.copy(alpha = 0f), surfaceColor),
                    startY = h - vignetteHeight,
                    endY = h
                ),
                topLeft = Offset(0f, h - vignetteHeight),
                size = Size(w, vignetteHeight)
            )
        }
    }
}

private fun DrawScope.drawThreaded3DBead(
    bitmap: ImageBitmap,
    center: Offset,
    radius: Float,
    alpha: Float,
    rotationDeg: Float,
    shadowColor: Color,
    cordWidth: Float,
    glintShift: Offset,
    isActive: Boolean
) {
    // Contact shadow behind sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                shadowColor.copy(alpha = (if (isActive) 0.50f else 0.34f) * alpha),
                Color.Transparent
            ),
            center = Offset(center.x + radius * 0.12f, center.y + radius * 0.22f),
            radius = radius * (if (isActive) 1.24f else 1.12f)
        ),
        radius = radius * (if (isActive) 1.24f else 1.12f),
        center = Offset(center.x + radius * 0.12f, center.y + radius * 0.22f)
    )

    rotate(degrees = rotationDeg, pivot = center) {
        val diameter = (radius * 2f).roundToInt().coerceAtLeast(1)
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(
                (center.x - radius).roundToInt(),
                (center.y - radius).roundToInt()
            ),
            dstSize = IntSize(diameter, diameter),
            alpha = alpha
        )

        // Subtle crisp top & bottom threaded-hole shadows showing the cord passes through the center
        val holeRx = (cordWidth * 0.72f).coerceAtLeast(3.2f)
        val holeColor = Color(0xFF120803).copy(alpha = 0.72f * alpha)
        drawOval(
            color = holeColor,
            topLeft = Offset(center.x - holeRx, center.y - radius * 0.99f),
            size = Size(holeRx * 2f, max(3.2f, radius * 0.14f))
        )
        drawOval(
            color = holeColor,
            topLeft = Offset(center.x - holeRx, center.y + radius * 0.86f),
            size = Size(holeRx * 2f, max(3.2f, radius * 0.14f))
        )
    }

    // Dynamic glossy studio specular glint moving opposite displacement
    if (isActive) {
        val glintCenter = Offset(
            center.x - radius * 0.32f + glintShift.x.coerceIn(-radius * 0.18f, radius * 0.18f),
            center.y - radius * 0.37f + glintShift.y.coerceIn(-radius * 0.16f, radius * 0.16f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.40f * alpha), Color.Transparent),
                center = glintCenter,
                radius = radius * 0.36f
            ),
            radius = radius * 0.36f,
            center = glintCenter
        )
    }
}
