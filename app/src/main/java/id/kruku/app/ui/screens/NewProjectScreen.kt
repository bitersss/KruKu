package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
 * Proyek Baru with the §8.1 calculation card: free duration, segment length
 * 5/10/15s, derived segment count, shorter final segment when the duration
 * does not divide evenly, average load per active agent, R2 estimate.
 */
@Composable
fun NewProjectScreen(
    projectRepository: ProjectRepository,
    onCreated: () -> Unit
) {
    val status by projectRepository.observeSystemStatus().collectAsStateWithLifecycle(initialValue = null)
    var title by remember { mutableStateOf("") }
    var createFailed by remember { mutableStateOf(false) }
    var durationSec by remember { mutableIntStateOf(600) }
    var segmentSec by remember { mutableIntStateOf(10) }
    val scope = rememberCoroutineScope()

    val segmentCount = (durationSec + segmentSec - 1) / segmentSec
    val remainder = durationSec % segmentSec
    val lastSegmentSec = if (remainder == 0) segmentSec else remainder
    val activeAgents = status?.agentsActive ?: 0
    val avgPerAgent = if (activeAgents > 0) {
        (segmentCount + activeAgents - 1) / activeAgents
    } else 0
    val estMb = durationSec * 0.3 // rough planning figure: ±0.3 MB per second of segment video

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

        SectionTitle("Durasi")
        Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            listOf(60 to "1 mnt", 300 to "5 mnt", 600 to "10 mnt", 1800 to "30 mnt").forEach { (sec, label) ->
                FilterChip(
                    selected = durationSec == sec,
                    onClick = { durationSec = sec },
                    label = { Text(label) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            var minutesText by remember { mutableStateOf("10") }
            var secondsText by remember { mutableStateOf("0") }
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
        Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            listOf(5, 10, 15).forEach { sec ->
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
                    val id = projectRepository.createProject(title, durationSec, segmentSec)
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
