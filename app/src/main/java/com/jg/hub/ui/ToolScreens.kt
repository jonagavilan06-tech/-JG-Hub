package com.jg.hub.ui

import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.jg.hub.core.AdbCommandBuilder
import com.jg.hub.core.ApkCompatibility
import com.jg.hub.core.ApkFileSafety
import com.jg.hub.core.ApkTargetCompatibility
import com.jg.hub.core.PackageInventoryParser
import com.jg.hub.data.HubDatabase
import com.jg.hub.data.TechnicalRecordEntity
import com.jg.hub.data.TaskEntity
import com.jg.hub.data.FoundIssueEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

@Composable
fun ToolHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        TextButton(onClick = onBack) { Text("Volver") }
    }
}

@Composable
fun TechnicalHistoryScreen(database: HubDatabase, onBack: () -> Unit) {
    val records by database.technicalRecordDao().observeAll().collectAsState(initial = emptyList())
    val projects by database.projectDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    var projectMenuExpanded by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Diagnóstico") }
    var device by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var interpretation by remember { mutableStateOf("") }
    var conclusion by remember { mutableStateOf("") }
    var evidenceType by remember { mutableStateOf("Hecho") }
    var searchQuery by remember { mutableStateOf("") }
    var evidenceFilter by remember { mutableStateOf("Todos") }
    var projectFilter by remember { mutableStateOf("Todos") }
    var evidenceMenuExpanded by remember { mutableStateOf(false) }
    var projectFilterMenuExpanded by remember { mutableStateOf(false) }
    val visibleRecords = records.filter { record ->
        val query = searchQuery.trim().lowercase(Locale.getDefault())
        val matchesQuery = query.isBlank() || listOf(
            record.title, record.category, record.device, record.command,
            record.result, record.interpretation, record.conclusion, record.evidenceType
        ).any { it.lowercase(Locale.getDefault()).contains(query) }
        val matchesEvidence = evidenceFilter == "Todos" ||
            record.evidenceType.equals(evidenceFilter, ignoreCase = true)
        val matchesProject = when (projectFilter) {
            "Todos" -> true
            "Sin proyecto" -> record.projectId == null
            else -> record.projectId?.toString() == projectFilter
        }
        matchesQuery && matchesEvidence && matchesProject
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolHeader("Historial técnico", onBack)
        Text("Registra datos comprobados y separa hechos de hipótesis.")
        Box {
            Button(onClick = { projectMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(selectedProjectId?.let { id -> projects.firstOrNull { it.id == id }?.name } ?: "Sin proyecto asignado")
            }
            DropdownMenu(expanded = projectMenuExpanded, onDismissRequest = { projectMenuExpanded = false }) {
                DropdownMenuItem(text = { Text("Sin proyecto") }, onClick = {
                    selectedProjectId = null
                    projectMenuExpanded = false
                })
                projects.forEach { project ->
                    DropdownMenuItem(text = { Text(project.name) }, onClick = {
                        selectedProjectId = project.id
                        projectMenuExpanded = false
                    })
                }
            }
        }
        OutlinedTextField(category, { category = it }, label = { Text("Categoría") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(title, { title = it }, label = { Text("Título del registro") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(device, { device = it }, label = { Text("Dispositivo") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(command, { command = it }, label = { Text("Comando o prueba (opcional)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(result, { result = it }, label = { Text("Resultado exacto") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(interpretation, { interpretation = it }, label = { Text("Interpretación") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(conclusion, { conclusion = it }, label = { Text("Conclusión / siguiente paso") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(evidenceType, { evidenceType = it }, label = { Text("Clasificación: Hecho / Hipótesis / Negativo / Pendiente") }, modifier = Modifier.fillMaxWidth())
        Button(
            enabled = title.isNotBlank() && result.isNotBlank(),
            onClick = {
                scope.launch {
                    database.technicalRecordDao().insert(
                        TechnicalRecordEntity(
                            projectId = selectedProjectId,
                            category = category.trim(),
                            title = title.trim(),
                            device = device.trim(),
                            command = command.trim(),
                            result = result.trim(),
                            interpretation = interpretation.trim(),
                            conclusion = conclusion.trim(),
                            evidenceType = evidenceType.trim()
                        )
                    )
                    title = ""
                    command = ""
                    result = ""
                    interpretation = ""
                    conclusion = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Guardar registro") }

        Spacer(Modifier.height(8.dp))
        Text("Buscar y filtrar registros", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Buscar en título, resultado, comando o dispositivo") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                TextButton(onClick = { evidenceMenuExpanded = true }) {
                    Text("Evidencia: $evidenceFilter")
                }
                DropdownMenu(
                    expanded = evidenceMenuExpanded,
                    onDismissRequest = { evidenceMenuExpanded = false }
                ) {
                    listOf("Todos", "Hecho", "Hipótesis", "Negativo", "Pendiente").forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = {
                            evidenceFilter = option
                            evidenceMenuExpanded = false
                        })
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                TextButton(onClick = { projectFilterMenuExpanded = true }) {
                    Text("Proyecto: " + when (projectFilter) {
                        "Todos" -> "Todos"
                        "Sin proyecto" -> "Sin proyecto"
                        else -> projects.firstOrNull { it.id.toString() == projectFilter }?.name ?: "Proyecto"
                    })
                }
                DropdownMenu(
                    expanded = projectFilterMenuExpanded,
                    onDismissRequest = { projectFilterMenuExpanded = false }
                ) {
                    DropdownMenuItem(text = { Text("Todos") }, onClick = {
                        projectFilter = "Todos"
                        projectFilterMenuExpanded = false
                    })
                    DropdownMenuItem(text = { Text("Sin proyecto") }, onClick = {
                        projectFilter = "Sin proyecto"
                        projectFilterMenuExpanded = false
                    })
                    projects.forEach { project ->
                        DropdownMenuItem(text = { Text(project.name) }, onClick = {
                            projectFilter = project.id.toString()
                            projectFilterMenuExpanded = false
                        })
                    }
                }
            }
        }
        Text("Mostrando ${visibleRecords.size} de ${records.size} registros", style = MaterialTheme.typography.titleMedium)
        visibleRecords.forEach { record ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(record.title, style = MaterialTheme.typography.titleMedium)
                    Text("${record.category} · ${record.evidenceType}")
                    projects.firstOrNull { it.id == record.projectId }?.let { Text("Proyecto: ${it.name}") }
                    Text(SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(record.createdAt)), style = MaterialTheme.typography.labelSmall)
                    if (record.device.isNotBlank()) Text("Dispositivo: ${record.device}")
                    Text("Resultado: ${record.result}")
                    if (record.interpretation.isNotBlank()) Text("Interpretación: ${record.interpretation}")
                    if (record.conclusion.isNotBlank()) Text("Conclusión: ${record.conclusion}")
                    if (record.command.isNotBlank()) Text("Prueba: ${record.command}")
                    TextButton(onClick = { scope.launch { database.technicalRecordDao().deleteById(record.id) } }) {
                        Text("Eliminar registro")
                    }
                }
            }
        }
    }
}

private data class ApkReport(
    val label: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val architectures: List<String>,
    val certificateSha256: String,
    val featureFindings: List<com.jg.hub.core.ApkFeatureFinding>,
    val apiAnalysis: com.jg.hub.core.ApkApiAnalysis,
    val callSiteAnalysis: com.jg.hub.core.ApkDexCallSiteAnalysis
)

@Composable
fun ApkAnalyzerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<ApkReport?>(null) }
    var status by remember { mutableStateOf("Selecciona un archivo APK para analizarlo localmente.") }
    var loading by remember { mutableStateOf(false) }
    var selectedDevice by remember { mutableStateOf("TV TOKYO (Android 7)") }
    var selectedAndroidApi by remember { mutableStateOf(24) }
    var downgradePlan by remember { mutableStateOf<com.jg.hub.core.ApkDowngradePlan?>(null) }
    var androidVersionMenuExpanded by remember { mutableStateOf(false) }
    var workspaceStatus by remember { mutableStateOf("Elige el APK para crear una copia de trabajo aislada.") }
    var workspaceReport by remember { mutableStateOf<com.jg.hub.core.ApkWorkspaceReport?>(null) }
    var workspaceLoading by remember { mutableStateOf(false) }
    var dexStructureReport by remember { mutableStateOf<com.jg.hub.core.ApkDexStructureReport?>(null) }
    var dexStructureStatus by remember { mutableStateOf("El análisis estructural todavía no se ha ejecutado.") }
    var dexStructureLoading by remember { mutableStateOf(false) }
    var universalAssessment by remember { mutableStateOf<com.jg.hub.core.ApkUniversalAssessment?>(null) }
    var universalAssessmentStatus by remember { mutableStateOf("La evaluación universal todavía no se ha ejecutado.") }
    var universalAssessmentLoading by remember { mutableStateOf(false) }
    val workspacePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                workspaceLoading = true
                workspaceStatus = "Copiando y preparando el APK en el almacenamiento privado…"
                workspaceReport = null
                dexStructureReport = null
                dexStructureStatus = "El análisis estructural todavía no se ha ejecutado."
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error("No se pudo abrir el APK seleccionado.")
                        val temporary = File.createTempFile("jg_workspace_input_", ".apk", context.cacheDir)
                        try {
                            input.use { stream ->
                                temporary.outputStream().use { output ->
                                    ApkFileSafety.copyLimited(stream, output, maxBytes = 200L * 1024L * 1024L)
                                }
                            }
                            com.jg.hub.core.ApkBinaryWorkspace.prepare(temporary, context.filesDir)
                        } finally {
                            temporary.delete()
                        }
                    }
                }
                result.onSuccess {
                    workspaceReport = it
                    workspaceStatus = "Copia de trabajo preparada. El APK original se conserva sin modificar."
                }.onFailure {
                    workspaceStatus = "No se pudo preparar el espacio: ${it.message ?: "error desconocido"}"
                }
                workspaceLoading = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                loading = true
                status = "Analizando archivo…"
                report = null
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val apkFile = File.createTempFile("jg_hub_apk_", ".apk", context.cacheDir)
                        try {
                            context.contentResolver.openInputStream(uri).use { input ->
                                requireNotNull(input) { "No se pudo abrir el archivo seleccionado." }
                                apkFile.outputStream().use { output -> ApkFileSafety.copyLimited(input, output) }
                            }
                        val packageInfo = context.packageManager.getPackageArchiveInfo(
                            apkFile.absolutePath,
                            PackageManager.GET_PERMISSIONS or if (android.os.Build.VERSION.SDK_INT >= 28) {
                                PackageManager.GET_SIGNING_CERTIFICATES
                            } else {
                                @Suppress("DEPRECATION")
                                PackageManager.GET_SIGNATURES
                            }
                        ) ?: error("El archivo no es un APK válido o está dañado.")
                        val appInfo = packageInfo.applicationInfo
                        appInfo?.sourceDir = apkFile.absolutePath
                        appInfo?.publicSourceDir = apkFile.absolutePath
                        val label = appInfo?.loadLabel(context.packageManager)?.toString()
                            ?: packageInfo.packageName
                        val architectures = ZipFile(apkFile).use { zip ->
                            val entries = zip.entries()
                            val names = mutableListOf<String>()
                            while (entries.hasMoreElements()) {
                                names.add(entries.nextElement().name)
                            }
                            com.jg.hub.core.ApkAbiParser.parse(names)
                        }
                        val featureFindings = com.jg.hub.core.ApkFeatureScanner.scan(apkFile)
                        val apiAnalysis = com.jg.hub.core.ApkApiReferenceScanner.scan(apkFile)
                        val callSiteAnalysis = com.jg.hub.core.ApkDexCallSiteScanner.scan(apkFile, apiAnalysis.knownRequirements)
                        val signatureBytes = if (android.os.Build.VERSION.SDK_INT >= 28) {
                            packageInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                        } else {
                            @Suppress("DEPRECATION")
                            packageInfo.signatures?.firstOrNull()?.toByteArray()
                        }
                        val certHash = signatureBytes?.let { bytes ->
                            MessageDigest.getInstance("SHA-256").digest(bytes)
                                .joinToString("") { "%02X".format(it) }
                        } ?: "No disponible"
                        ApkReport(
                            label = label,
                            packageName = packageInfo.packageName,
                            versionName = packageInfo.versionName ?: "No declarada",
                            versionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
                                packageInfo.longVersionCode
                            } else {
                                @Suppress("DEPRECATION")
                                packageInfo.versionCode.toLong()
                            },
                            minSdk = appInfo?.minSdkVersion ?: -1,
                            targetSdk = appInfo?.targetSdkVersion ?: -1,
                            permissions = packageInfo.requestedPermissions?.toList() ?: emptyList(),
                            architectures = architectures.toList().sorted(),
                            certificateSha256 = certHash,
                            featureFindings = featureFindings,
                            apiAnalysis = apiAnalysis,
                            callSiteAnalysis = callSiteAnalysis
                        )
                        } finally {
                            apkFile.delete()
                        }
                    }
                }
                result.onSuccess {
                    report = it
                    status = "Análisis completado. Los datos proceden del APK seleccionado."
                }.onFailure {
                    status = "No se pudo analizar: ${it.message ?: "error desconocido"}"
                }
                loading = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolHeader("Analizador APK", onBack)
        Text("El análisis se realiza en el dispositivo. No instala ni ejecuta el APK.")
        Text("El análisis trabaja directamente sobre el APK. No necesitas el proyecto fuente.")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Espacio de trabajo binario", style = MaterialTheme.typography.titleMedium)
                Text("Crea una copia privada del APK y extrae sus componentes con límites de seguridad. No sobrescribe el archivo original.")
                Button(
                    onClick = { workspacePicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                    enabled = !workspaceLoading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (workspaceLoading) "Preparando copia…" else "Preparar APK para modificación") }
                Text(workspaceStatus)
                workspaceReport?.let { prepared ->
                    Text("Entradas procesadas: ${prepared.entryCount}")
                    Text("Manifiesto: ${if (prepared.hasManifest) "presente" else "ausente"} · Recursos: ${if (prepared.hasResources) "presentes" else "no detectados"}")
                    Text("DEX: ${prepared.dexFiles.size} · Bibliotecas nativas: ${prepared.nativeLibraries.size}")
                    prepared.dexFiles.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    prepared.nativeLibraries.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Text("SHA-256 original: ${prepared.originalSha256}", style = MaterialTheme.typography.bodySmall)
                    Text("Carpeta privada: ${prepared.workspacePath}", style = MaterialTheme.typography.bodySmall)
                    prepared.warnings.forEach { Text("Aviso: $it", style = MaterialTheme.typography.bodySmall) }
                    Button(
                        onClick = {
                            scope.launch {
                                dexStructureLoading = true
                                dexStructureStatus = "Leyendo clases, métodos, instrucciones, cadenas e invocaciones DEX…"
                                dexStructureReport = null
                                val scanResult = withContext(Dispatchers.IO) {
                                    runCatching {
                                        com.jg.hub.core.ApkDexStructureScanner.scan(
                                            File(prepared.workspacePath, "original.apk")
                                        )
                                    }
                                }
                                scanResult.onSuccess {
                                    dexStructureReport = it
                                    dexStructureStatus = "Análisis estructural completado. Solo lectura; no se modificó el APK."
                                }.onFailure {
                                    dexStructureStatus = "No se pudo analizar el DEX: ${it.message ?: "error desconocido"}"
                                }
                                dexStructureLoading = false
                            }
                        },
                        enabled = !dexStructureLoading && prepared.dexFiles.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (dexStructureLoading) "Analizando estructura DEX…" else "Analizar estructura DEX")
                    }
                    Text(dexStructureStatus, style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = {
                            scope.launch {
                                universalAssessmentLoading = true
                                universalAssessment = null
                                universalAssessmentStatus = "Comprobando estructura, módulos, DEX, bibliotecas y requisitos de reconstrucción…"
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        com.jg.hub.core.ApkUniversalModificationPlanner.assess(
                                            apkFile = File(prepared.workspacePath, "original.apk"),
                                            workspace = prepared,
                                            dexReport = dexStructureReport,
                                            targetApi = selectedAndroidApi,
                                            deviceAbis = if (selectedDevice.startsWith("TV")) {
                                                listOf("armeabi-v7a")
                                            } else {
                                                android.os.Build.SUPPORTED_ABIS.toList()
                                            }
                                        )
                                    }
                                }
                                result.onSuccess {
                                    universalAssessment = it
                                    universalAssessmentStatus = "Evaluación universal completada. El APK original permanece intacto."
                                }.onFailure {
                                    universalAssessmentStatus = "No se pudo completar la evaluación: ${it.message ?: "error desconocido"}"
                                }
                                universalAssessmentLoading = false
                            }
                        },
                        enabled = !universalAssessmentLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (universalAssessmentLoading) "Evaluando APK…" else "Evaluación universal de edición")
                    }
                    Text(universalAssessmentStatus, style = MaterialTheme.typography.bodySmall)
                    universalAssessment?.let { assessment ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Informe universal de modificación", style = MaterialTheme.typography.titleMedium)
                                Text(if (assessment.inspectionComplete) "Inspección estructural completada" else "Inspección incompleta o con bloqueos")
                                Text("Entradas ZIP: ${assessment.entryCount} · DEX: ${assessment.dexCount}")
                                Text("SHA-256 original: ${assessment.apkSha256}", style = MaterialTheme.typography.bodySmall)
                                assessment.checks.forEach { check ->
                                    Text("${check.title}: ${check.status}", style = MaterialTheme.typography.titleSmall)
                                    Text(check.detail, style = MaterialTheme.typography.bodySmall)
                                }
                                if (assessment.blockers.isNotEmpty()) {
                                    Text("Bloqueos", style = MaterialTheme.typography.titleSmall)
                                    assessment.blockers.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                                }
                                if (assessment.warnings.isNotEmpty()) {
                                    Text("Limitaciones y advertencias", style = MaterialTheme.typography.titleSmall)
                                    assessment.warnings.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                                }
                                Text(
                                    "El motor acepta APK convencionales de distintas aplicaciones, pero no puede garantizar que toda app sea modificable. Esta evaluación no aplica parches: primero identifica los límites reales del paquete. Cualquier cambio requiere una nueva firma.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    dexStructureReport?.let { dex ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Estructura interna DEX", style = MaterialTheme.typography.titleMedium)
                                Text("DEX analizados: ${dex.dexFilesScanned} · Clases: ${dex.classCount}")
                                Text("Métodos: ${dex.methodCount} · Métodos con código: ${dex.methodsWithCode}")
                                Text("Instrucciones examinadas: ${dex.instructionCount} · Invocaciones: ${dex.invokeInstructionCount}")
                                Text("Métodos candidatos por indicios Premium/licencia: ${dex.candidates.size}")
                                Text("Los indicios de texto o nombres no prueban por sí solos que un método controle el acceso Premium.")
                                dex.candidates.take(100).forEach { candidate ->
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(candidate.classDescriptor, style = MaterialTheme.typography.titleSmall)
                                            Text("Método: ${candidate.methodName}${candidate.signature}")
                                            Text("DEX: ${candidate.dexFile} · registros: ${candidate.registerCount} · instrucciones: ${candidate.instructionCount}")
                                            Text("Flags: 0x${candidate.accessFlags.toString(16)}")
                                            candidate.matchReasons.forEach { Text("Indicio: $it", style = MaterialTheme.typography.bodySmall) }
                                            candidate.stringClues.forEach { Text("Cadena: $it", style = MaterialTheme.typography.bodySmall) }
                                            candidate.invokedMethods.forEach { Text("Invoca: $it", style = MaterialTheme.typography.bodySmall) }
                                            var previewExpanded by remember(candidate.dexFile + candidate.classDescriptor + candidate.methodName + candidate.signature) {
                                                mutableStateOf(false)
                                            }
                                            TextButton(onClick = { previewExpanded = !previewExpanded }) {
                                                Text(if (previewExpanded) "Ocultar instrucciones" else "Ver instrucciones DEX (${candidate.instructionPreview.size})")
                                            }
                                            if (previewExpanded) {
                                                candidate.instructionPreview.forEach { line ->
                                                    Text(line, style = MaterialTheme.typography.bodySmall)
                                                }
                                                if (candidate.instructionCount > candidate.instructionPreview.size) {
                                                    Text("Vista limitada a los primeros ${candidate.instructionPreview.size} pasos del método.")
                                                }
                                            }
                                        }
                                    }
                                }
                                if (dex.candidates.size > 100 || dex.candidatesTruncated) {
                                    Text("Se muestran hasta 100 candidatos; el informe limita el total para proteger memoria.")
                                }
                                dex.warnings.forEach { Text("Aviso: $it", style = MaterialTheme.typography.bodySmall) }
                                Text("Esta fase identifica métodos concretos para revisión. Todavía no aplica parches ni recompila el DEX.")
                            }
                        }
                    }
                    Text("Preparación completada; el original se conserva. El análisis DEX es de solo lectura y aún no modifica ni firma el APK.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("Comparar compatibilidad con:")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { selectedDevice = "TV TOKYO (Android 7)" }) {
                Text(if (selectedDevice.startsWith("TV")) "✓ TV TOKYO" else "TV TOKYO")
            }
            TextButton(onClick = { selectedDevice = "Redmi 12C (Android 14)" }) {
                Text(if (selectedDevice.startsWith("Redmi")) "✓ Redmi 12C" else "Redmi 12C")
            }
        }
        Button(
            onClick = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (loading) "Analizando…" else "Seleccionar APK") }
        Text(status)
        report?.let { apk ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(apk.label, style = MaterialTheme.typography.titleLarge)
                    Text("Paquete: ${apk.packageName}")
                    Text("Versión: ${apk.versionName} (código ${apk.versionCode})")

                    Text("SDK mínimo: ${apk.minSdk} · SDK objetivo: ${apk.targetSdk}")
                    val requestedRelease = ApkTargetCompatibility.releaseFor(selectedAndroidApi)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { androidVersionMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Android mínimo deseado: ${requestedRelease?.label ?: "Seleccionar versión"} (API $selectedAndroidApi)")
                        }
                        DropdownMenu(
                            expanded = androidVersionMenuExpanded,
                            onDismissRequest = { androidVersionMenuExpanded = false }
                        ) {
                            ApkTargetCompatibility.releases.forEach { release ->
                                DropdownMenuItem(
                                    text = { Text("${release.label} · API ${release.api}") },
                                    onClick = {
                                        selectedAndroidApi = release.api
                                        androidVersionMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    val targetPlan = ApkTargetCompatibility.evaluate(
                        declaredMinSdk = apk.minSdk,
                        declaredTargetSdk = apk.targetSdk,
                        desiredMinimumApi = selectedAndroidApi
                    )
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Evaluación del Android mínimo solicitado", style = MaterialTheme.typography.titleMedium)
                            Text(targetPlan.status)
                            Text(targetPlan.explanation)
                            Text(targetPlan.targetSdkExplanation)
                            Text(
                                if (targetPlan.installGatePassed) {
                                    "Resultado SDK: el requisito minSdk declarado permite instalar en esta versión."
                                } else {
                                    "Resultado SDK: el APK no permite instalar en esta versión sin modificarlo."
                                },
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                            )
                            Text("Este análisis no modifica el APK. Pasar el requisito minSdk no demuestra que todas las funciones sean compatibles.")
                        }
                    }

                    Button(
                        onClick = {
                            downgradePlan = com.jg.hub.core.ApkDowngradePlanner.create(
                                declaredMinSdk = apk.minSdk,
                                desiredApi = selectedAndroidApi,
                                knownRequirements = apk.apiAnalysis.knownRequirements,
                                nativeAbis = apk.architectures,
                                deviceAbis = if (selectedDevice.startsWith("TV")) {
                                    listOf("armeabi-v7a")
                                } else {
                                    android.os.Build.SUPPORTED_ABIS.toList()
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Ejecutar disminución de versión") }
                    downgradePlan?.let { plan ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Resultado de disminución de versión", style = MaterialTheme.typography.titleMedium)
                                Text(plan.status, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                Text(plan.summary)
                                Text("Bloqueos API conocidos: ${plan.apiBlockers.size}")
                                plan.apiBlockers.forEach { blocker ->
                                    Text("• ${blocker.owner.substringAfterLast('/').removeSuffix(";")}.${blocker.methodName}: API ${blocker.introducedApi} (${blocker.androidRelease})")
                                }
                                if (plan.apiBlockers.isEmpty()) {
                                    Text("No se encontraron bloqueos en el catálogo parcial de APIs.")
                                }
                                Text("Compatibilidad ABI: ${if (plan.abiCompatible == true) "coincide" else if (plan.abiCompatible == false) "no coincide" else "no verificable"}")
                                plan.actions.forEachIndexed { index, action ->
                                    Text("${index + 1}. $action")
                                }
                                Text(
                                    "No se modificó el APK. Este botón ejecuta el diagnóstico y prepara el plan; todavía no reconstruye ni firma el archivo. Para adaptar llamadas DEX de forma segura se necesita localizar sus métodos de uso y aplicar sustituciones verificadas; bajar únicamente minSdk podría producir cierres o errores al ejecutar.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    Text("Métodos de la aplicación que llaman APIs detectadas", style = MaterialTheme.typography.titleMedium)
                    Text("Llamadas localizadas dentro del DEX: ${apk.callSiteAnalysis.callSites.size}")
                    apk.callSiteAnalysis.callSites.forEach { call ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${call.callerClass.substringAfterLast('/').removeSuffix(";")}.${call.callerMethod}", style = MaterialTheme.typography.titleSmall)
                                Text("Llama a ${call.targetOwner.substringAfterLast('/').removeSuffix(";")}.${call.targetMethod}")
                                Text("Disponible desde API ${call.introducedApi} (${call.androidRelease})", style = MaterialTheme.typography.bodySmall)
                                Text("Firma: ${call.callerSignature}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    apk.callSiteAnalysis.warnings.forEach { warning ->
                        Text("Aviso de análisis de métodos: $warning", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Referencias a APIs Android detectadas", style = MaterialTheme.typography.titleMedium)
                    Text("DEX analizados: ${apk.apiAnalysis.scannedDexFiles} · Referencias de framework: ${apk.apiAnalysis.androidFrameworkMethodReferences}")
                    if (apk.apiAnalysis.knownRequirements.isEmpty()) {
                        Text("No se detectaron llamadas de la lista conocida de APIs con requisito superior. El catálogo es parcial y no demuestra compatibilidad total.")
                    } else {
                        val blockingApis = apk.apiAnalysis.knownRequirements.filter { it.introducedApi > selectedAndroidApi }
                        Text("Referencias conocidas que requieren una versión posterior: ${blockingApis.size} para el Android seleccionado.")
                        apk.apiAnalysis.knownRequirements.take(40).forEach { finding ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("${finding.owner.substringAfterLast('/').removeSuffix(";")}.${finding.methodName}", style = MaterialTheme.typography.titleSmall)
                                    Text("Disponible desde API ${finding.introducedApi} (${finding.androidRelease})")
                                    Text(if (finding.introducedApi > selectedAndroidApi) "Bloqueo potencial para el Android elegido." else "No bloquea por nivel de API seleccionado.")
                                    Text(finding.reason, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (apk.apiAnalysis.knownRequirements.size > 40) {
                            Text("Se muestran 40 de ${apk.apiAnalysis.knownRequirements.size} referencias conocidas.")
                        }
                    }
                    apk.apiAnalysis.warnings.forEach { warning ->
                        Text("Aviso: $warning", style = MaterialTheme.typography.bodySmall)
                    }
                    val isTv = selectedDevice.startsWith("TV")
                    val compatibility = ApkCompatibility.evaluate(
                        minSdk = apk.minSdk,
                        nativeAbis = apk.architectures,
                        deviceApi = if (isTv) 24 else android.os.Build.VERSION.SDK_INT,
                        supportedAbis = if (isTv) listOf("armeabi-v7a") else android.os.Build.SUPPORTED_ABIS.toList()
                    )
                    Text("Dispositivo evaluado: $selectedDevice", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text(
                        when (compatibility.compatible) {
                            true -> "Resultado parcial: compatible por SDK y ABI"
                            false -> "Resultado: incompatible por SDK o ABI"
                            null -> "Resultado: no verificable completamente"
                        }
                    )
                    Text(compatibility.sdkMessage)
                    Text(compatibility.abiMessage)
                    Text("Arquitecturas nativas detectadas: ${apk.architectures.ifEmpty { listOf("Ninguna") }.joinToString()}")
                    Text("SHA-256 del certificado: ${apk.certificateSha256}")
                    Text("Nota: esto no garantiza que la app funcione; no comprueba dependencias, servicios ni restricciones del fabricante.")
                }
            }
            Text("Permisos solicitados (${apk.permissions.size})", style = MaterialTheme.typography.titleMedium)
            apk.permissions.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            Text("Indicios de compras y funciones Premium", style = MaterialTheme.typography.titleMedium)
            if (apk.featureFindings.isEmpty()) {
                Text("No se encontraron indicadores conocidos. Esto no demuestra que el APK carezca de suscripciones.")
            } else {
                Text("Se encontraron ${apk.featureFindings.size} referencias de texto. Son indicios, no una identificación confirmada de funciones ejecutables.")
                apk.featureFindings.forEach { finding ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(finding.category, style = MaterialTheme.typography.titleSmall)
                            Text("Indicador: ${finding.keyword}", style = MaterialTheme.typography.bodySmall)
                            Text("Origen: ${finding.source}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Text("Este análisis no modifica ni desbloquea compras. La siguiente etapa será preparar modificaciones binarias controladas sobre una copia del APK; localizar un método no significa que ya se haya modificado.")
        }
    }
}

@Composable
fun TvToolsScreen(onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var ip by remember { mutableStateOf("192.168.0.5") }
    var port by remember { mutableStateOf("5555") }
    var packageName by remember { mutableStateOf("") }
    var generated by remember { mutableStateOf("") }
    var apkFolder by remember { mutableStateOf("/storage/emulated/0/Download") }
    var inventoryText by remember { mutableStateOf("") }
    var previousInventoryText by remember { mutableStateOf("") }
    var inventoryReport by remember { mutableStateOf("") }
    var inventoryCompareReport by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolHeader("Herramientas TV", onBack)
        Text("Genera comandos para ejecutarlos manualmente desde Termux. JG Hub no finge conectarse ni ejecuta ADB.")
        OutlinedTextField(ip, { ip = it }, label = { Text("IP de la TV") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(port, { port = it }, label = { Text("Puerto ADB") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(packageName, { packageName = it }, label = { Text("Paquete (para consultar detalles)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val endpoint = AdbCommandBuilder.endpoint(ip, port)
            generated = endpoint?.let { "adb connect $it" } ?: "IP o puerto inválido. Usa una IPv4 válida y un puerto entre 1 y 65535."
        }, modifier = Modifier.fillMaxWidth()) { Text("Generar conexión ADB") }
        Button(onClick = {
            val endpoint = AdbCommandBuilder.endpoint(ip, port)
            generated = endpoint?.let { "adb -s $it shell pm list packages -3 -f" }
                ?: "IP o puerto inválido. Usa una IPv4 válida y un puerto entre 1 y 65535."
        }, modifier = Modifier.fillMaxWidth()) { Text("Listar aplicaciones de usuario") }
        Button(onClick = {
            val endpoint = AdbCommandBuilder.endpoint(ip, port)
            val safePackage = AdbCommandBuilder.packageName(packageName)
            generated = when {
                endpoint == null -> "IP o puerto inválido."
                safePackage == null -> "Nombre de paquete inválido. Ejemplo: com.android.settings"
                else -> "adb -s $endpoint shell dumpsys package $safePackage"
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Consultar paquete") }
        Button(onClick = {
            val endpoint = AdbCommandBuilder.endpoint(ip, port)
            generated = endpoint?.let { "adb -s $it install -r \"/ruta/al/archivo.apk\"" }
                ?: "IP o puerto inválido."
        }, modifier = Modifier.fillMaxWidth()) { Text("Plantilla de instalación APK") }
        OutlinedTextField(
            apkFolder,
            { apkFolder = it },
            label = { Text("Carpeta con APK en el teléfono") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = {
            val endpoint = AdbCommandBuilder.endpoint(ip, port)
            val safeFolder = apkFolder.trim()
            val validFolder = safeFolder.matches(Regex("[A-Za-z0-9_./ -]+")) &&
                safeFolder.startsWith("/") && !safeFolder.contains("..")
            generated = when {
                endpoint == null -> "IP o puerto inválido."
                !validFolder -> "Ruta inválida. Usa una ruta absoluta sin símbolos de shell."
                else -> "find \"$safeFolder\" -type f -iname '*.apk' -print0 | while IFS= read -r -d '' apk; do adb -s $endpoint install -r \"\$apk\"; done"
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Generar instalación por lote") }
        Text("Importar inventario ADB")
        Text("Pega aquí la salida de pm list packages -f para analizarla localmente.")
        OutlinedTextField(
            inventoryText,
            { inventoryText = it },
            label = { Text("Resultado de ADB") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4
        )
        Button(onClick = {
            val packages = PackageInventoryParser.parse(inventoryText).sorted()
            inventoryReport = if (packages.isEmpty()) {
                "No se encontraron paquetes válidos. Comprueba que pegaste la salida de ADB."
            } else {
                "Paquetes detectados: " + packages.size + "\n" + packages.joinToString("\n")
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Analizar inventario pegado") }
        Text("Comparar dos inventarios")
        Text("Pega una captura anterior y la actual para detectar paquetes añadidos o desaparecidos.")
        OutlinedTextField(
            previousInventoryText,
            { previousInventoryText = it },
            label = { Text("Inventario anterior") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        Button(
            onClick = {
                val previous = PackageInventoryParser.parse(previousInventoryText)
                val current = PackageInventoryParser.parse(inventoryText)
                if (previous.isEmpty() || current.isEmpty()) {
                    inventoryCompareReport = "No se puede comparar: ambos inventarios deben contener paquetes válidos."
                } else {
                    val added = (current - previous).sorted()
                    val removed = (previous - current).sorted()
                    val unchanged = (current intersect previous).size
                    inventoryCompareReport = buildString {
                        appendLine("Inventario anterior: ${previous.size} paquetes")
                        appendLine("Inventario actual: ${current.size} paquetes")
                        appendLine("Sin cambios: $unchanged")
                        appendLine("Añadidos: ${added.size}")
                        if (added.isNotEmpty()) added.forEach { appendLine("+ $it") }
                        appendLine("Desaparecidos: ${removed.size}")
                        if (removed.isNotEmpty()) removed.forEach { appendLine("- $it") }
                    }.trim()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Comparar inventarios") }
        if (inventoryCompareReport.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(inventoryCompareReport)
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(inventoryCompareReport))
                    }) { Text("Copiar comparación") }
                }
            }
        }
        if (inventoryReport.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(inventoryReport)
                    TextButton(onClick = { clipboard.setText(AnnotatedString(inventoryReport)) }) {
                        Text("Copiar inventario procesado")
                    }
                }
            }
        }
        if (generated.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(generated)
                    TextButton(onClick = { clipboard.setText(AnnotatedString(generated)) }) {
                        Text("Copiar comando")
                    }
                }
            }
        }
    }
}

@Composable
fun PromptBuilderScreen(onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var project by remember { mutableStateOf("") }
    var task by remember { mutableStateOf("") }
    var files by remember { mutableStateOf("") }
    var constraints by remember { mutableStateOf("No modificar funciones ajenas al objetivo. No inventar archivos ni resultados. Mantener compatibilidad indicada.") }
    var error by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolHeader("Generador de prompts", onBack)
        Text("Crea instrucciones técnicas a partir del contexto que introduces. No envía datos a una IA.")
        OutlinedTextField(project, { project = it }, label = { Text("Proyecto y contexto") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(task, { task = it }, label = { Text("Objetivo exacto") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(files, { files = it }, label = { Text("Archivos involucrados") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(error, { error = it }, label = { Text("Error o comportamiento actual") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(constraints, { constraints = it }, label = { Text("Restricciones") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        Button(
            enabled = task.isNotBlank(),
            onClick = {
                prompt = """
Actúa como desarrollador Android senior.

PROYECTO Y CONTEXTO:
${project.ifBlank { "No especificado. Solicita el contexto imprescindible antes de cambiar código." }}

OBJETIVO EXACTO:
${task}

ARCHIVOS INVOLUCRADOS:
${files.ifBlank { "No especificados. Inspecciona el repositorio antes de asumir rutas." }}

ERROR / COMPORTAMIENTO ACTUAL:
${error.ifBlank { "No informado." }}

RESTRICCIONES:
${constraints}

REGLAS DE EJECUCIÓN:
1. Inspecciona el código existente antes de modificarlo.
2. No inventes archivos, APIs, resultados de pruebas ni funciones existentes.
3. Cambia solo lo necesario para cumplir el objetivo.
4. Conserva las funciones que no estén relacionadas.
5. Entrega el contenido completo de cada archivo modificado.
6. Compila y ejecuta pruebas; informa los resultados reales y los errores pendientes.
7. Si falta información crítica, pregunta antes de realizar cambios destructivos.
                """.trimIndent()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Generar prompt") }
        if (prompt.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(prompt)
                    TextButton(onClick = { clipboard.setText(AnnotatedString(prompt)) }) {
                        Text("Copiar prompt")
                    }
                }
            }
        }
    }
}


@Composable
fun TaskIssueScreen(database: HubDatabase, onBack: () -> Unit) {
    val tasks by database.taskDao().observeAll().collectAsState(initial = emptyList())
    val issues by database.foundIssueDao().observeAll().collectAsState(initial = emptyList())
    val projects by database.projectDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showingIssues by remember { mutableStateOf(false) }
    var projectMenuExpanded by remember { mutableStateOf(false) }
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("Normal") }
    var solution by remember { mutableStateOf("") }
    var editingTaskId by remember { mutableStateOf<Long?>(null) }
    var editingIssueId by remember { mutableStateOf<Long?>(null) }
    var issueSolutions by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }

    fun clearEditor() {
        title = ""
        description = ""
        priority = if (showingIssues) "Media" else "Normal"
        solution = ""
        selectedProjectId = null
        editingTaskId = null
        editingIssueId = null
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolHeader("Tareas y problemas", onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (showingIssues) clearEditor()
                showingIssues = false
            }) { Text("Tareas (${tasks.size})") }
            Button(onClick = {
                if (!showingIssues) clearEditor()
                showingIssues = true
            }) { Text("Problemas (${issues.size})") }
        }
        Text(
            when {
                showingIssues && editingIssueId != null -> "Editar problema"
                showingIssues -> "Registrar problema"
                editingTaskId != null -> "Editar tarea"
                else -> "Crear tarea"
            },
            style = MaterialTheme.typography.titleMedium
        )
        Box {
            Button(onClick = { projectMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(selectedProjectId?.let { id -> projects.firstOrNull { it.id == id }?.name } ?: "Sin proyecto asignado")
            }
            DropdownMenu(
                expanded = projectMenuExpanded,
                onDismissRequest = { projectMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Sin proyecto") },
                    onClick = { selectedProjectId = null; projectMenuExpanded = false }
                )
                projects.forEach { project ->
                    DropdownMenuItem(
                        text = { Text(project.name) },
                        onClick = { selectedProjectId = project.id; projectMenuExpanded = false }
                    )
                }
            }
        }
        OutlinedTextField(
            title,
            { title = it },
            label = { Text(if (showingIssues) "Problema" else "Tarea") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            description,
            { description = it },
            label = { Text("Descripción") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        OutlinedTextField(
            priority,
            { priority = it },
            label = {
                Text(if (showingIssues) "Gravedad: Crítica / Alta / Media / Baja" else "Prioridad: Alta / Normal / Baja")
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (showingIssues) {
            OutlinedTextField(
                solution,
                { solution = it },
                label = { Text("Solución aplicada o propuesta") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    scope.launch {
                        if (showingIssues) {
                            val existing = issues.firstOrNull { it.id == editingIssueId }
                            if (existing == null) {
                                database.foundIssueDao().insert(
                                    FoundIssueEntity(
                                        projectId = selectedProjectId,
                                        title = title.trim(),
                                        description = description.trim(),
                                        severity = priority.trim().ifBlank { "Media" },
                                        solution = solution.trim()
                                    )
                                )
                            } else {
                                database.foundIssueDao().update(
                                    existing.copy(
                                        projectId = selectedProjectId,
                                        title = title.trim(),
                                        description = description.trim(),
                                        severity = priority.trim().ifBlank { "Media" },
                                        solution = solution.trim(),
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        } else {
                            val existing = tasks.firstOrNull { it.id == editingTaskId }
                            if (existing == null) {
                                database.taskDao().insert(
                                    TaskEntity(
                                        projectId = selectedProjectId,
                                        title = title.trim(),
                                        description = description.trim(),
                                        priority = priority.trim().ifBlank { "Normal" }
                                    )
                                )
                            } else {
                                database.taskDao().update(
                                    existing.copy(
                                        projectId = selectedProjectId,
                                        title = title.trim(),
                                        description = description.trim(),
                                        priority = priority.trim().ifBlank { "Normal" },
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                        clearEditor()
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    when {
                        showingIssues && editingIssueId != null -> "Guardar problema"
                        showingIssues -> "Registrar problema"
                        editingTaskId != null -> "Guardar tarea"
                        else -> "Crear tarea"
                    }
                )
            }
            if (editingTaskId != null || editingIssueId != null) {
                TextButton(onClick = { clearEditor() }) { Text("Cancelar") }
            }
        }

        if (showingIssues) {
            Text("Problemas registrados", style = MaterialTheme.typography.titleLarge)
            issues.forEach { issue ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(issue.title, style = MaterialTheme.typography.titleMedium)
                        Text("Gravedad: ${issue.severity} · Estado: ${issue.status}")
                        projects.firstOrNull { it.id == issue.projectId }?.let { Text("Proyecto: ${it.name}") }
                        if (issue.description.isNotBlank()) Text(issue.description)
                        if (issue.solution.isNotBlank()) Text("Solución: ${issue.solution}")
                        OutlinedTextField(
                            value = issueSolutions[issue.id].orEmpty(),
                            onValueChange = { value -> issueSolutions = issueSolutions + (issue.id to value) },
                            label = { Text("Solución para ${issue.title}") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                title = issue.title
                                description = issue.description
                                priority = issue.severity
                                solution = issue.solution
                                selectedProjectId = issue.projectId
                                editingIssueId = issue.id
                            }) { Text("Editar") }
                            TextButton(onClick = {
                                scope.launch {
                                    val typedSolution = issueSolutions[issue.id]?.trim().orEmpty()
                                    val finalSolution = typedSolution.ifBlank { issue.solution }
                                    database.foundIssueDao().resolve(
                                        issue.id,
                                        if (issue.status == "Resuelto") "Abierto" else "Resuelto",
                                        finalSolution
                                    )
                                    issueSolutions = issueSolutions - issue.id
                                }
                            }) {
                                Text(if (issue.status == "Resuelto") "Reabrir" else "Resolver")
                            }
                            TextButton(onClick = {
                                scope.launch { database.foundIssueDao().deleteById(issue.id) }
                            }) { Text("Eliminar") }
                        }
                    }
                }
            }
        } else {
            Text("Tareas registradas", style = MaterialTheme.typography.titleLarge)
            tasks.forEach { task ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(task.title, style = MaterialTheme.typography.titleMedium)
                        Text("Prioridad: ${task.priority} · Estado: ${task.status}")
                        projects.firstOrNull { it.id == task.projectId }?.let { Text("Proyecto: ${it.name}") }
                        if (task.description.isNotBlank()) Text(task.description)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                title = task.title
                                description = task.description
                                priority = task.priority
                                selectedProjectId = task.projectId
                                editingTaskId = task.id
                            }) { Text("Editar") }
                            TextButton(onClick = {
                                scope.launch {
                                    database.taskDao().updateStatus(
                                        task.id,
                                        if (task.status == "Completada") "Pendiente" else "Completada"
                                    )
                                }
                            }) { Text(if (task.status == "Completada") "Reabrir" else "Completar") }
                            TextButton(onClick = {
                                scope.launch { database.taskDao().deleteById(task.id) }
                            }) { Text("Eliminar") }
                        }
                        if (task.status != "En curso" && task.status != "Completada") {
                            TextButton(onClick = {
                                scope.launch { database.taskDao().updateStatus(task.id, "En curso") }
                            }) { Text("Marcar en curso") }
                        }
                    }
                }
            }
        }
    }
}
