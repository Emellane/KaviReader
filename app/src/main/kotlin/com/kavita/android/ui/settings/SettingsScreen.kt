package com.kavita.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kavita.android.data.KavitaAppContainer
import com.kavita.android.data.local.SessionState
import com.kavita.android.data.model.AppThemeMode
import com.kavita.android.data.model.EpubTheme
import com.kavita.android.data.model.ReaderMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: KavitaAppContainer,
    onBack: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val session by container.sessionStore.sessionFlow.collectAsState(initial = SessionState())
    val scope = rememberCoroutineScope()

    var localUrlInput by remember { mutableStateOf("") }
    var remoteUrlInput by remember { mutableStateOf("") }
    var savedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(session.serverUrl, session.remoteServerUrl) {
        if (localUrlInput.isBlank() && session.serverUrl.isNotBlank()) localUrlInput = session.serverUrl
        if (remoteUrlInput.isBlank() && session.remoteServerUrl.isNotBlank()) remoteUrlInput = session.remoteServerUrl
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paramètres", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Dual URL Server card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Serveur Kavita (Local + Distant)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Utilisateur : ${session.username.ifBlank { "-" }} • v${session.kavitaVersion.ifBlank { "?" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (container.apiClient.activeBaseUrl.isNotBlank()) {
                        Text(
                            "URL active : ${container.apiClient.activeBaseUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = localUrlInput,
                        onValueChange = { localUrlInput = it; savedBanner = false },
                        label = { Text("URL locale (Wi-Fi)") },
                        placeholder = { Text("http://192.168.1.11:5000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = remoteUrlInput,
                        onValueChange = { remoteUrlInput = it; savedBanner = false },
                        label = { Text("URL distante (4G/5G, optionnelle)") },
                        placeholder = { Text("https://kavita.mon-domaine.ddns.net") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                container.sessionStore.setServerUrl(container.apiClient.normalizeUrl(localUrlInput))
                                container.sessionStore.setRemoteServerUrl(container.apiClient.normalizeUrl(remoteUrlInput))
                                savedBanner = true
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (savedBanner) "Enregistré ✓" else "Enregistrer les URLs")
                    }
                    Text(
                        "Si l'URL locale ne répond pas (hors Wi-Fi), l'application bascule automatiquement sur l'URL distante et renouvelle le token JWT si besoin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // App theme
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Thème de l'application", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = session.themeMode == mode,
                                onClick = { scope.launch { container.sessionStore.setThemeMode(mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            // Advanced Reader Settings
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Lecteur Manga / BD / PDF", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReaderMode.entries.forEach { mode ->
                            FilterChip(
                                selected = session.readerMode == mode,
                                onClick = { scope.launch { container.sessionStore.setReaderMode(mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    SettingSwitchRow(
                        title = "Maintenir l'écran allumé",
                        subtitle = "Empêche la mise en veille pendant la lecture",
                        checked = session.keepScreenOn,
                        onCheckedChange = { scope.launch { container.sessionStore.setKeepScreenOn(it) } }
                    )
                    SettingSwitchRow(
                        title = "Touches Volume +/-",
                        subtitle = "Tourner les pages avec les boutons de volume",
                        checked = session.volumeKeyNav,
                        onCheckedChange = { scope.launch { container.sessionStore.setVolumeKeyNav(it) } }
                    )
                    SettingSwitchRow(
                        title = "Double-page en mode paysage",
                        subtitle = "Affiche 2 pages côte à côte à l'horizontale",
                        checked = session.dualPageLandscape,
                        onCheckedChange = { scope.launch { container.sessionStore.setDualPageLandscape(it) } }
                    )
                }
            }

            // EPUB Settings
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Lecteur EPUB", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EpubTheme.entries.forEach { theme ->
                            FilterChip(
                                selected = session.epubTheme == theme,
                                onClick = { scope.launch { container.sessionStore.setEpubTheme(theme) } },
                                label = { Text(theme.label) }
                            )
                        }
                    }
                    Text(
                        "Taille de police : ${session.epubFontSize}px",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = session.epubFontSize.toFloat(),
                        onValueChange = { value ->
                            scope.launch { container.sessionStore.setEpubFontSize(value.toInt()) }
                        },
                        valueRange = 12f..30f
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = {
                    scope.launch {
                        container.sessionStore.logout()
                        onLoggedOut()
                    }
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Text("  Se déconnecter", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
