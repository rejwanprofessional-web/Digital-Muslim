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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

private enum class BeadWood(val labelEn: String, val labelBn: String) {
    WALNUT("Walnut", "আখরোট"),
    OLIVE("Olive", "জলপাই")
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
                    vib.vibrate(VibrationEffect.createOneShot(22L, 125))
                    return
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(18L)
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
                            longArrayOf(0L, 26L, 55L, 42L),
                            intArrayOf(0, 140, 0, 210),
                            -1
                        )
                    )
                    return
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(longArrayOf(0L, 25L, 55L, 40L), -1)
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
 * glossy Blinn-Phong specular highlight, rim bounce light and cord-hole AO.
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
                val alpha = ((1f - smoothStep(0.955f, 1.0f, r)) * 255f).roundToInt().coerceIn(0, 255)
                val nz = sqrt(max(0f, 1f - r2))

                // Pseudo-spherical UV coordinates for believable wrapped grain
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

                val baseR: Float
                val baseG: Float
                val baseB: Float
                when (wood) {
                    BeadWood.WALNUT -> {
                        // Rich walnut wood: espresso grain veins to warm honey-brown midtones
                        baseR = 64f + darkVein * 138f
                        baseG = 35f + darkVein * 86f
                        baseB = 18f + darkVein * 44f
                    }
                    BeadWood.OLIVE -> {
                        // Reference olive wood: dramatic dark olive-brown swirls to pale warm cream-gold
                        baseR = 72f + darkVein * 164f
                        baseG = 48f + darkVein * 148f
                        baseB = 22f + darkVein * 92f
                    }
                }

                // 3D Lighting
                val ndotl = max(0f, nx * lightX + ny * lightY + nz * lightZ)
                val diffuse = 0.23f + 0.86f * ndotl.pow(1.08f)

                val ndoth = max(0f, nx * hx + ny * hy + nz * hz)
                val specular = ndoth.pow(40f) * (if (wood == BeadWood.OLIVE) 0.72f else 0.58f)
                val softSheen = ndoth.pow(8f) * 0.14f

                val ndotRim = max(0f, nx * rimX + ny * rimY + nz * rimZ)
                val rimBounce = ndotRim.pow(2.4f) * (1f - nz) * 0.34f

                // Edge depth darkening (Fresnel AO)
                val edgeAo = 0.34f + 0.66f * nz.pow(0.56f)

                // Subtle top & bottom cord-hole ambient occlusion dimples
                val topHole = exp(-((nx * nx) * 26f + (ny + 0.91f) * (ny + 0.91f) * 32f))
                val botHole = exp(-((nx * nx) * 26f + (ny - 0.91f) * (ny - 0.91f) * 32f))
                val holeAo = 1f - 0.58f * max(topHole, botHole)

                val shading = diffuse * edgeAo * holeAo

                val outR = (baseR * shading + baseR * rimBounce * 0.9f + (specular + softSheen) * 255f)
                    .roundToInt().coerceIn(0, 255)
                val outG = (baseG * shading + baseG * rimBounce * 0.78f + (specular + softSheen) * 238f)
                    .roundToInt().coerceIn(0, 255)
                val outB = (baseB * shading + baseB * rimBounce * 0.52f + (specular + softSheen) * 204f)
                    .roundToInt().coerceIn(0, 255)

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
    val items = remember { dhikrLibrary.take(6) }
    var selectedId by rememberSaveable { mutableStateOf(items.first().id) }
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

    val selected = items.first { it.id == selectedId }
    val target = selected.target ?: 100

    fun save(next: Int) {
        count = next.coerceAtLeast(0)
        prefs.edit().putInt("new_" + selectedId, count).apply()
    }

    fun countOne() {
        if (count < target) {
            val next = count + 1
            save(next)
            if (next == target) {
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
        val next = if (selectedWood == BeadWood.WALNUT) BeadWood.OLIVE else BeadWood.WALNUT
        woodName = next.name
        prefs.edit().putString("bead_wood", next.name).apply()
        TasbihHaptics.tickGrab(context, view, hapticsEnabled)
    }

    val isDarkTheme = DmColors.id == "dark" || DmColors.id == "amoled"

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // LEFT: Approved 6 adhkar simultaneously visible
            Column(
                modifier = Modifier
                    .weight(1.04f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                items.forEach { item ->
                    val active = item.id == selectedId
                    val bg by animateColorAsState(
                        targetValue = if (active) DmColors.primary.copy(alpha = if (isDarkTheme) 0.22f else 0.13f) else DmColors.surface,
                        animationSpec = tween(180),
                        label = "dhikr_selection_color"
                    )
                    val savedForItem = if (active) count else prefs.getInt("new_" + item.id, 0).coerceAtLeast(0)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 2.dp)
                            .clickable {
                                if (!active) {
                                    TasbihHaptics.tickGrab(context, view, hapticsEnabled)
                                    selectedId = item.id
                                    count = prefs.getInt("new_" + item.id, 0).coerceAtLeast(0)
                                }
                            },
                        shape = RoundedCornerShape(13.dp),
                        colors = CardDefaults.cardColors(containerColor = bg),
                        border = if (active) BorderStroke(1.5.dp, DmColors.accent)
                        else BorderStroke(1.dp, DmColors.onSurface.copy(alpha = 0.08f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = item.arabic,
                                fontSize = 17.sp,
                                lineHeight = 24.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) DmColors.primary else DmColors.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 3
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (bn) item.bn else item.en,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                color = DmColors.onSurface.copy(alpha = 0.74f),
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                            if (active) {
                                Text(
                                    text = "$savedForItem / ${item.target ?: 100}",
                                    fontSize = 10.sp,
                                    color = DmColors.accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // RIGHT: 3D Elastic Wooden-Bead Tasbih Counter
            Card(
                modifier = Modifier
                    .weight(0.96f)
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
                    Text(
                        text = if (bn) "যিকির গণনা" else "DHIKR COUNTER",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = DmColors.primary,
                        letterSpacing = 0.6.sp
                    )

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
                        text = if (selected.target == null) {
                            if (bn) "ব্যক্তিগত গণনা" else "PERSONAL COUNT"
                        } else {
                            "/ $target"
                        },
                        fontSize = 10.sp,
                        color = DmColors.onSurface.copy(alpha = 0.65f)
                    )

                    LinearProgressIndicator(
                        progress = { (count.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = DmColors.accent,
                        trackColor = DmColors.primary.copy(alpha = 0.14f)
                    )

                    // Interactive compact toggles: Haptics + Wood Finish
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
                            label = if (bn) selectedWood.labelBn else selectedWood.labelEn,
                            active = true,
                            onClick = { toggleWood() }
                        )
                    }

                    Text(
                        text = if (bn) "দানা ধরে নিচে টানুন" else "HOLD & PULL DOWN",
                        fontSize = 8.5.sp,
                        color = DmColors.onSurface.copy(alpha = 0.62f),
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp
                    )

                    // Interactive 3D Elastic Wooden Bead Strand
                    Tasbih3DElasticStrand(
                        count = count,
                        target = target,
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

                    Text(
                        text = selected.arabic,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = DmColors.accent,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                    Text(
                        text = if (bn) selected.timeBn else selected.timeEn,
                        fontSize = 8.5.sp,
                        lineHeight = 11.sp,
                        color = DmColors.onSurface.copy(alpha = 0.66f),
                        textAlign = TextAlign.Center,
                        maxLines = 2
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
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                            enabled = count > 0
                        ) {
                            Text(if (bn) "পূর্বেরটি" else "Undo", fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = { showReset = true },
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                        ) {
                            Text(if (bn) "রিসেট" else "Reset", fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        Text(
            text = if (bn) {
                "যিকির নির্বাচন করুন • দানা ধরে উপরে-নিচে বা ডানে-বামে টেনে দেখুন, নিচে টানলে গণনা হবে"
            } else {
                "Choose a dhikr • Hold & stretch the cord, pull down one bead to count"
            },
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = DmColors.onSurface.copy(alpha = 0.62f),
            fontSize = 9.5.sp
        )
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text(tx("Reset this dhikr?", "এই যিকিরের গণনা রিসেট করবেন?")) },
            text = { Text(tx("Only this dhikr's saved count will be reset.", "শুধু এই যিকিরের সংরক্ষিত গণনা শূন্য হবে।")) },
            confirmButton = {
                TextButton(onClick = {
                    TasbihHaptics.tickThreshold(context, view, hapticsEnabled)
                    save(0)
                    showReset = false
                }) { Text(tx("Reset", "রিসেট")) }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) { Text(tx("Cancel", "বাতিল")) }
            }
        )
    }
}

@Composable
private fun TasbihTinyChip(label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (active) DmColors.accent.copy(alpha = 0.16f)
                else DmColors.onSurface.copy(alpha = 0.06f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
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
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) DmColors.onSurface else DmColors.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun Tasbih3DElasticStrand(
    count: Int,
    target: Int,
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

    // Physics animatables (60/120fps canvas reads)
    val pullProgress = remember { Animatable(0f) }      // 0 = top of gap, 1 = landed on lower stack
    val stretchX = remember { Animatable(0f) }          // horizontal elastic cord bow (px)
    val stretchY = remember { Animatable(0f) }          // vertical rubber-band over-stretch (px)
    val stackRecoil = remember { Animatable(0f) }       // lower stack spring impact ripple
    val holdScale = remember { Animatable(1f) }         // subtle grab enlargement
    val advanceShift = remember { Animatable(0f) }      // smooth upper stack step-down after commit

    var animatingCommit by remember { mutableStateOf(false) }

    val cordBaseColor = if (wood == BeadWood.OLIVE) Color(0xFFB58C5A) else Color(0xFF8C633B)
    val cordHighlight = if (wood == BeadWood.OLIVE) Color(0xFFE0BF8A) else Color(0xFFC29563)
    val cordShadow = Color(0xFF1A0E06).copy(alpha = if (isDark) 0.72f else 0.32f)

    Box(
        modifier = modifier
            .pointerInput(count, target, hapticsEnabled) {
                var isAnimating = false
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (isAnimating || animatingCommit) return@awaitEachGesture
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    val startPos = down.position
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val radius = min(w * 0.28f, h * 0.088f).coerceAtLeast(24f)
                    val gapHeight = max(radius * 2.35f, h * 0.22f)
                    val maxBowX = w * 0.34f
                    val maxOverY = radius * 1.1f

                    var thresholdCrossed = false
                    var movedBeyondSlop = false
                    val touchSlop = viewConfiguration.touchSlop

                    TasbihHaptics.tickGrab(context, view, hapticsEnabled)
                    scope.launch {
                        holdScale.animateTo(1.07f, spring(stiffness = Spring.StiffnessMedium))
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
                            overY = if (dy > gapHeight) elasticClamp(dy - gapHeight, radius * 0.65f) else 0f
                        } else {
                            pullF = 0f
                            overY = elasticClamp(dy, maxOverY)
                        }
                        lastPull = pullF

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
                        }
                    }

                    val velocityY = velocityTracker.calculateVelocity().y
                    val shouldCommit = (count < target) && (
                        !movedBeyondSlop || // quick tap smoothly pulls one bead down
                        lastPull >= 0.46f ||
                        (velocityY > 680f && lastPull > 0.16f)
                    )

                    if (shouldCommit) {
                        isAnimating = true
                        animatingCommit = true
                        scope.launch {
                            holdScale.animateTo(1f, tween(90))
                        }
                        scope.launch {
                            stretchX.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                            )
                        }
                        scope.launch {
                            stretchY.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                            )
                        }
                        scope.launch {
                            pullProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = if (movedBeyondSlop) 95 else 165, easing = FastOutSlowInEasing)
                            )
                            TasbihHaptics.clickBead(context, view, hapticsEnabled)
                            // Lower stack catches the bead with a gentle recoil bump
                            stackRecoil.snapTo(1f)
                            launch {
                                stackRecoil.animateTo(
                                    0f,
                                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
                                )
                            }
                            onCountOne()
                            pullProgress.snapTo(0f)
                            // Upper stack smoothly settles downward by one bead slot
                            advanceShift.snapTo(-1f)
                            advanceShift.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                            )
                            animatingCommit = false
                            isAnimating = false
                        }
                    } else {
                        // Elastic snap-back with lively damped cord sway
                        scope.launch {
                            holdScale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium))
                        }
                        scope.launch {
                            pullProgress.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            stretchX.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            stretchY.animateTo(
                                0f,
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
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

            val radius = min(w * 0.285f, h * 0.088f).coerceAtLeast(22f)
            val spacing = radius * 2.04f
            val gapHeight = max(radius * 2.35f, h * 0.22f)

            val upperRestY = h * 0.48f - gapHeight * 0.5f
            val lowerRestY = h * 0.48f + gapHeight * 0.5f

            val pull = pullProgress.value
            val bowX = stretchX.value
            val overY = stretchY.value
            val recoil = stackRecoil.value
            val activeScale = holdScale.value
            val upperStep = advanceShift.value

            // Subtle ambient studio glow behind the pull gap
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (wood == BeadWood.OLIVE) Color(0xFFD9AE6A) else Color(0xFFB47A46))
                            .copy(alpha = if (isDark) 0.14f else 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(centerX + bowX * 0.22f, h * 0.48f),
                    radius = max(w, h) * 0.42f
                ),
                radius = max(w, h) * 0.42f,
                center = Offset(centerX + bowX * 0.22f, h * 0.48f)
            )

            // Active bead position (the bottom-most bead of the upper stack being pulled down)
            val activeY = upperRestY + pull * (lowerRestY - upperRestY) + overY + upperStep * spacing
            val activeX = centerX + bowX

            // Compute cord tension factor (slightly thins the cord as it stretches taut)
            val stretchAmount = (abs(bowX) + abs(overY)) / (radius * 3.5f)
            val cordWidth = (radius * 0.14f * (1f - 0.18f * stretchAmount.coerceIn(0f, 1f))).coerceAtLeast(3.2f)

            // Build smooth elastic Bezier cord path from top edge -> active bead -> bottom edge
            val upperCtrlX = centerX + bowX * 0.46f
            val upperCtrlY = activeY * 0.52f
            val lowerCtrlX = centerX + bowX * 0.42f
            val lowerCtrlY = activeY + (h - activeY) * 0.48f

            val cordPath = Path().apply {
                moveTo(centerX, -radius)
                quadraticBezierTo(upperCtrlX, upperCtrlY, activeX, activeY)
                quadraticBezierTo(lowerCtrlX, lowerCtrlY, centerX, h + radius)
            }

            // Pass 1: Cord soft shadow
            drawPath(
                path = cordPath,
                color = cordShadow,
                style = Stroke(width = cordWidth * 1.45f, cap = StrokeCap.Round)
            )
            // Pass 2: Braided hemp/twine base
            drawPath(
                path = cordPath,
                color = cordBaseColor,
                style = Stroke(width = cordWidth, cap = StrokeCap.Round)
            )
            // Pass 3: Twisted diagonal braid highlights along the curved cord
            val steps = 42
            for (i in 0 until steps) {
                val t = i.toFloat() / steps
                val pt = sampleCordPoint(t, centerX, -radius, upperCtrlX, upperCtrlY, activeX, activeY, lowerCtrlX, lowerCtrlY, h + radius)
                val next = sampleCordPoint((i + 0.55f) / steps, centerX, -radius, upperCtrlX, upperCtrlY, activeX, activeY, lowerCtrlX, lowerCtrlY, h + radius)
                val alpha = if (i % 2 == 0) 0.58f else 0.16f
                drawLine(
                    color = cordHighlight.copy(alpha = alpha),
                    start = Offset(pt.x - cordWidth * 0.25f, pt.y),
                    end = Offset(next.x + cordWidth * 0.25f, next.y),
                    strokeWidth = cordWidth * 0.44f,
                    cap = StrokeCap.Round
                )
            }

            // Draw upper waiting stack (3 beads above the active bead)
            for (slot in 4 downTo 1) {
                val baseY = upperRestY - slot * spacing + upperStep * spacing
                if (baseY < -radius * 1.6f) continue
                val chainFactor = exp(-slot * 0.72f)
                val beadX = centerX + bowX * chainFactor
                val pullFollow = (if (overY < 0f) overY * chainFactor * 0.72f else pull * spacing * 0.14f * chainFactor)
                val beadY = baseY + pullFollow
                val distFade = (1f - ((slot - 1) * 0.16f)).coerceIn(0.45f, 1f)
                val perspectiveScale = (1f - slot * 0.032f).coerceIn(0.84f, 1f)
                val bitmapIndex = Math.floorMod(count + slot, beadBitmaps.size)

                draw3DBead(
                    bitmap = beadBitmaps[bitmapIndex],
                    center = Offset(beadX, beadY),
                    radius = radius * perspectiveScale,
                    alpha = distFade,
                    shadowColor = cordShadow,
                    glintShift = Offset(-bowX * 0.04f, -overY * 0.04f),
                    isActive = false
                )
            }

            // Draw lower pulled stack (4 beads below the gap)
            for (slot in 0..3) {
                val baseY = lowerRestY + slot * spacing
                if (baseY > h + radius * 1.6f) continue
                val chainFactor = exp(-(slot + 1) * 0.85f)
                val beadX = centerX + bowX * chainFactor * 0.48f
                val recoilOffset = recoil * radius * 0.22f * exp(-slot * 0.65f)
                val overFollow = if (overY > 0f) overY * exp(-slot * 0.75f) * 0.55f else 0f
                val beadY = baseY + recoilOffset + overFollow
                val distFade = (1f - (slot * 0.15f)).coerceIn(0.45f, 1f)
                val perspectiveScale = (1f - slot * 0.028f).coerceIn(0.84f, 1f)
                val bitmapIndex = Math.floorMod(count - 1 - slot, beadBitmaps.size)

                draw3DBead(
                    bitmap = beadBitmaps[bitmapIndex],
                    center = Offset(beadX, beadY),
                    radius = radius * perspectiveScale,
                    alpha = distFade,
                    shadowColor = cordShadow,
                    glintShift = Offset.Zero,
                    isActive = false
                )
            }

            // Draw active grabbed/pulling bead on top for crisp overlap & depth
            val activeBitmapIndex = Math.floorMod(count, beadBitmaps.size)
            draw3DBead(
                bitmap = beadBitmaps[activeBitmapIndex],
                center = Offset(activeX, activeY),
                radius = radius * activeScale * (1.03f + pull * 0.03f),
                alpha = 1f,
                shadowColor = cordShadow,
                glintShift = Offset(-bowX * 0.08f, -overY * 0.06f),
                isActive = true
            )

            // Top & bottom atmospheric depth fades matching current theme surface
            val vignetteHeight = h * 0.15f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(surfaceColor, surfaceColor.copy(alpha = 0f)),
                    startY = 0f,
                    endY = vignetteHeight
                ),
                size = androidx.compose.ui.geometry.Size(w, vignetteHeight)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(surfaceColor.copy(alpha = 0f), surfaceColor),
                    startY = h - vignetteHeight,
                    endY = h
                ),
                topLeft = Offset(0f, h - vignetteHeight),
                size = androidx.compose.ui.geometry.Size(w, vignetteHeight)
            )
        }
    }
}

