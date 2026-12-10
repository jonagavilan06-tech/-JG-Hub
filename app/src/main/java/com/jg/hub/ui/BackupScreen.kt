package com.jg.hub.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import com.jg.hub.data.FoundIssueEntity
import com.jg.hub.data.HubDatabase
import com.jg.hub.data.ProjectEntity
import com.jg.hub.data.ProjectNoteEntity
import com.jg.hub.data.TaskEntity
import com.jg.hub.data.TechnicalRecordEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream

@Composable
fun BackupScreen(database: HubDatabase, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Las copias incluyen proyectos, notas, tareas, problemas e historial técnico. Los archivos adjuntos no se incluyen.") }
    var busy by remember { mutableStateOf(false) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                status = runCatching {
                    val json = withContext(Dispatchers.IO) { buildBackup(database) }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri).use { output ->
                            requireNotNull(output) { "No se pudo crear el archivo de copia." }
                            val bytes = json.toByteArray(Charsets.UTF_8)
                            require(bytes.size <= MAX_BACKUP_BYTES) {
                                "La copia generada supera el límite de 25 MB."
                            }
                            output.write(bytes)
                            output.flush()
                        }
                    }
                    "Copia de seguridad exportada correctamente."
                }.getOrElse { "Error al exportar: ${it.message ?: "desconocido"}" }
                busy = false
            }
        }
    }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                status = runCatching {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri).use { input ->
                            requireNotNull(input) { "No se pudo abrir el archivo." }
                            readBackupText(input)
                        }
                    }
                    require(json.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
                        "La copia supera el límite de 25 MB."
                    }
                    validateBackup(JSONObject(json))
                    pendingRestoreJson = json
                    "Archivo válido. Confirma la restauración para reemplazar los datos actuales."
                }.getOrElse { "No se pudo restaurar: ${it.message ?: "archivo no válido"}" }
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ToolHeader("Copias de seguridad", onBack)
        Text("Exporta los datos locales a un archivo JSON o restaura una copia anterior. Los archivos adjuntos permanecen en el teléfono y no se copian al JSON.")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Exportar", style = MaterialTheme.typography.titleMedium)
                Text("Guarda proyectos, notas, tareas, problemas e historial técnico en el almacenamiento que elijas. No incluye los archivos adjuntos ni copia sus archivos originales.")
                Button(
                    enabled = !busy,
                    onClick = { exportPicker.launch("jg-hub-backup.json") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Crear copia de seguridad") }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Restaurar", style = MaterialTheme.typography.titleMedium)
                Text("ATENCIÓN: restaurar reemplaza los datos actuales de JG Hub por los del archivo seleccionado.")
                Button(
                    enabled = !busy,
                    onClick = { importPicker.launch(arrayOf("application/json", "text/json", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Seleccionar copia para restaurar") }
            }
        }
        Text(if (busy) "Procesando…" else status)
    }

    pendingRestoreJson?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingRestoreJson = null },
            title = { Text("Confirmar restauración") },
            text = {
                Text("Esta operación reemplazará proyectos, notas, tareas, problemas e historial técnico actuales. No se puede deshacer. ¿Deseas continuar?")
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        pendingRestoreJson = null
                        scope.launch {
                            busy = true
                            status = runCatching {
                                withContext(Dispatchers.IO) { restoreBackup(database, json) }
                                "Copia restaurada correctamente."
                            }.getOrElse { "No se pudo restaurar: ${it.message ?: "archivo no válido"}" }
                            busy = false
                        }
                    }
                ) { Text("Reemplazar datos") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreJson = null }) { Text("Cancelar") }
            }
        )
    }
}

