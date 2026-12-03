package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.ui.components.VideoPlayer
import id.kruku.app.ui.theme.KruKuDimens

/**
 * Final-result player: streams the assembled video through a short-lived
 * signed URL minted by the backend (R2 is never exposed directly).
 */
@Composable
fun WatchScreen(
    projectRepository: ProjectRepository,
    projectId: String
) {
    val projects by projectRepository.observeProjects()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val project = projects.firstOrNull { it.id == projectId }
    var url by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(projectId) {
        url = projectRepository.finalStreamUrl(projectId)
        loaded = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = KruKuDimens.screenMargin,
                vertical = KruKuDimens.space16
            ),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
    ) {
        if (project != null) {
            Text(project.title, style = MaterialTheme.typography.titleMedium)
        }
        when {
            url != null -> VideoPlayer(url!!)
            loaded -> Text(
                "Berkas final belum tersedia",
                style = MaterialTheme.typography.bodyMedium
            )
            else -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
        }
    }
}
