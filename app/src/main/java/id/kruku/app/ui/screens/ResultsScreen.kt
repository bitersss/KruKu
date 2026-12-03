package id.kruku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.kruku.app.data.model.Segment
import id.kruku.app.data.repository.ApprovalRepository
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.theme.KruKuDimens

/** Hasil (BLUEPRINT §7A/§9): finished videos, newest first. */
@Composable
fun ResultsScreen(
    approvalRepository: ApprovalRepository,
    onWatch: (projectId: String) -> Unit
) {
    val results by approvalRepository.observeResults().collectAsStateWithLifecycle(initialValue = emptyList())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = KruKuDimens.screenMargin),
        contentPadding = PaddingValues(vertical = KruKuDimens.space16),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        if (results.isEmpty()) {
            item { Text("Belum ada hasil", style = MaterialTheme.typography.titleMedium) }
        }
        items(results, key = { it.id }) { result ->
            KruKuCard(onClick = { onWatch(result.id) }) {
                Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Putar",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        // Duration badge on the thumbnail, like modern video apps.
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(KruKuDimens.space8)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f))
                                .padding(horizontal = KruKuDimens.space8, vertical = 2.dp)
                        ) {
                            Text(
                                Segment.formatTime(result.durationSec),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(result.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            result.finishedAt,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
