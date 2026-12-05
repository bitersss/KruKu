package id.kruku.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.cos
import kotlin.math.sin
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.viewinterop.AndroidView
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.kruku.app.data.model.Agent
import id.kruku.app.ui.theme.KruKuDimens
import id.kruku.app.ui.theme.KruKuTypography
import kotlinx.coroutines.launch

/**
 * Shared building blocks. Every screen is assembled from these so spacing,
 * radii and row heights stay uniform across the app (BLUEPRINT §9).
 */

@Composable
fun KruKuCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(KruKuDimens.cardRadius)
    // Tonal container + hairline border: cards must visibly separate from the
    // background in both themes (v0.2 cards used `surface` and melted into it).
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    )
    // MD3 outlined-card border: outlineVariant at full strength (audit v0.4.1).
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val inner = @Composable {
        Box(Modifier.padding(KruKuDimens.cardPadding)) { content() }
    }
    if (onClick != null) {
        Card(
            onClick = onClick, modifier = modifier.fillMaxWidth(),
            shape = shape, colors = colors, border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) { inner() }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = shape, colors = colors, border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) { inner() }
    }
}

/** Section heading — a label only, never an explanatory sentence (§9). */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(top = KruKuDimens.space8)
    )
}

/**
 * Status is ALWAYS colour + text together (§9). The label never wraps and
 * never shrinks — parents must give sibling text a weight instead, or this
 * chip gets squeezed into a blob (seen in Persetujuan, v0.2).
 */
@Composable
fun StatusChip(label: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = KruKuDimens.space8, vertical = KruKuDimens.space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space4)
    ) {
        Box(Modifier.size(KruKuDimens.space8).clip(CircleShape).background(color))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Clean progress bar: one rounded track, one fill. Replaces the stock M3
 * LinearProgressIndicator, whose gap + end dot reads as "broken" at the
 * widths KruKu uses (owner feedback on v0.2 screenshots).
 */
@Composable
fun KruKuProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

/**
 * Info icon with a SHORT explanation as a tooltip (BLUEPRINT §9):
 * explanations are moved behind this icon, never printed on the screen.
 * For long explanations use [KruKuInfoSheet] instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoTooltipIcon(text: String, modifier: Modifier = Modifier) {
    val tooltipState = rememberTooltipState()
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text) } },
        state = tooltipState,
        modifier = modifier
    ) {
        IconButton(
            onClick = { scope.launch { tooltipState.show() } },
            modifier = Modifier.size(KruKuDimens.touchTarget)
        ) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = "Info",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Built-in avatar presets (v0.6.5): (id, label). Drawn geometrically in
 *  the agent's role colour — no image assets, no APK weight. */
val AvatarPresets: List<Pair<String, String>> = listOf(
    "segitiga" to "Segitiga",
    "orbit" to "Orbit",
    "gelombang" to "Gelombang",
    "kisi" to "Kisi",
    "bintang" to "Bintang",
    "petir" to "Petir",
    "garis" to "Garis",
    "cincin" to "Cincin"
)

/** Geometric preset artwork, drawn inside the avatar circle. */
@Composable
fun AvatarPresetArt(presetId: String, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        when (presetId) {
            "orbit" -> {
                drawCircle(color, radius = w * 0.36f, center = Offset(cx, cy), style = Stroke(width = w * 0.07f))
                drawCircle(color.copy(alpha = 0.6f), radius = w * 0.21f, center = Offset(cx, cy), style = Stroke(width = w * 0.06f))
                drawCircle(color, radius = w * 0.085f, center = Offset(cx, cy))
            }
            "kisi" -> {
                for (i in 0..2) for (j in 0..2) {
                    drawCircle(
                        color.copy(alpha = if ((i + j) % 2 == 0) 1f else 0.5f),
                        radius = w * 0.09f,
                        center = Offset(w * (0.26f + 0.24f * i), h * (0.26f + 0.24f * j))
                    )
                }
            }
            "gelombang" -> {
                for (k in 0..2) {
                    val y0 = h * (0.32f + 0.18f * k)
                    val path = Path().apply {
                        moveTo(w * 0.10f, y0)
                        cubicTo(w * 0.35f, y0 - h * 0.17f, w * 0.65f, y0 + h * 0.17f, w * 0.90f, y0)
                    }
                    drawPath(path, color.copy(alpha = 1f - k * 0.25f), style = Stroke(width = w * 0.065f, cap = StrokeCap.Round))
                }
            }
            "bintang" -> {
                val path = Path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) w * 0.38f else w * 0.16f
                    val a = -Math.PI / 2 + i * Math.PI / 5
                    val x = cx + (r * cos(a)).toFloat()
                    val y = cy + (r * sin(a)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color)
            }
            "petir" -> {
                val path = Path().apply {
                    moveTo(w * 0.56f, h * 0.10f)
                    lineTo(w * 0.26f, h * 0.54f)
                    lineTo(w * 0.46f, h * 0.54f)
                    lineTo(w * 0.40f, h * 0.90f)
                    lineTo(w * 0.74f, h * 0.42f)
                    lineTo(w * 0.53f, h * 0.42f)
                    close()
                }
                drawPath(path, color)
            }
            "segitiga" -> {
                val path = Path().apply {
                    moveTo(w * 0.32f, h * 0.24f)
                    lineTo(w * 0.32f, h * 0.76f)
                    lineTo(w * 0.76f, h * 0.50f)
                    close()
                }
                drawPath(path, color)
            }
            "garis" -> {
                for (k in -1..3) {
                    drawLine(
                        color.copy(alpha = 0.85f),
                        start = Offset(w * 0.22f * k, h * 1.02f),
                        end = Offset(w * 0.22f * k + w * 0.5f, -h * 0.02f),
                        strokeWidth = w * 0.075f
                    )
                }
            }
            else -> { // "cincin"
                drawCircle(color, radius = w * 0.33f, center = Offset(cx, cy), style = Stroke(width = w * 0.09f))
                drawCircle(color, radius = w * 0.10f, center = Offset(cx, cy))
            }
        }
    }
}

