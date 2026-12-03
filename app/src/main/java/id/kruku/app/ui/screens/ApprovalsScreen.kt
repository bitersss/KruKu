package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import id.kruku.app.data.repository.ApprovalRepository
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens
import id.kruku.app.ui.theme.StatusOwner
import kotlinx.coroutines.launch

/**
 * Pusat Persetujuan (BLUEPRINT §7G): every decision waiting on the owner,
 * in one place. Approvals inside a Muse account itself are still given by
 * the owner in that account — this screen collects and routes them.
 */
@Composable
fun ApprovalsScreen(approvalRepository: ApprovalRepository) {
    val approvals by approvalRepository.observeApprovals().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = KruKuDimens.screenMargin),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = KruKuDimens.space16),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        if (approvals.isEmpty()) {
            item { Text("Tidak ada yang menunggu", style = MaterialTheme.typography.titleMedium) }
        }
        items(approvals, key = { it.id }) { approval ->
            KruKuCard {
                Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                    ) {
                        Text(
                            approval.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        StatusChip("Menunggu Kamu", StatusOwner)
                    }
                    Text(
                        "${approval.source} · ${approval.time}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                        Button(onClick = {
                            scope.launch {
                                if (!approvalRepository.decide(approval.id, approved = true)) {
                                    snackbar.showSnackbar("Gagal — periksa koneksi backend")
                                }
                            }
                        }) { Text("Setujui") }
                        OutlinedButton(onClick = {
                            scope.launch {
                                if (!approvalRepository.decide(approval.id, approved = false)) {
                                    snackbar.showSnackbar("Gagal — periksa koneksi backend")
                                }
                            }
                        }) { Text("Tolak") }
                    }
                }
            }
        }
    }
        androidx.compose.material3.SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
        )
    }
}
