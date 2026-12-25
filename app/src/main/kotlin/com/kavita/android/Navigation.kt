package com.kavita.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.kavita.android.data.KavitaAppContainer
import com.kavita.android.ui.collections.CollectionDetailScreen
import com.kavita.android.ui.collections.ReadingListDetailScreen
import com.kavita.android.ui.home.HomeScreen
import com.kavita.android.ui.library.LibraryScreen
import com.kavita.android.ui.login.LoginScreen
import com.kavita.android.ui.reader.ReaderScreen
import com.kavita.android.ui.series.SeriesDetailScreen
import com.kavita.android.ui.settings.SettingsScreen

@Composable
fun KavitaNavigation(container: KavitaAppContainer) {
    val session by container.sessionStore.sessionFlow.collectAsState(initial = null)
    val currentSession = session

    if (currentSession == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val startKey: NavKey = if (currentSession.isLoggedIn) HomeRoute else LoginRoute
    val backStack = rememberNavBackStack(startKey)
    val goBack: () -> Unit = { backStack.removeLastOrNull() }
    val openSeries: (Int) -> Unit = { seriesId ->
        backStack.add(SeriesDetailRoute(seriesId = seriesId))
    }
    val openReader: (Int, Int, Int, Int) -> Unit = { chapterId, seriesId, volumeId, format ->
        backStack.add(
            ReaderRoute(
                chapterId = chapterId,
                seriesId = seriesId,
                volumeId = volumeId,
                format = format
            )
        )
    }

    NavDisplay(
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                goBack()
            }
        },
        entryProvider = entryProvider {
            entry<LoginRoute> {
                LoginScreen(
                    container = container,
                    onLoginSuccess = {
                        backStack.clear()
                        backStack.add(HomeRoute)
                    }
                )
            }

            entry<HomeRoute> {
                HomeScreen(
                    container = container,
                    onOpenLibrary = { lib ->
                        backStack.add(LibraryRoute(libraryId = lib.id, libraryName = lib.name))
                    },
                    onOpenCollection = { col ->
                        backStack.add(CollectionDetailRoute(collectionId = col.id, title = col.title))
                    },
                    onOpenReadingList = { rl ->
                        backStack.add(ReadingListDetailRoute(readingListId = rl.id, title = rl.title))
                    },
                    onOpenSeries = openSeries,
                    onOpenReader = openReader,
                    onOpenSettings = {
                        backStack.add(SettingsRoute)
                    }
                )
            }

            entry<LibraryRoute> { route ->
                LibraryScreen(
                    container = container,
                    libraryId = route.libraryId,
                    libraryName = route.libraryName,
                    onBack = goBack,
                    onOpenSeries = openSeries
                )
            }

            entry<CollectionDetailRoute> { route ->
                CollectionDetailScreen(
                    container = container,
                    collectionId = route.collectionId,
                    title = route.title,
                    onBack = goBack,
                    onOpenSeries = openSeries
                )
            }

            entry<ReadingListDetailRoute> { route ->
                ReadingListDetailScreen(
                    container = container,
                    readingListId = route.readingListId,
                    title = route.title,
                    onBack = goBack,
                    onOpenReader = openReader
                )
            }

            entry<SeriesDetailRoute> { route ->
                SeriesDetailScreen(
                    container = container,
                    seriesId = route.seriesId,
                    onBack = goBack,
                    onOpenReader = openReader
                )
            }

            entry<ReaderRoute> { route ->
                ReaderScreen(
                    container = container,
                    chapterId = route.chapterId,
                    seriesId = route.seriesId,
                    volumeId = route.volumeId,
                    format = route.format,
                    onBack = goBack
                )
            }

            entry<SettingsRoute> {
                SettingsScreen(
                    container = container,
                    onBack = goBack,
                    onLoggedOut = {
                        backStack.clear()
                        backStack.add(LoginRoute)
                    }
                )
            }
        }
    )
}
