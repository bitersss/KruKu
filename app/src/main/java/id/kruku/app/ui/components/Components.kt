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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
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

/**
 * Agent avatar (BLUEPRINT §9): auto-generated initials from the agent ID,
 * ALWAYS with the role-colour ring and the status dot — the avatar never
 * replaces identity. (Uploaded / AI / preset images plug in here later.)
 */
@Composable
fun AgentAvatar(
    agent: Agent,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = KruKuDimens.avatarSize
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
            Text(initials, style = MaterialTheme.typography.labelLarge)
        }
        // Status dot: surface-coloured halo with the status colour centred.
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
