package id.kruku.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import id.kruku.app.data.model.Segment
import id.kruku.app.ui.theme.KruKuDimens

/**
 * Long explanations live here — never as paragraphs on a screen (BLUEPRINT §9).
 * A bottom sheet carries: what happened, the cause, who/when, what to fix,
 * and the follow-up action button.
 */
data class InfoSheetData(
    val title: String,
    val body: String? = null,
    val rows: List<Pair<String, String>> = emptyList(),
    val actionLabel: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KruKuInfoSheet(
    data: InfoSheetData,
    onDismiss: () -> Unit,
    onAction: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KruKuDimens.screenMargin)
                .padding(bottom = KruKuDimens.space32),
            verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
        ) {
            Text(data.title, style = MaterialTheme.typography.titleLarge)
            data.body?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            data.rows.forEach { (label, value) ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.4f)
                    )
                    Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Tutup") }
                if (data.actionLabel != null && onAction != null) {
                    Button(onClick = onAction) { Text(data.actionLabel) }
                }
            }
        }
    }
}

/** Builds the sheet for a QC-rejected / failed segment — the canonical example. */
fun segmentInfoSheet(segment: Segment): InfoSheetData {
    val rows = buildList {
        add("Segmen" to "${segment.index} · ${segment.timecode}")
        segment.rendererId?.let { add("Perender" to it) }
        segment.qcBy?.let { add("Diperiksa oleh" to it) }
        segment.qcAt?.let { add("Waktu" to it) }
        segment.errorCode?.let { add("Kode" to it) }
    }
    return InfoSheetData(
        title = segment.status.label,
        body = segment.qcNote,
        rows = rows,
        actionLabel = "Render Ulang"
    )
}