private suspend fun buildBackup(database: HubDatabase): String {
    val projects = database.projectDao().observeAll().first()
    val tasks = database.taskDao().observeAll().first()
    val issues = database.foundIssueDao().observeAll().first()
    val records = database.technicalRecordDao().observeAll().first()
    val notes = database.projectNoteDao().observeAll().first()

    val root = JSONObject()
        .put("format", "jg-hub-backup")
        .put("schemaVersion", 1)
        .put("createdAt", System.currentTimeMillis())

    root.put("projects", JSONArray().apply {
        projects.forEach { p ->
            put(JSONObject()
                .put("id", p.id).put("name", p.name).put("description", p.description)
                .put("objective", p.objective).put("status", p.status).put("githubUrl", p.githubUrl)
                .put("createdAt", p.createdAt).put("updatedAt", p.updatedAt))
        }
    })
    root.put("tasks", JSONArray().apply {
        tasks.forEach { t ->
            put(JSONObject()
                .put("id", t.id).put("projectId", t.projectId ?: JSONObject.NULL)
                .put("title", t.title).put("description", t.description).put("status", t.status)
                .put("priority", t.priority).put("createdAt", t.createdAt).put("updatedAt", t.updatedAt))
        }
    })
    root.put("issues", JSONArray().apply {
        issues.forEach { i ->
            put(JSONObject()
                .put("id", i.id).put("projectId", i.projectId ?: JSONObject.NULL)
                .put("title", i.title).put("description", i.description).put("severity", i.severity)
                .put("status", i.status).put("solution", i.solution)
                .put("createdAt", i.createdAt).put("updatedAt", i.updatedAt))
        }
    })
    root.put("notes", JSONArray().apply {
        notes.forEach { n ->
            put(JSONObject()
                .put("id", n.id).put("projectId", n.projectId ?: JSONObject.NULL)
                .put("title", n.title).put("content", n.content)
                .put("createdAt", n.createdAt).put("updatedAt", n.updatedAt))
        }
    })
    root.put("technicalRecords", JSONArray().apply {
        records.forEach { r ->
            put(JSONObject()
                .put("id", r.id).put("projectId", r.projectId ?: JSONObject.NULL)
                .put("category", r.category).put("title", r.title).put("device", r.device)
                .put("command", r.command).put("result", r.result).put("interpretation", r.interpretation)
                .put("conclusion", r.conclusion).put("evidenceType", r.evidenceType).put("createdAt", r.createdAt))
        }
    })
    return root.toString(2)
}

private const val MAX_BACKUP_BYTES = 25 * 1024 * 1024

private fun readBackupText(input: InputStream): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var totalBytes = 0

    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        totalBytes += count
        require(totalBytes <= MAX_BACKUP_BYTES) {
            "La copia supera el límite de 25 MB."
        }
        output.write(buffer, 0, count)
    }

    return output.toString(Charsets.UTF_8.name())
}

private fun validateBackup(root: JSONObject) {
    require(root.optString("format") == "jg-hub-backup") {
        "El archivo no pertenece a JG Hub."
    }
    require(root.optInt("schemaVersion", -1) == 1) {
        "Versión de copia no compatible."
    }

    val projects = root.optJSONArray("projects")
        ?: throw IllegalArgumentException("Falta la lista de proyectos.")
    val tasks = root.optJSONArray("tasks")
        ?: throw IllegalArgumentException("Falta la lista de tareas.")
    val issues = root.optJSONArray("issues")
        ?: throw IllegalArgumentException("Falta la lista de problemas.")
    val records = root.optJSONArray("technicalRecords")
        ?: throw IllegalArgumentException("Falta el historial técnico.")
    val notes = root.optJSONArray("notes")
        ?: throw IllegalArgumentException("Falta la lista de notas.")

    fun ids(array: JSONArray, label: String, requiredTextField: String): Set<Long> {
        val result = mutableSetOf<Long>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
                ?: throw IllegalArgumentException("Elemento inválido en $label.")
            val id = item.optLong("id", -1L)
            require(id > 0L) { "Identificador inválido en $label." }
            require(result.add(id)) { "Hay identificadores duplicados en $label." }
            require(item.optString(requiredTextField).isNotBlank()) {
                "Hay un elemento sin $requiredTextField en $label."
            }
        }
        return result
    }

    val projectIds = ids(projects, "proyectos", "name")
    ids(tasks, "tareas", "title")
    ids(issues, "problemas", "title")
    ids(records, "historial técnico", "title")
    ids(notes, "notas", "title")

    fun validateProjectReferences(array: JSONArray, label: String) {
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val projectId = item.optNullableLong("projectId")
            require(projectId == null || projectId in projectIds) {
                "La referencia a proyecto de $label no existe en esta copia."
            }
        }
    }

    validateProjectReferences(tasks, "una tarea")
    validateProjectReferences(issues, "un problema")
    validateProjectReferences(records, "un registro técnico")
    validateProjectReferences(notes, "una nota")
}

