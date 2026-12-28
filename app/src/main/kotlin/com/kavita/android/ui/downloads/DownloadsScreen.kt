package com.kavita.android.ui.downloads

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kavita.android.data.KavitaAppContainer
import kotlinx.coroutines.launch

@Composable
fun DownloadsTabContent(
    container: KavitaAppContainer,
    onOpenReader: (chapterId: Int, seriesId: Int, volumeId: Int, format: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val downloads by container.downloadManager.downloads.collectAsState()
    val activeProgress by container.downloadManager.activeProgress.collectAsState()
    val activeLabels by container.downloadManager.activeLabels.collectAsState()
    val storageBytes by container.downloadManager.storageBytes.collectAsState()
    val scope = rememberCoroutineScope()
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var pendingDeleteChapterId by remember { mutableStateOf<Int?>(null) }
    var pendingDeleteLabel by remember { mutableStateOf("") }

    val storageMb = remember(storageBytes) {
        storageBytes / (1024.0 * 1024.0)
    }

    if (downloads.isEmpty() && activeProgress.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Aucun téléchargement hors-ligne",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Ouvrez une série et appuyez sur l'icône de téléchargement d'un chapitre pour le lire sans Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${downloads.size} chapitre(s) hors-ligne",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = String.format("Espace utilisé : %.1f Mo", storageMb),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (downloads.isNotEmpty()) {
                        IconButton(onClick = { confirmDeleteAll = true }) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = "Tout supprimer",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        if (activeProgress.isNotEmpty()) {
            items(activeProgress.entries.toList(), key = { "dl_${it.key}" }) { (chapId, prog) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val dlLabel = activeLabels[chapId] ?: "Chapitre #$chapId"
                        Text(
                            text = "Téléchargement : $dlLabel (${(prog * 100).toInt()}%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { prog },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        items(downloads, key = { it.chapterId }) { item ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onOpenReader(item.chapterId, item.seriesId, item.volumeId, item.format)
                    },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.DownloadDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = item.seriesName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.chapterTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val formatLabel = when (item.format) {
                            3 -> "EPUB"
                            4 -> "PDF"
                            else -> "Images"
                        }
                        Text(
                            text = "$formatLabel • Page ${item.lastPageRead + 1} / ${item.totalPages}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = {
                        pendingDeleteChapterId = item.chapterId
                        pendingDeleteLabel = "${item.seriesName} — ${item.chapterTitle}"
                    }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Supprimer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Supprimer tous les téléchargements ?") },
            text = {
                Text(
                    String.format(
                        "Les %d chapitre(s) hors-ligne (%.1f Mo) seront supprimés de l'appareil.",
                        downloads.size,
                        storageMb
                    )
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text("Annuler") }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    scope.launch { container.downloadManager.deleteAll() }
                }) {
                    Text("Tout supprimer", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    val chapterToDelete = pendingDeleteChapterId
    if (chapterToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteChapterId = null },
            title = { Text("Supprimer ce chapitre ?") },
            text = { Text("« $pendingDeleteLabel » sera retiré du stockage hors-ligne.") },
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
