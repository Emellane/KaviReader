package com.kavita.android.ui.series

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.kavita.android.data.KavitaAppContainer
import com.kavita.android.data.SeriesDetailSnapshot
import com.kavita.android.data.model.ChapterDto
import com.kavita.android.data.model.SeriesDto
import com.kavita.android.data.model.SeriesMetadataDto
import com.kavita.android.data.model.VolumeDto
import com.kavita.android.ui.components.rememberSizedImageRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SeriesDetailScreen(
    container: KavitaAppContainer,
    seriesId: Int,
    onBack: () -> Unit,
    onOpenReader: (chapterId: Int, seriesId: Int, volumeId: Int, format: Int) -> Unit
) {
    val session by container.sessionStore.sessionFlow.collectAsState(initial = null)
    val downloadedList by container.downloadManager.downloads.collectAsState()
    val activeDownloads by container.downloadManager.activeProgress.collectAsState()
    val scope = rememberCoroutineScope()

    var series by remember { mutableStateOf<SeriesDto?>(null) }
    var metadata by remember { mutableStateOf<SeriesMetadataDto?>(null) }
    var volumes by remember { mutableStateOf<List<VolumeDto>>(emptyList()) }
    var continueChapter by remember { mutableStateOf<ChapterDto?>(null) }
    var isWantToRead by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingDeleteChapterId by remember { mutableStateOf<Int?>(null) }
    var pendingDeleteChapterTitle by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    val downloadedIds = remember(downloadedList) { downloadedList.map { it.chapterId }.toSet() }

    fun applySnapshot(snapshot: SeriesDetailSnapshot) {
        series = snapshot.series
        metadata = snapshot.metadata
        volumes = snapshot.volumes
        continueChapter = snapshot.continueChapter
        isWantToRead = snapshot.isWantToRead
    }

    fun loadDetails(silent: Boolean = false, forceRefresh: Boolean = false) {
        val cached = container.getSeriesDetailCache(seriesId)
        if (!forceRefresh && cached != null && cached.isFresh()) {
            applySnapshot(cached)
            isLoading = false
            return
        }
        val requestGeneration = container.currentSessionGeneration()
        scope.launch {
            if (!silent) isLoading = true
            errorMessage = null
            runCatching {
                coroutineScope {
                    val seriesDeferred = async { container.apiClient.getSeriesDetail(seriesId) }
                    val metaDeferred = async { runCatching { container.apiClient.getSeriesMetadata(seriesId) }.getOrNull() }
                    val volumesDeferred = async { container.apiClient.getVolumes(seriesId) }
                    val continueDeferred = async { container.apiClient.getContinuePoint(seriesId) }
                    val wtrDeferred = async { container.apiClient.isSeriesWantToRead(seriesId) }

                    val snapshot = SeriesDetailSnapshot(
                        series = seriesDeferred.await(),
                        metadata = metaDeferred.await(),
                        volumes = volumesDeferred.await(),
                        continueChapter = continueDeferred.await(),
                        isWantToRead = wtrDeferred.await(),
                        fetchedAtMs = System.currentTimeMillis()
                    )
                    if (container.storeSeriesDetailCache(seriesId, snapshot, requestGeneration)) {
                        applySnapshot(snapshot)
                    }
                }
            }.onFailure { err ->
                if (!silent && container.currentSessionGeneration() == requestGeneration) {
                    errorMessage = err.message ?: "Impossible de charger la série."
                }
            }
            if (container.currentSessionGeneration() == requestGeneration) {
                isLoading = false
            }
        }
    }

    LaunchedEffect(seriesId) { loadDetails(silent = false, forceRefresh = false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!isLoading) {
            loadDetails(silent = true, forceRefresh = false)
        }
    }

    val baseUrl = session?.serverUrl.orEmpty()
    val apiKey = session?.apiKey.orEmpty()
    val isFullyRead = (series?.pages ?: 0) > 0 && (series?.pagesRead ?: 0) >= (series?.pages ?: 0)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = series?.name ?: "Détails",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    val activeSeries = series
                    if (activeSeries != null) {
                        val allChapters = remember(volumes) { volumes.flatMap { it.chapters } }
                        val hasUndownloaded = allChapters.any { it.id !in downloadedIds }
                        if (allChapters.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    container.downloadManager.downloadSeriesChapters(
                                        chapters = allChapters,
                                        seriesName = activeSeries.name,
                                        format = activeSeries.format
                                    )
                                },
                                enabled = hasUndownloaded
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DownloadForOffline,
                                    contentDescription = "Télécharger toute la série",
                                    tint = if (hasUndownloaded) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(onClick = {
                            scope.launch {
                                runCatching {
                                    if (isWantToRead) {
                                        container.apiClient.removeWantToRead(seriesId)
                                        isWantToRead = false
                                    } else {
                                        container.apiClient.addWantToRead(seriesId)
                                        isWantToRead = true
                                    }
                                    container.invalidateDashboardCache()
                                    container.invalidateSeriesDetailCache(seriesId)
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "Impossible de modifier « À lire ».")
                                }
                            }
                        }) {
                            Icon(
                                imageVector = if (isWantToRead) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                contentDescription = if (isWantToRead) "Retirer de À lire" else "Ajouter à À lire",
                                tint = if (isWantToRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = {
                            scope.launch {
                                runCatching {
                                    if (isFullyRead) {
                                        container.apiClient.markSeriesUnread(seriesId)
                                    } else {
                                        container.apiClient.markSeriesRead(seriesId)
                                    }
                                    container.invalidateDashboardCache()
                                    container.invalidateSeriesDetailCache(seriesId)
                                    loadDetails(silent = true, forceRefresh = true)
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "Impossible de mettre à jour le statut de lecture.")
                                }
                            }
                        }) {
                            Icon(
                                imageVector = if (isFullyRead) Icons.Filled.RemoveDone else Icons.Filled.DoneAll,
                                contentDescription = if (isFullyRead) "Marquer comme non lu" else "Marquer comme lu"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentSeries = series
        val currentError = errorMessage
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            }

            currentError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(currentError, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(onClick = { loadDetails(silent = false, forceRefresh = true) }) { Text("Réessayer") }
                    }
                }
            }

            currentSeries != null -> {
                val coverUrl = container.apiClient.seriesCoverUrl(baseUrl, apiKey, currentSeries.id)
                val firstChapter = continueChapter ?: volumes.firstOrNull()?.chapters?.firstOrNull()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Hero Banner with blurred backdrop
                    item {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = rememberSizedImageRequest(coverUrl, widthPx = 240, heightPx = 360),
                                imageLoader = container.imageLoader,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .blur(20.dp)
                                    .alpha(0.28f)
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.background
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                AsyncImage(
                                    model = rememberSizedImageRequest(coverUrl, widthPx = 360, heightPx = 540),
                                    imageLoader = container.imageLoader,
                                    contentDescription = currentSeries.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(124.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = currentSeries.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = currentSeries.formatLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        val status = metadata?.statusLabel.orEmpty()
                                        if (status.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = status,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (currentSeries.pages > 0) {
                                        val pct = (currentSeries.progressPercent * 100).toInt()
                                        Text(
                                            text = "${currentSeries.pagesRead} / ${currentSeries.pages} pages ($pct%)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        LinearProgressIndicator(
                                            progress = { currentSeries.progressPercent },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                        )
                                    }

                                    if (firstChapter != null) {
                                        Button(
                                            onClick = {
                                                onOpenReader(
                                                    firstChapter.id,
                                                    currentSeries.id,
                                                    firstChapter.volumeId,
                                                    currentSeries.format
                                                )
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (currentSeries.pagesRead > 0) "Continuer" else "Lire",
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Summary & genres
                    val summary = metadata?.summary?.trim().orEmpty()
                    val genres = metadata?.genres.orEmpty()
                    if (summary.isNotBlank() || genres.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (summary.isNotBlank()) {
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (genres.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        genres.take(8).forEach { genre ->
                                            AssistChip(
                                                onClick = {},
                                                label = { Text(genre.display, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Volumes and Chapters
                    volumes.forEach { volume ->
                        if (volumes.size > 1 && volume.name.isNotBlank() && volume.name != "-100000") {
                            item(key = "vol_${volume.id}") {
                                Text(
                                    text = "Volume ${volume.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                            }
                        }

                        items(volume.chapters, key = { "chap_${it.id}" }) { chapter ->
                            val isDownloaded = chapter.id in downloadedIds
                            val dlProgress = activeDownloads[chapter.id]

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clickable {
                                        onOpenReader(
                                            chapter.id,
                                            currentSeries.id,
                                            volume.id,
                                            currentSeries.format
                                        )
                                    },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = chapter.displayTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${chapter.pagesRead} / ${chapter.pages} pages",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (chapter.pages > 0 && chapter.pagesRead >= chapter.pages) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = "Lu",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            if (dlProgress != null) {
                                                CircularProgressIndicator(
                                                    progress = { dlProgress },
                                                    modifier = Modifier
                                                        .padding(start = 10.dp)
                                                        .size(24.dp),
                                                    strokeWidth = 2.5.dp
                                                )
                                            } else {
                                                IconButton(
                                                    onClick = {
                                                        if (isDownloaded) {
                                                            pendingDeleteChapterId = chapter.id
                                                            pendingDeleteChapterTitle = chapter.displayTitle
                                                        } else {
                                                            container.downloadManager.downloadChapter(
                                                                chapterId = chapter.id,
                                                                fallbackSeriesName = currentSeries.name,
                                                                fallbackChapterTitle = chapter.displayTitle,
                                                                fallbackFormat = currentSeries.format
                                                            )
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                                                        contentDescription = if (isDownloaded) "Supprimer hors-ligne" else "Télécharger hors-ligne",
                                                        tint = if (isDownloaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (chapter.pagesRead > 0 && chapter.pages > 0) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { chapter.progressPercent },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val chapterToDelete = pendingDeleteChapterId
    if (chapterToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteChapterId = null },
            title = { Text("Supprimer ce chapitre ?") },
            text = { Text("« $pendingDeleteChapterTitle » sera retiré du stockage hors-ligne.") },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChapterId = null }) { Text("Annuler") }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteChapterId = null
                    scope.launch { container.downloadManager.deleteChapter(chapterToDelete) }
                }) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}
