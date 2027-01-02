package com.kavita.android.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kavita.android.data.KavitaAppContainer
import com.kavita.android.data.model.LibraryFilterOption
import com.kavita.android.data.model.LibraryFormatFilter
import com.kavita.android.data.model.LibrarySortOption
import com.kavita.android.data.model.SeriesDto
import com.kavita.android.ui.components.SeriesPosterCard
import com.kavita.android.ui.components.rememberSizedImageRequest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    container: KavitaAppContainer,
    libraryId: Int,
    libraryName: String,
    onBack: () -> Unit,
    onOpenSeries: (Int) -> Unit
) {
    val session by container.sessionStore.sessionFlow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    var seriesList by remember { mutableStateOf<List<SeriesDto>>(emptyList()) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilterOption.ALL) }
    var selectedFormat by remember { mutableStateOf(LibraryFormatFilter.ALL) }
    var selectedSort by remember { mutableStateOf(LibrarySortOption.NAME_ASC) }
    var showSortMenu by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isListView = session?.libraryListView ?: false

    fun loadSeries() {
        scope.launch {
            isLoading = true
            errorMessage = null
            runCatching {
                container.apiClient.getSeriesByLibrary(libraryId, pageNumber = 1, pageSize = 300)
            }.onSuccess {
                seriesList = it
            }.onFailure { err ->
                errorMessage = err.message ?: "Impossible de charger la bibliothèque."
            }
            isLoading = false
        }
    }

    LaunchedEffect(libraryId) { loadSeries() }

    val filtered = remember(seriesList, filterQuery, selectedFilter, selectedFormat, selectedSort) {
        val base = seriesList.filter { s ->
            val matchesQuery = filterQuery.isBlank() || s.name.contains(filterQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                LibraryFilterOption.ALL -> true
                LibraryFilterOption.UNREAD -> s.isUnread
                LibraryFilterOption.IN_PROGRESS -> s.isInProgress
                LibraryFilterOption.COMPLETED -> s.isRead
            }
            val matchesFormat = when (selectedFormat) {
                LibraryFormatFilter.ALL -> true
                LibraryFormatFilter.COMIC_MANGA -> s.format == 0 || s.format == 1
                LibraryFormatFilter.EPUB -> s.format == 3
                LibraryFormatFilter.PDF -> s.format == 4
            }
            matchesQuery && matchesFilter && matchesFormat
        }
        when (selectedSort) {
            LibrarySortOption.NAME_ASC -> base.sortedBy { it.name.lowercase() }
            LibrarySortOption.NAME_DESC -> base.sortedByDescending { it.name.lowercase() }
            LibrarySortOption.PROGRESS_DESC -> base.sortedByDescending { it.progressPercent }
            LibrarySortOption.RECENT_DESC -> base.sortedByDescending { it.lastChapterAdded ?: it.created ?: "" }
        }
    }

    val baseUrl = session?.serverUrl.orEmpty()
    val apiKey = session?.apiKey.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(libraryName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!isLoading) {
                            Text(
                                "${filtered.size} série(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch { container.sessionStore.setLibraryListView(!isListView) }
                    }) {
                        Icon(
                            imageVector = if (isListView) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                            contentDescription = if (isListView) "Vue grille" else "Vue liste"
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Trier")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            LibrarySortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (option == selectedSort) "✓ ${option.label}" else option.label,
                                            fontWeight = if (option == selectedSort) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        selectedSort = option
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filtrer dans $libraryName...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LibraryFilterOption.entries) { option ->
                    FilterChip(
                        selected = selectedFilter == option,
                        onClick = { selectedFilter = option },
                        label = { Text(option.label) }
                    )
                }
                items(LibraryFormatFilter.entries.filter { it != LibraryFormatFilter.ALL }) { fmt ->
                    FilterChip(
                        selected = selectedFormat == fmt,
                        onClick = {
                            selectedFormat = if (selectedFormat == fmt) LibraryFormatFilter.ALL else fmt
                        },
                        label = { Text(fmt.label) }
                    )
                }
            }

            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                errorMessage != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = { loadSeries() }) { Text("Réessayer") }
                        }
                    }
                }

                filtered.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Aucune série correspondante.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                isListView -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.id }) { series ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenSeries(series.id) },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = rememberSizedImageRequest(
                                            model = container.apiClient.seriesCoverUrl(baseUrl, apiKey, series.id),
                                            widthPx = 180,
                                            heightPx = 270
                                        ),
                                        imageLoader = container.imageLoader,
                                        contentDescription = series.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 54.dp, height = 78.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = series.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${series.formatLabel} • ${series.pagesRead} / ${series.pages} pages",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (series.pages > 0) {
                                            LinearProgressIndicator(
                                                progress = { series.progressPercent },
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

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.id }) { series ->
                            SeriesPosterCard(
                                series = series,
                                coverUrl = container.apiClient.seriesCoverUrl(baseUrl, apiKey, series.id),
                                imageLoader = container.imageLoader,
                                onClick = { onOpenSeries(series.id) },
                                cardWidth = null
                            )
                        }
                    }
                }
            }
        }
    }
}