private suspend fun restoreBackup(database: HubDatabase, rawJson: String) {
    val root = JSONObject(rawJson)
    validateBackup(root)

    val projects = root.optJSONArray("projects") ?: JSONArray()
    val tasks = root.optJSONArray("tasks") ?: JSONArray()
    val issues = root.optJSONArray("issues") ?: JSONArray()
    val records = root.optJSONArray("technicalRecords") ?: JSONArray()
    val notes = root.optJSONArray("notes") ?: JSONArray()

    database.withTransaction {
        database.taskDao().deleteAll()
        database.foundIssueDao().deleteAll()
        database.technicalRecordDao().deleteAll()
        database.projectNoteDao().deleteAll()
        database.projectDao().deleteAll()

        for (index in 0 until projects.length()) {
            val p = projects.getJSONObject(index)
            database.projectDao().insert(
                ProjectEntity(
                    id = p.optLong("id"), name = p.getString("name"),
                    description = p.optString("description"), objective = p.optString("objective"),
                    status = p.optString("status", "Planificado"), githubUrl = p.optString("githubUrl"),
                    createdAt = p.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = p.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        for (index in 0 until tasks.length()) {
            val t = tasks.getJSONObject(index)
            database.taskDao().insert(
                TaskEntity(
                    id = t.optLong("id"), projectId = t.optNullableLong("projectId"),
                    title = t.getString("title"), description = t.optString("description"),
                    status = t.optString("status", "Pendiente"), priority = t.optString("priority", "Normal"),
                    createdAt = t.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = t.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        for (index in 0 until issues.length()) {
            val i = issues.getJSONObject(index)
            database.foundIssueDao().insert(
                FoundIssueEntity(
                    id = i.optLong("id"), projectId = i.optNullableLong("projectId"),
                    title = i.getString("title"), description = i.optString("description"),
                    severity = i.optString("severity", "Media"), status = i.optString("status", "Abierto"),
                    solution = i.optString("solution"),
                    createdAt = i.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = i.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        for (index in 0 until notes.length()) {
            val n = notes.getJSONObject(index)
            database.projectNoteDao().insert(
                ProjectNoteEntity(
                    id = n.optLong("id"),
                    projectId = n.optNullableLong("projectId"),
                    title = n.getString("title"),
                    content = n.optString("content"),
                    createdAt = n.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = n.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        for (index in 0 until records.length()) {
            val r = records.getJSONObject(index)
            database.technicalRecordDao().insert(
                TechnicalRecordEntity(
                    id = r.optLong("id"), projectId = r.optNullableLong("projectId"),
                    category = r.optString("category"), title = r.getString("title"),
                    device = r.optString("device"), command = r.optString("command"),
                    result = r.optString("result"), interpretation = r.optString("interpretation"),
                    conclusion = r.optString("conclusion"), evidenceType = r.optString("evidenceType", "Hecho"),
                    createdAt = r.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
    }
}

private fun JSONObject.optNullableLong(name: String): Long? =
    if (isNull(name) || !has(name)) null else optLong(name)
