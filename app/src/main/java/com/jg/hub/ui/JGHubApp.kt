package com.jg.hub.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jg.hub.data.HubDatabase
import com.jg.hub.data.ProjectEntity
import kotlinx.coroutines.launch

private enum class HubScreen { HOME, APK, TV, HISTORY, PROMPTS }

@Composable
fun JGHubApp(database: HubDatabase) {
    var currentScreen by remember { mutableStateOf(HubScreen.HOME) }

    when (currentScreen) {
        HubScreen.APK -> ApkAnalyzerScreen { currentScreen = HubScreen.HOME }
        HubScreen.TV -> TvToolsScreen { currentScreen = HubScreen.HOME }
        HubScreen.HISTORY -> TechnicalHistoryScreen(database) { currentScreen = HubScreen.HOME }
        HubScreen.PROMPTS -> PromptBuilderScreen { currentScreen = HubScreen.HOME }
        HubScreen.HOME -> HomeScreen(
            database = database,
            onOpen = { currentScreen = it }
        )
    }
}

@Composable
private fun HomeScreen(database: HubDatabase, onOpen: (HubScreen) -> Unit) {
    val projects by database.projectDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showAddProject by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddProject = true }) {
                Icon(Icons.Default.Add, contentDescription = "Añadir proyecto")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("JG HUB", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "CENTRO DE CONTROL PERSONAL",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(18.dp))
                Text("Herramientas", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
            }
            item {
                ToolCard(Icons.Default.Apps, "Analizador APK", "Lee SDK, versión, permisos, ABI y certificado.", onClick = { onOpen(HubScreen.APK) })
                ToolCard(Icons.Default.Devices, "Herramientas TV", "Genera comandos ADB seguros para Termux.", onClick = { onOpen(HubScreen.TV) })
                ToolCard(Icons.Default.History, "Historial técnico", "Guarda resultados, hechos, hipótesis y conclusiones.", onClick = { onOpen(HubScreen.HISTORY) })
                ToolCard(Icons.Default.Code, "Generador de prompts", "Construye instrucciones técnicas estructuradas.", onClick = { onOpen(HubScreen.PROMPTS) })
            }
            item {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Folder, contentDescription = null)
                    Text("  Proyectos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            if (projects.isEmpty()) {
                item { Text("Todavía no hay proyectos guardados.") }
            } else {
                items(projects, key = { it.id }) { project ->
                    ProjectCard(project = project, onDelete = {
                        scope.launch { database.projectDao().deleteById(project.id) }
                    })
                }
            }
        }
    }

    if (showAddProject) {
        AddProjectDialog(
            onDismiss = { showAddProject = false },
            onSave = { name, description ->
                scope.launch {
                    database.projectDao().insert(ProjectEntity(name = name, description = description))
                    showAddProject = false
                }
            }
        )
    }
}

@Composable
private fun ToolCard(icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ProjectCard(project: ProjectEntity, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(project.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (project.description.isNotBlank()) {
                Text(project.description, style = MaterialTheme.typography.bodyMedium)
            }
            Text("Estado: ${project.status}", style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = onDelete) { Text("Eliminar proyecto") }
        }
    }
}

@Composable
private fun AddProjectDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo proyecto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Descripción") })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), description.trim()) }) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
