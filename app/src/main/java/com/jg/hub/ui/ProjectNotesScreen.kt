package com.jg.hub.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jg.hub.data.HubDatabase
import com.jg.hub.data.ProjectAttachmentEntity
import com.jg.hub.data.ProjectNoteEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectNotesScreen(database: HubDatabase, onBack: () -> Unit) {
    val context = LocalContext.current
    val notes by database.projectNoteDao().observeAll().collectAsState(initial = emptyList())
    val attachments by database.projectAttachmentDao().observeAll().collectAsState(initial = emptyList())
    val projects by database.projectDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    var projectMenu by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<ProjectNoteEntity?>(null) }
    var attachmentMessage by remember { mutableStateOf("") }
    var pendingAttachmentNoteId by remember { mutableStateOf<Long?>(null) }

    val attachmentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val noteId = pendingAttachmentNoteId
        pendingAttachmentNoteId = null
        if (uri != null && noteId != null) {
            scope.launch {
                val saved = runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    val name = context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                        } else null
                    } ?: uri.lastPathSegment ?: "Archivo adjunto"
                    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                    database.projectAttachmentDao().insert(
                        ProjectAttachmentEntity(
                            noteId = noteId,
                            displayName = name,
                            mimeType = mime,
                            uri = uri.toString()
                        )
                    )
                }
                attachmentMessage = saved.fold(
                    { "Archivo adjuntado correctamente." },
                    {
                        releaseAttachmentPermissionsIfUnused(
                            context,
                            database,
                            listOf(uri.toString())
                        )
                        "No se pudo guardar el archivo. Se liberó el permiso si no quedó ninguna referencia guardada."
                    }
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolHeader("Notas y documentos", onBack)
        Text("Notas guardadas localmente. Puedes adjuntar archivos del teléfono y abrirlos desde su nota.")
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
        if (attachmentMessage.isNotBlank()) {
            Text(attachmentMessage, style = MaterialTheme.typography.bodySmall)
        }
        Text("Guardadas: ${notes.size}", style = MaterialTheme.typography.titleLarge)
        notes.forEach { note ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    projects.firstOrNull { it.id == note.projectId }?.let { Text("Proyecto: ${it.name}") }
                    Text(
                        "Actualizada: " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(note.updatedAt)),
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (note.content.isNotBlank()) Text(note.content)
                    val noteAttachments = attachments.filter { it.noteId == note.id }
                    if (noteAttachments.isNotEmpty()) {
                        Text("Archivos adjuntos (${noteAttachments.size})", style = MaterialTheme.typography.labelLarge)
                        noteAttachments.forEach { attachment ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    attachment.displayName,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(attachment.uri), attachment.mimeType)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(intent)
                                    }.onFailure {
                                        attachmentMessage = "No se pudo abrir el archivo. Puede haberse movido o eliminado."
                                    }
                                }) { Text("Abrir") }
                                TextButton(onClick = {
                                    scope.launch {
                                        database.projectAttachmentDao().deleteById(attachment.id)
                                        releaseAttachmentPermissionsIfUnused(context, database, listOf(attachment.uri))
                                    }
                                }) { Text("Quitar") }
                            }
                        }
                    }
                    Row {
                        TextButton(onClick = {
                            title = note.title
                            content = note.content
                            selectedProjectId = note.projectId
                            editingId = note.id
                        }) { Text("Editar") }
                        TextButton(onClick = {
                            pendingAttachmentNoteId = note.id
                            attachmentPicker.launch(arrayOf("*/*"))
                        }) { Text("Adjuntar archivo") }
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
            text = { Text("Se eliminará ${note.title} y sus referencias a archivos adjuntos. Los archivos originales no se borrarán del teléfono.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val removedAttachments = database.projectAttachmentDao().getForNote(note.id)
                        database.projectNoteDao().deleteById(note.id)
                        releaseAttachmentPermissionsIfUnused(
                            context,
                            database,
                            removedAttachments.map { it.uri }
                        )
                    }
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
