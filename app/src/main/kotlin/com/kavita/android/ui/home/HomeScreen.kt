package com.kavita.android.ui.home

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.kavita.android.R
import com.kavita.android.data.DashboardSnapshot
import com.kavita.android.data.KavitaAppContainer
import com.kavita.android.data.model.BookmarkDto
import com.kavita.android.data.model.CollectionDto
import com.kavita.android.data.model.LibraryDto
import com.kavita.android.data.model.ReadingListDto
import com.kavita.android.data.model.SearchSeriesDto
import com.kavita.android.data.model.SeriesDto
import com.kavita.android.ui.components.SeriesPosterCard
import com.kavita.android.ui.components.rememberSizedImageRequest
import com.kavita.android.ui.downloads.DownloadsTabContent
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    container: KavitaAppContainer,
    onOpenLibrary: (LibraryDto) -> Unit,
    onOpenCollection: (CollectionDto) -> Unit,
    onOpenReadingList: (ReadingListDto) -> Unit,
    onOpenSeries: (Int) -> Unit,
    onOpenReader: (chapterId: Int, seriesId: Int, volumeId: Int, format: Int) -> Unit,
    onOpenSettings: () -> Unit
) {
    val session by container.sessionStore.sessionFlow.collectAsState(initial = null)
    val downloads by container.downloadManager.downloads.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Accueil, 1=Bibliothèques, 2=Collections, 3=Hors-ligne
    var libraries by remember { mutableStateOf<List<LibraryDto>>(emptyList()) }
    var onDeck by remember { mutableStateOf<List<SeriesDto>>(emptyList()) }
    var recentlyAdded by remember { mutableStateOf<List<SeriesDto>>(emptyList()) }
    var wantToRead by remember { mutableStateOf<List<SeriesDto>>(emptyList()) }
    var allSeries by remember { mutableStateOf<List<SeriesDto>>(emptyList()) }
    var collections by remember { mutableStateOf<List<CollectionDto>>(emptyList()) }
    var readingLists by remember { mutableStateOf<List<ReadingListDto>>(emptyList()) }
    var bookmarks by remember { mutableStateOf<List<BookmarkDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SearchSeriesDto>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(searchActive) {
        if (searchActive) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    fun applySnapshot(snapshot: DashboardSnapshot) {
        libraries = snapshot.libraries
        onDeck = snapshot.onDeck
        recentlyAdded = snapshot.recentlyAdded
        wantToRead = snapshot.wantToRead
        allSeries = snapshot.allSeries
        collections = snapshot.collections
        readingLists = snapshot.readingLists
        bookmarks = snapshot.bookmarks
    }

    fun loadDashboard(silent: Boolean = false, forceRefresh: Boolean = false) {
        val cached = container.dashboardCache
        if (!forceRefresh && cached != null && cached.isFresh()) {
            applySnapshot(cached)
            isLoading = false
            isRefreshing = false
            return
        }
        val requestGeneration = container.currentSessionGeneration()
        scope.launch {
            if (!silent) isLoading = true else isRefreshing = true
            errorMessage = null
            runCatching {
                // Flush pending offline progress BEFORE fetching dashboard so Kavita returns up-to-date state
                runCatching { container.downloadManager.syncPendingProgress() }
                coroutineScope {
                    val libsDeferred = async { container.apiClient.getLibraries() }
                    val onDeckDeferred = async { runCatching { container.apiClient.getOnDeck() }.getOrDefault(emptyList()) }
                    val recentDeferred = async { runCatching { container.apiClient.getRecentlyAdded() }.getOrDefault(emptyList()) }
                    val wtrDeferred = async { container.apiClient.getWantToRead() }
                    val allDeferred = async { container.apiClient.getAllSeries(pageSize = 300) }
                    val colDeferred = async { container.apiClient.getCollections() }
                    val rlDeferred = async { container.apiClient.getReadingLists() }
                    val bmDeferred = async { container.apiClient.getAllBookmarks() }

                    val snapshot = DashboardSnapshot(
                        libraries = libsDeferred.await(),
                        onDeck = onDeckDeferred.await(),
                        recentlyAdded = recentDeferred.await(),
                        wantToRead = wtrDeferred.await(),
                        allSeries = allDeferred.await(),
                        collections = colDeferred.await(),
                        readingLists = rlDeferred.await(),
                        bookmarks = bmDeferred.await(),
                        fetchedAtMs = System.currentTimeMillis()
                    )
                    if (container.storeDashboardCache(snapshot, requestGeneration)) {
                        applySnapshot(snapshot)
                    }
                }
            }.onFailure { err ->
                if (container.currentSessionGeneration() == requestGeneration) {
                    errorMessage = err.message ?: "Serveur Kavita injoignable. Utilisez l'onglet Hors-ligne pour vos téléchargements."
                }
            }
            if (container.currentSessionGeneration() == requestGeneration) {
                isLoading = false
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadDashboard(silent = false, forceRefresh = false)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!isLoading) {
            loadDashboard(silent = true, forceRefresh = false)
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.trim().length < 2) {
            searchResults = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        isSearching = true
        searchResults = runCatching {
            container.apiClient.search(searchQuery.trim()).series
        }.getOrDefault(emptyList())
        isSearching = false
    }

    val baseUrl = session?.serverUrl.orEmpty()
    val apiKey = session?.apiKey.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searchActive) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Rechercher une série...") },
                            singleLine = true,
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = {
                                        searchQuery = ""
                                        searchResults = emptyList()
                                    }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Effacer la recherche")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.kavita_logo),
                                contentDescription = "KaviReader",
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = when (selectedTab) {
                                    0 -> "KaviReader"
                                    1 -> "Bibliothèques"
                                    2 -> "Collections & Listes"
                                    else -> "Hors-ligne"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                actions = {
                    if (searchActive) {
                        IconButton(onClick = {
                            searchActive = false
                            searchQuery = ""
                            searchResults = emptyList()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer la recherche")
                        }
                    } else {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "Rechercher")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Paramètres")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Filled.Home, contentDescription = "Accueil") },
                    label = { Text("Accueil") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = "Bibliothèques") },
                    label = { Text("Bibliothèques", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Filled.CollectionsBookmark, contentDescription = "Collections") },
                    label = { Text("Collections", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Filled.DownloadForOffline, contentDescription = "Hors-ligne") },
                    label = { Text("Hors-ligne") }
                )
            }
        }
    ) { innerPadding ->
        // Offline tab works even without server connectivity
        if (selectedTab == 3 && !searchActive) {
            DownloadsTabContent(
                container = container,
                onOpenReader = onOpenReader,
                modifier = Modifier.padding(innerPadding)
            )
            return@Scaffold
        }

        if (searchActive && searchQuery.trim().length < 2) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tapez au moins 2 caractères pour rechercher.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            return@Scaffold
        }

        if (searchActive && searchQuery.trim().length >= 2) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isSearching) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else if (searchResults.isEmpty()) {
                    Text(
                        text = "Aucun résultat pour « $searchQuery »",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(searchResults, key = { it.seriesId }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenSeries(item.seriesId) },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = rememberSizedImageRequest(
                                            model = container.apiClient.seriesCoverUrl(baseUrl, apiKey, item.seriesId),
                                            widthPx = 180,
                                            heightPx = 270
                                        ),
                                        imageLoader = container.imageLoader,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 48.dp, height = 68.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.libraryName.isNotBlank()) {
                                            Text(
                                                text = item.libraryName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return@Scaffold
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { loadDashboard(silent = false, forceRefresh = true) }) {
                            Text("Réessayer")
                        }
                        OutlinedButton(onClick = { selectedTab = 3 }) {
                            Text("Mode Hors-ligne")
                        }
                    }
                }
            }
        } else {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { loadDashboard(silent = true, forceRefresh = true) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    1 -> {
                        if (libraries.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Aucune bibliothèque trouvée sur ce serveur.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(onClick = { loadDashboard(silent = false, forceRefresh = true) }) {
                                        Text("Actualiser")
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(libraries, key = { it.id }) { library ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenLibrary(library) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(18.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Text(
                                                text = library.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.ChevronRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (wantToRead.isNotEmpty()) {
                                item { SeriesCarouselSection("À lire (${wantToRead.size})", wantToRead, baseUrl, apiKey, container, onOpenSeries) }
                            }

                            if (collections.isNotEmpty()) {
                                item { SectionHeader("Collections") }
                                items(collections, key = { "col_${it.id}" }) { col ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .clickable { onOpenCollection(col) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.CollectionsBookmark,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(col.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                if (col.itemCount > 0) {
                                                    Text(
                                                        "${col.itemCount} série(s)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Icon(Icons.Filled.ChevronRight, contentDescription = null)
                                        }
                                    }
                                }
                            }

                            if (readingLists.isNotEmpty()) {
                                item { SectionHeader("Listes de lecture") }
                                items(readingLists, key = { "rl_${it.id}" }) { rl ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .clickable { onOpenReadingList(rl) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.PlaylistPlay,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Text(
                                                rl.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(Icons.Filled.ChevronRight, contentDescription = null)
                                        }
                                    }
                                }
                            }

                            if (bookmarks.isNotEmpty()) {
                                item { SectionHeader("Marque-pages (${bookmarks.size})") }
                                items(bookmarks, key = { "bm_${it.id}_${it.chapterId}_${it.page}" }) { bm ->
                                    val seriesTitle = bm.seriesName
                                        ?: allSeries.firstOrNull { it.id == bm.seriesId }?.name
                                        ?: "Série #${bm.seriesId}"
                                    val seriesFmt = allSeries.firstOrNull { it.id == bm.seriesId }?.format ?: 1
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .clickable {
                                                onOpenReader(bm.chapterId, bm.seriesId, bm.volumeId, seriesFmt)
                                            },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.Bookmark,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = seriesTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Page ${bm.page + 1}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Icon(Icons.Filled.ChevronRight, contentDescription = null)
                                        }
                                    }
                                }
                            }

                            if (wantToRead.isEmpty() && collections.isEmpty() && readingLists.isEmpty() && bookmarks.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Ajoutez des séries en « À lire » ou créez des collections dans Kavita pour les retrouver ici.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val totalPagesRead = remember(allSeries) { allSeries.sumOf { it.pagesRead } }
                        val completedCount = remember(allSeries) { allSeries.count { it.isRead } }
                        val randomPool = remember(allSeries, wantToRead, recentlyAdded) {
                            (wantToRead + allSeries.filter { !it.isRead } + recentlyAdded).distinctBy { it.id }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            // Reading Stats + Random Surprise card
                            if (allSeries.isNotEmpty() || downloads.isNotEmpty()) {
                                item {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                StatPill(value = "${allSeries.size}", label = "Séries")
                                                StatPill(value = "$totalPagesRead", label = "Pages lues")
                                                StatPill(value = "$completedCount", label = "Terminées")
                                                StatPill(value = "${downloads.size}", label = "Hors-ligne")
                                            }
                                            if (randomPool.isNotEmpty()) {
                                                Button(
                                                    onClick = {
                                                        val pick = randomPool.random()
                                                        onOpenSeries(pick.id)
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("Lecture aléatoire (Surprise)", fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (libraries.isNotEmpty()) {
                                item {
                                    SectionHeader("Bibliothèques")
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(libraries, key = { it.id }) { library ->
                                            Card(
                                                modifier = Modifier.clickable { onOpenLibrary(library) },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Text(
                                                        text = library.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (onDeck.isNotEmpty()) {
                                item { SeriesCarouselSection("En cours de lecture", onDeck, baseUrl, apiKey, container, onOpenSeries) }
                            }

                            if (wantToRead.isNotEmpty()) {
                                item { SeriesCarouselSection("À lire", wantToRead, baseUrl, apiKey, container, onOpenSeries) }
                            }

                            if (recentlyAdded.isNotEmpty()) {
                                item { SeriesCarouselSection("Récemment ajoutés", recentlyAdded, baseUrl, apiKey, container, onOpenSeries) }
                            }

                            if (libraries.isEmpty() && onDeck.isEmpty() && wantToRead.isEmpty() && recentlyAdded.isEmpty() && allSeries.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = "Aucun contenu à afficher pour le moment. Vérifiez vos bibliothèques sur le serveur Kavita.",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            OutlinedButton(onClick = { loadDashboard(silent = false, forceRefresh = true) }) {
                                                Text("Actualiser")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SeriesCarouselSection(
    title: String,
    seriesList: List<SeriesDto>,
    baseUrl: String,
    apiKey: String,
    container: KavitaAppContainer,
    onOpenSeries: (Int) -> Unit
) {
    SectionHeader(title)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(seriesList, key = { it.id }) { series ->
            SeriesPosterCard(
                series = series,
                coverUrl = container.apiClient.seriesCoverUrl(baseUrl, apiKey, series.id),
                imageLoader = container.imageLoader,
                onClick = { onOpenSeries(series.id) }
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}