private fun sampleCordPoint(
    t: Float,
    topX: Float,
    topY: Float,
    uCtrlX: Float,
    uCtrlY: Float,
    midX: Float,
    midY: Float,
    lCtrlX: Float,
    lCtrlY: Float,
    botY: Float
): Offset {
    return if (t <= 0.5f) {
        val u = t * 2f
        val inv = 1f - u
        Offset(
            x = inv * inv * topX + 2f * inv * u * uCtrlX + u * u * midX,
            y = inv * inv * topY + 2f * inv * u * uCtrlY + u * u * midY
        )
    } else {
        val u = (t - 0.5f) * 2f
        val inv = 1f - u
        Offset(
            x = inv * inv * midX + 2f * inv * u * lCtrlX + u * u * topX,
            y = inv * inv * midY + 2f * inv * u * lCtrlY + u * u * botY
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.draw3DBead(
    bitmap: ImageBitmap,
    center: Offset,
    radius: Float,
    alpha: Float,
    shadowColor: Color,
    glintShift: Offset,
    isActive: Boolean
) {
    // Contact / ambient drop shadow behind sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                shadowColor.copy(alpha = (if (isActive) 0.52f else 0.36f) * alpha),
                Color.Transparent
            ),
            center = Offset(center.x + radius * 0.12f, center.y + radius * 0.24f),
            radius = radius * (if (isActive) 1.28f else 1.15f)
        ),
        radius = radius * (if (isActive) 1.28f else 1.15f),
        center = Offset(center.x + radius * 0.12f, center.y + radius * 0.24f)
    )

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

    // Dynamic glossy studio specular glint moving subtly with 3D displacement
    if (isActive) {
        val glintCenter = Offset(
            center.x - radius * 0.33f + glintShift.x.coerceIn(-radius * 0.2f, radius * 0.2f),
            center.y - radius * 0.38f + glintShift.y.coerceIn(-radius * 0.18f, radius * 0.18f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.42f * alpha), Color.Transparent),
                center = glintCenter,
                radius = radius * 0.38f
            ),
            radius = radius * 0.38f,
            center = glintCenter
        )
    }
}