/**
 * Uploaded-avatar image loading (v0.6.5). AgentAvatar is pure UI, so the
 * byte fetcher is registered once by MainActivity and decoded bitmaps are
 * cached here, keyed by agent + avatar reference. A re-upload invalidates
 * the agent's entries and bumps [generation] so visible avatars reload.
 */
object AvatarImageStore {
    @Volatile
    var fetcher: (suspend (String) -> ByteArray?)? = null
    val generation = MutableStateFlow(0)
    private val cache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

    fun cached(key: String): ImageBitmap? = cache[key]

    suspend fun load(key: String, agentId: String): ImageBitmap? {
        cache[key]?.let { return it }
        val bytes = fetcher?.invoke(agentId) ?: return null
        val bitmap = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
        if (bitmap != null) cache[key] = bitmap
        return bitmap
    }

    fun invalidate(agentId: String) {
        cache.keys.removeIf { it.startsWith("$agentId|") }
        generation.value += 1
    }
}

@Composable
fun rememberAvatarBitmap(agent: Agent): ImageBitmap? {
    val gen by AvatarImageStore.generation.collectAsState()
    val key = "${agent.id}|${agent.avatarRef}"
    val state = produceState<ImageBitmap?>(AvatarImageStore.cached(key), key, gen) {
        if (value == null) value = AvatarImageStore.load(key, agent.id)
    }
    return state.value
}

/**
 * Agent avatar (BLUEPRINT §9): the picture comes from the agent's avatar
 * source — uploaded image, built-in preset, or auto-generated initials
 * from the agent ID — ALWAYS with the role-colour ring and the status
 * dot: the avatar never replaces identity.
 */
@Composable
fun AgentAvatar(
    agent: Agent,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = KruKuDimens.avatarSize,
    // The profile page hides the dot: a status badge already states it
    // there (owner decision 2026-12-05). Lists keep the dot.
    showStatusDot: Boolean = true
) {
    val parts = agent.id.split("-")
    val initials = if (parts.size == 2) {
        "${parts[0].first()}${parts[1].trimStart('0').ifEmpty { "0" }}"
    } else agent.id.take(2)
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(KruKuDimens.avatarRingWidth, agent.role.color, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when (agent.avatarKind) {
                "upload" -> {
                    val bitmap = rememberAvatarBitmap(agent)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(size).clip(CircleShape)
                        )
                    } else {
                        Text(initials, style = MaterialTheme.typography.labelLarge)
                    }
                }
                "preset" -> AvatarPresetArt(
                    presetId = agent.avatarRef,
                    color = agent.role.color,
                    modifier = Modifier.size(size * 0.78f)
                )
                else -> Text(initials, style = MaterialTheme.typography.labelLarge)
            }
        }
        // Status dot: surface-coloured halo with the status colour centred.
        if (showStatusDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.32f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(size * 0.2f)
                        .clip(CircleShape)
                        .background(agent.status.color)
                )
            }
        }
    }
}

/** Big figure + short label, e.g. "37/100 · Agen aktif". */
@Composable
fun StatBlock(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = KruKuTypography.stat)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Streaming video player (platform VideoView) for segment previews and
 * final results. The URL is a short-lived signed stream URL minted by
 * the backend, so no auth headers are needed here.
 *
 * Lifecycle (v0.6.4 — fix for the project → Home freeze reported after
 * v0.6.3): a VideoView never releases its MediaPlayer on its own. The
 * previous version created the view in AndroidView.factory with no
 * onRelease and no lifecycle handling, so leaving Detail Segmen / Hasil
 * Akhir left the player decoding while navigation popped back to
 * Beranda, and the surface teardown could block the main thread
 * mid-navigation — exactly the reported "stuck". Now the view is owned
 * here: paused when the app goes to background, and stopPlayback()
 * in onRelease, which runs precisely when the view leaves composition.
 */
@Composable
fun VideoPlayer(url: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // Created once per screen; the view (and its MediaPlayer) is owned
    // here so disposal is explicit — see the note above.
    val videoView = remember {
        VideoView(context).apply {
            val controller = MediaController(context)
            controller.setAnchorView(this)
            setMediaController(controller)
            setVideoURI(Uri.parse(url))
            setOnErrorListener { _, _, _ -> true }
        }
    }
    // Pause when the app goes to background (Home button, lock, call);
    // a player left running would keep its audio going behind the app.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) videoView.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    AndroidView(
        factory = { videoView },
        onRelease = { it.stopPlayback() },
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
    )
}
