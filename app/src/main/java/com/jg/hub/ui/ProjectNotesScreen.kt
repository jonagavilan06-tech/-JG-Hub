package com.jg.hub.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jg.hub.data.HubDatabase
import com.jg.hub.data.ProjectNoteEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectNotesScreen(database: HubDatabase, onBack: () -> Unit) {
    val notes by database.projectNoteDao().observeAll().collectAsState(initial = emptyList())
    val projects by database.projectDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    var projectMenu by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<ProjectNoteEntity?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolHeader("Notas y documentos", onBack)
        Text("Documentos de texto guardados localmente dentro de JG Hub. No se suben a ningún servidor.")
        Text(if (editingId == null) "Nueva nota" else "Editar nota", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.layout.Box {
            Button(onClick = { projectMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Text(selectedProjectId?.let { id -> projects.firstOrNull { it.id == id }?.name } ?: "Sin proyecto asignado")
            }
            DropdownMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }) {
                DropdownMenuItem(text = { Text("Sin proyecto") }, onClick = {
                    selectedProjectId = null
                    projectMenu = false
                })
                projects.forEach { project ->
                    DropdownMenuItem(text = { Text(project.name) }, onClick = {
                        selectedProjectId = project.id
                        projectMenu = false
                    })
                }
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Título") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Contenido") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    scope.launch {
                        if (editingId == null) {
                            database.projectNoteDao().insert(
                                ProjectNoteEntity(
                                    projectId = selectedProjectId,
                                    title = title.trim(),
                                    content = content.trim()
                                )
                            )
                        } else {
                            val existing = notes.firstOrNull { it.id == editingId }
                            if (existing != null) {
                                database.projectNoteDao().update(
                                    existing.copy(
                                        projectId = selectedProjectId,
                                        title = title.trim(),
                                        content = content.trim(),
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                        title = ""
                        content = ""
                        selectedProjectId = null
                        editingId = null
                    }
                }
            ) { Text(if (editingId == null) "Guardar nota" else "Guardar cambios") }
            if (editingId != null) {
                TextButton(onClick = {
                    title = ""
                    content = ""
                    selectedProjectId = null
                    editingId = null
                }) { Text("Cancelar edición") }
            }
        }
        Text("Guardadas: ${notes.size}", style = MaterialTheme.typography.titleLarge)
        notes.forEach { note ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    projects.firstOrNull { it.id == note.projectId }?.let { Text("Proyecto: ${it.name}") }
                    Text("Actualizada: " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(note.updatedAt)), style = MaterialTheme.typography.labelSmall)
                    if (note.content.isNotBlank()) Text(note.content)
                    Row {
                        TextButton(onClick = {
                            title = note.title
                            content = note.content
                            selectedProjectId = note.projectId
                            editingId = note.id
                        }) { Text("Editar") }
                        TextButton(onClick = { deleting = note }) { Text("Eliminar") }
                    }
                }
            }
        }
    }

    deleting?.let { note ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Eliminar nota") },
            text = { Text("Se eliminará ${note.title}. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { database.projectNoteDao().deleteById(note.id) }
                    if (editingId == note.id) {
                        editingId = null
                        title = ""
                        content = ""
                    }
                    deleting = null
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }
        )
    }
}
