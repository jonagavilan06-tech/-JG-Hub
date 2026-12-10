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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import com.jg.hub.data.HubDatabase
import com.jg.hub.data.ProjectEntity
import kotlinx.coroutines.launch

private enum class HubScreen { HOME, APK, TV, HISTORY, PROMPTS, TRACKER, BACKUP, NOTES }

@Composable
fun JGHubApp(database: HubDatabase) {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("jg_hub_preferences", android.content.Context.MODE_PRIVATE)
    }
    var darkTheme by remember { mutableStateOf(preferences.getBoolean("dark_theme", true)) }
    var currentScreen by remember { mutableStateOf(HubScreen.HOME) }

    MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        when (currentScreen) {
            HubScreen.APK -> ApkAnalyzerScreen { currentScreen = HubScreen.HOME }
            HubScreen.TV -> TvToolsScreen { currentScreen = HubScreen.HOME }
            HubScreen.HISTORY -> TechnicalHistoryScreen(database) { currentScreen = HubScreen.HOME }
            HubScreen.PROMPTS -> PromptBuilderScreen { currentScreen = HubScreen.HOME }
            HubScreen.TRACKER -> TaskIssueScreen(database) { currentScreen = HubScreen.HOME }
            HubScreen.BACKUP -> BackupScreen(database) { currentScreen = HubScreen.HOME }
            HubScreen.NOTES -> ProjectNotesScreen(database) { currentScreen = HubScreen.HOME }
            HubScreen.HOME -> HomeScreen(
                database = database,
                darkTheme = darkTheme,
                onToggleTheme = {
                    darkTheme = !darkTheme
                    preferences.edit().putBoolean("dark_theme", darkTheme).apply()
                },
                onOpen = { currentScreen = it }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    database: HubDatabase,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpen: (HubScreen) -> Unit
) {
    val context = LocalContext.current
    val projects by database.projectDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showAddProject by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var deletingProject by remember { mutableStateOf<ProjectEntity?>(null) }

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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("JG HUB", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("CENTRO DE CONTROL PERSONAL", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(onClick = onToggleTheme) {
                        Text(if (darkTheme) "Modo claro" else "Modo oscuro")
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("Herramientas", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
            }
            item {
                ToolCard(Icons.Default.Apps, "Analizador APK", "Lee SDK, versión, permisos, ABI y certificado.") { onOpen(HubScreen.APK) }
                ToolCard(Icons.Default.Devices, "Herramientas TV", "Genera comandos ADB seguros para Termux.") { onOpen(HubScreen.TV) }
                ToolCard(Icons.Default.History, "Historial técnico", "Guarda resultados, hechos, hipótesis y conclusiones.") { onOpen(HubScreen.HISTORY) }
                ToolCard(Icons.Default.BugReport, "Tareas y problemas", "Organiza pendientes, prioridades, errores y soluciones.") { onOpen(HubScreen.TRACKER) }
                ToolCard(Icons.Default.Code, "Generador de prompts", "Construye instrucciones técnicas estructuradas.") { onOpen(HubScreen.PROMPTS) }
                ToolCard(Icons.Default.Backup, "Copias de seguridad", "Exporta o restaura todos los datos locales.") { onOpen(HubScreen.BACKUP) }
                ToolCard(Icons.Default.Description, "Notas y documentos", "Guarda documentación y notas vinculadas a proyectos.") { onOpen(HubScreen.NOTES) }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Folder, contentDescription = null)
                    Text("  Proyectos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            if (projects.isEmpty()) {
                item { Text("Todavía no hay proyectos guardados.") }
            } else {
                items(projects, key = { it.id }) { project ->
                    ProjectCard(
                        project = project,
                        onEdit = { editingProject = project },
                        onDelete = { deletingProject = project }
                    )
                }
            }
        }
    }

    if (showAddProject) {
        ProjectEditorDialog(
            title = "Nuevo proyecto",
            onDismiss = { showAddProject = false },
            onSave = { name, description, objective, status, githubUrl ->
                scope.launch {
                    database.projectDao().insert(
                        ProjectEntity(
                            name = name,
                            description = description,
                            objective = objective,
                            status = status,
                            githubUrl = githubUrl
                        )
                    )
                    showAddProject = false
                }
            }
        )
    }

    deletingProject?.let { project ->
        AlertDialog(
            onDismissRequest = { deletingProject = null },
            title = { Text("Eliminar proyecto") },
            text = {
                Text("Se eliminará ${project.name} y también sus tareas, problemas, notas y registros técnicos asociados. Las referencias a archivos adjuntos de esas notas también se eliminarán, pero los archivos originales permanecerán en el almacenamiento. Esta acción no se puede deshacer.")
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val removedAttachments = database.projectAttachmentDao().getForProject(project.id)
                        database.withTransaction {
                            database.taskDao().deleteByProjectId(project.id)
                            database.foundIssueDao().deleteByProjectId(project.id)
                            database.technicalRecordDao().deleteByProjectId(project.id)
                            database.projectNoteDao().deleteByProjectId(project.id)
                            database.projectDao().deleteById(project.id)
                        }
                        releaseAttachmentPermissionsIfUnused(
                            context,
                            database,
                            removedAttachments.map { it.uri }
                        )
                        deletingProject = null
                    }
                }) { Text("Eliminar todo") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProject = null }) { Text("Cancelar") }
            }
        )
    }

    editingProject?.let { project ->
        ProjectEditorDialog(
            title = "Editar proyecto",
            project = project,
            onDismiss = { editingProject = null },
            onSave = { name, description, objective, status, githubUrl ->
                scope.launch {
                    database.projectDao().update(
                        projectId = project.id,
                        name = name,
                        description = description,
                        objective = objective,
                        status = status,
                        githubUrl = githubUrl
                    )
                    editingProject = null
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
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ProjectCard(project: ProjectEntity, onEdit: () -> Unit, onDelete: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val projectUrl = project.githubUrl.trim()
    val canOpenUrl = projectUrl.startsWith("https://", ignoreCase = true) ||
        projectUrl.startsWith("http://", ignoreCase = true)

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(project.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (project.description.isNotBlank()) Text(project.description)
            Text("Estado: ${project.status}", style = MaterialTheme.typography.labelMedium)
            if (project.objective.isNotBlank()) Text("Objetivo: ${project.objective}")
            if (projectUrl.isNotBlank()) {
                Text(projectUrl, style = MaterialTheme.typography.bodySmall)
                TextButton(
                    enabled = canOpenUrl,
                    onClick = { runCatching { uriHandler.openUri(projectUrl) } }
                ) {
                    Text("Abrir enlace del proyecto")
                }
            }
            Row {
                TextButton(onClick = onEdit) { Text("Editar") }
                TextButton(onClick = onDelete) { Text("Eliminar") }
            }
        }
    }
}

@Composable
private fun ProjectEditorDialog(
    title: String,
    project: ProjectEntity? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var name by remember(project?.id) { mutableStateOf(project?.name.orEmpty()) }
    var description by remember(project?.id) { mutableStateOf(project?.description.orEmpty()) }
    var objective by remember(project?.id) { mutableStateOf(project?.objective.orEmpty()) }
    var status by remember(project?.id) { mutableStateOf(project?.status ?: "Planificado") }
    var githubUrl by remember(project?.id) { mutableStateOf(project?.githubUrl.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(description, { description = it }, label = { Text("Descripción") })
                OutlinedTextField(objective, { objective = it }, label = { Text("Objetivo") })
                OutlinedTextField(status, { status = it }, label = { Text("Estado") })
                OutlinedTextField(githubUrl, { githubUrl = it }, label = { Text("Enlace del proyecto") })
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), description.trim(), objective.trim(), status.trim(), githubUrl.trim()) }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
