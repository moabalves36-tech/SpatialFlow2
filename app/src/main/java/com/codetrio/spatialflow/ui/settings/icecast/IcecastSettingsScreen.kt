@file:OptIn(ExperimentalMaterial3Api::class)

package com.codetrio.spatialflow.ui.settings.icecast

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.codetrio.spatialflow.service.icecast.IcecastConnectionState
import com.codetrio.spatialflow.service.icecast.IcecastMode
import com.codetrio.spatialflow.service.icecast.IcecastStreamConfig
import com.codetrio.spatialflow.service.icecast.IcecastStreamManager
import kotlinx.coroutines.launch

@Composable
fun IcecastSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by IcecastStreamManager.status.collectAsStateWithLifecycle()

    val initial = remember { IcecastStreamConfig.load(context) }
    var enabled by remember { mutableStateOf(initial.enabled) }
    var mode by remember { mutableStateOf(initial.mode) }
    var serverUrl by remember { mutableStateOf(initial.serverUrl) }
    var mountPoint by remember { mutableStateOf(initial.mountPoint) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var zenoApiKey by remember { mutableStateOf(initial.zenoApiKey) }
    var zenoStationId by remember { mutableStateOf(initial.zenoStationId) }
    var zenoEndpoint by remember { mutableStateOf(initial.zenoMetadataEndpoint) }
    var sendCoverArt by remember { mutableStateOf(initial.sendCoverArt) }
    var metadataTemplate by remember { mutableStateOf(initial.metadataTemplate) }
    var isTesting by remember { mutableStateOf(false) }
    var zenoPreview by remember { mutableStateOf<String?>(null) }

    fun saveConfig(): IcecastStreamConfig {
        val cfg = IcecastStreamConfig(
            enabled = enabled,
            mode = mode,
            serverUrl = serverUrl,
            mountPoint = mountPoint,
            username = username,
            password = password,
            zenoApiKey = zenoApiKey,
            zenoStationId = zenoStationId,
            zenoMetadataEndpoint = zenoEndpoint,
            sendCoverArt = sendCoverArt,
            metadataTemplate = metadataTemplate
        )
        IcecastStreamConfig.save(context, cfg)
        return cfg
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Icecast Radio") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Status card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when (status.state) {
                        IcecastConnectionState.CONNECTED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        IcecastConnectionState.ERROR -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (status.state) {
                            IcecastConnectionState.CONNECTED -> Icons.Rounded.CheckCircle
                            IcecastConnectionState.ERROR -> Icons.Rounded.ErrorOutline
                            IcecastConnectionState.SENDING -> Icons.Rounded.CloudUpload
                            IcecastConnectionState.IDLE -> Icons.Rounded.Radio
                        },
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = when (status.state) {
                            IcecastConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
                            IcecastConnectionState.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (status.state) {
                                IcecastConnectionState.CONNECTED -> "Transmitindo"
                                IcecastConnectionState.SENDING -> "Enviando..."
                                IcecastConnectionState.ERROR -> "Erro na transmissão"
                                IcecastConnectionState.IDLE -> "Aguardando música"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = status.lastMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (status.lastSong.isNotBlank()) {
                            Text(
                                text = "Última faixa: ${status.lastSong}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Master toggle
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Transmitir para Icecast",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Envia metadata e capa da música tocada no SpatialFlow",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            saveConfig()
                        }
                    )
                }
            }

            // Mode selector
            Text(
                text = "Modo de transmissão",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IcecastMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { mode = option },
                        label = { Text(option.displayName) }
                    )
                }
            }

            // Direct Icecast fields
            AnimatedVisibility(visible = mode == IcecastMode.ICECAST) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("URL do servidor Icecast") },
                        placeholder = { Text("http://seu-servidor:8000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = mountPoint,
                        onValueChange = { mountPoint = it },
                        label = { Text("Mount point") },
                        placeholder = { Text("/stream") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuário (admin/source)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Senha") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // tools.zeno.fm fields
            AnimatedVisibility(visible = mode == IcecastMode.ZENO_FM) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = zenoStationId,
                        onValueChange = { zenoStationId = it },
                        label = { Text("Station ID (tools.zeno.fm)") },
                        placeholder = { Text("ex: abcd1234efgh") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = zenoApiKey,
                        onValueChange = { zenoApiKey = it },
                        label = { Text("API Key (opcional se pública)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = zenoEndpoint,
                        onValueChange = { zenoEndpoint = it },
                        label = { Text("Endpoint da API de Metadata") },
                        placeholder = { Text("https://tools.zeno.fm/api/metadata") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Common metadata settings
            Text(
                text = "Metadata e capa",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Enviar capa (artwork)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Envia URL da capa junto com o metadata se a música tiver",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = sendCoverArt,
                        onCheckedChange = { sendCoverArt = it }
                    )
                }
            }

            OutlinedTextField(
                value = metadataTemplate,
                onValueChange = { metadataTemplate = it },
                label = { Text("Formato de metadata") },
                supportingText = { Text("Variáveis: {artist}, {title}, {album}") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        saveConfig()
                        Toast.makeText(context, "Configurações Icecast salvas!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salvar")
                }
                OutlinedButton(
                    enabled = !isTesting,
                    onClick = {
                        saveConfig()
                        isTesting = true
                        scope.launch {
                            val res = IcecastStreamManager.testConnection(context)
                            isTesting = false
                            val msg = res.getOrElse { "Falha: ${it.message}" }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Testar")
                }
            }

            if (mode == IcecastMode.ZENO_FM) {
                OutlinedButton(
                    onClick = {
                        saveConfig()
                        scope.launch {
                            val res = IcecastStreamManager.fetchZenoNowPlaying(context)
                            zenoPreview = res.getOrElse { "Erro: ${it.message}" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Consultar now playing (tools.zeno.fm)")
                }
                zenoPreview?.let { preview ->
                    Text(
                        text = "API tools.zeno.fm: $preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}
