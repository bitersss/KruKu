package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import id.kruku.app.data.model.Segment
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.theme.KruKuDimens
import kotlinx.coroutines.launch

/**
 * Proyek Baru — the full creation spec (owner redesign 2026-12-05):
 * title, topic, the brief the idea/script agents work from, ratio,
 * quality, fps, free duration, segment length 5–60s, and the §8.1
 * calculation card. The backend stores the spec on the project and
 * attaches it to agent task packages.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewProjectScreen(
    projectRepository: ProjectRepository,
    onCreated: () -> Unit
) {
    val status by projectRepository.observeSystemStatus().collectAsStateWithLifecycle(initialValue = null)
    var title by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var brief by remember { mutableStateOf("") }
    var format by remember { mutableStateOf("16:9") }
    var quality by remember { mutableStateOf("1080p") }
    var fps by remember { mutableIntStateOf(30) }
    var createFailed by remember { mutableStateOf(false) }
    var durationSec by remember { mutableIntStateOf(600) }
    var minutesText by remember { mutableStateOf("10") }
    var secondsText by remember { mutableStateOf("0") }
    var segmentSec by remember { mutableIntStateOf(10) }
    val scope = rememberCoroutineScope()

    val segmentCount = (durationSec + segmentSec - 1) / segmentSec
    val remainder = durationSec % segmentSec
    val lastSegmentSec = if (remainder == 0) segmentSec else remainder
    val activeAgents = status?.agentsActive ?: 0
    val avgPerAgent = if (activeAgents > 0) {
        (segmentCount + activeAgents - 1) / activeAgents
    } else 0
    val (canvasW, canvasH) = canvasSize(format, quality)
    // Rough planning figure: ±0.3 MB per second at 1080p, scaled by
    // the pixel count of the chosen quality.
    val mbPerSec = 0.3 * (canvasW.toDouble() * canvasH) / (1920.0 * 1080)
    val estMb = durationSec * mbPerSec

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = KruKuDimens.screenMargin, vertical = KruKuDimens.space16),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Judul proyek") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = KruKuDimens.space8)
        )
        OutlinedTextField(
            value = topic,
            onValueChange = { topic = it },
            label = { Text("Topik") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = brief,
            onValueChange = { brief = it },
            label = { Text("Brief isi") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        // FPS left, Rasio right in one row (owner feedback 2026-12-05).
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space16)
        ) {
            Column(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
            ) {
                SectionTitle("FPS")
                Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                    listOf(24, 30, 60).forEach { value ->
                        FilterChip(
                            selected = fps == value,
                            onClick = { fps = value },
                            label = { Text("$value") }
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(0.9f),
                verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
            ) {
                SectionTitle("Rasio")
                Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                    listOf("16:9", "9:16").forEach { ratio ->
                        FilterChip(
                            selected = format == ratio,
                            onClick = { format = ratio },
                            label = { Text(ratio) }
                        )
                    }
                }
            }
        }

        SectionTitle("Kualitas")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            listOf("720p" to "HD · 720p", "1080p" to "Full HD · 1080p", "2160p" to "4K · 2160p").forEach { (value, label) ->
                FilterChip(
                    selected = quality == value,
                    onClick = { quality = value },
                    label = { Text(label) }
                )
            }
        }

        SectionTitle("Durasi")
        Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            listOf(60 to "1 mnt", 300 to "5 mnt", 600 to "10 mnt", 1800 to "30 mnt").forEach { (sec, label) ->
                FilterChip(
                    selected = durationSec == sec,
                    onClick = {
                        durationSec = sec
                        minutesText = (sec / 60).toString()
                        secondsText = (sec % 60).toString()
                    },
                    label = { Text(label) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            OutlinedTextField(
                value = minutesText,
                onValueChange = {
                    minutesText = it.filter { c -> c.isDigit() }
                    durationSec = (minutesText.toIntOrNull() ?: 0) * 60 + (secondsText.toIntOrNull() ?: 0)
                },
                label = { Text("Menit") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = secondsText,
                onValueChange = {
                    secondsText = it.filter { c -> c.isDigit() }
                    durationSec = (minutesText.toIntOrNull() ?: 0) * 60 + (secondsText.toIntOrNull() ?: 0)
                },
                label = { Text("Detik") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        SectionTitle("Panjang Segmen")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            listOf(5, 10, 15, 30, 60).forEach { sec ->
                FilterChip(
                    selected = segmentSec == sec,
                    onClick = { segmentSec = sec },
                    label = { Text("$sec detik") }
                )
            }
        }

        // Calculation card (§8.1) — figures only, no prose.
        KruKuCard {
            Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                CalcRow("Durasi total", Segment.formatTime(durationSec))
                CalcRow("Rasio", format)
                CalcRow("Resolusi", "$canvasW × $canvasH · $fps fps")
                CalcRow("Jumlah segmen", "$segmentCount")
                if (remainder != 0) CalcRow("Segmen terakhir", "$lastSegmentSec detik")
                CalcRow("Agen aktif", "$activeAgents")
                CalcRow("Rata-rata per agen", "±$avgPerAgent segmen")
                CalcRow("Perkiraan R2", "±${"%.0f".format(estMb)} MB")
            }
        }

        if (createFailed) {
            Text(
                "Gagal membuat proyek — periksa koneksi backend",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        Button(
            onClick = {
                scope.launch {
                    val id = projectRepository.createProject(
                        title, topic, brief, format, quality, fps, durationSec, segmentSec
                    )
                    // Only leave this screen when the project really
                    // exists (audit fix: failure used to navigate away
                    // as if the project had been created).
                    if (id.isNotBlank()) onCreated() else createFailed = true
                }
            },
            enabled = title.isNotBlank() && durationSec > 0,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = KruKuDimens.space16)
        ) { Text("Mulai Proyek") }
    }
}

/** Canvas size for a ratio + quality pair; mirrors the backend map. */
private fun canvasSize(format: String, quality: String): Pair<Int, Int> = when (format) {
    "9:16" -> when (quality) {
        "720p" -> 720 to 1280
        "2160p" -> 2160 to 3840
        else -> 1080 to 1920
    }
    else -> when (quality) {
        "720p" -> 1280 to 720
        "2160p" -> 3840 to 2160
        else -> 1920 to 1080
    }
}

@Composable
private fun CalcRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
