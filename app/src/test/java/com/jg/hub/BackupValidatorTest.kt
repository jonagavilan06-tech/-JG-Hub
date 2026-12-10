package com.jg.hub

import com.jg.hub.core.BackupValidator
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupValidatorTest {
    private fun validBackup(): JSONObject = JSONObject()
        .put("format", "jg-hub-backup")
        .put("schemaVersion", 1)
        .put("projects", JSONArray())
        .put("tasks", JSONArray())
        .put("issues", JSONArray())
        .put("technicalRecords", JSONArray())
        .put("notes", JSONArray())

    @Test
    fun acceptsBackupWithEmptyCollections() {
        BackupValidator.validate(validBackup())
    }

    @Test
    fun acceptsBackupWithValidProjectReferences() {
        val root = validBackup()
        root.getJSONArray("projects").put(JSONObject().put("id", 1).put("name", "Proyecto"))
        root.getJSONArray("tasks").put(
            JSONObject().put("id", 2).put("title", "Tarea").put("projectId", 1)
        )
        root.getJSONArray("notes").put(
            JSONObject().put("id", 3).put("title", "Nota").put("projectId", JSONObject.NULL)
        )

        BackupValidator.validate(root)
    }

    @Test
    fun rejectsUnknownBackupFormat() {
        val root = validBackup().put("format", "otro-formato")
        assertRejected(root, "no pertenece")
    }

    @Test
    fun rejectsUnsupportedSchemaVersion() {
        val root = validBackup().put("schemaVersion", 2)
        assertRejected(root, "no compatible")
    }

    @Test
    fun rejectsMissingRequiredCollection() {
        val root = validBackup()
        root.remove("technicalRecords")
        assertRejected(root, "historial técnico")
    }

    @Test
    fun rejectsDuplicateProjectIds() {
        val root = validBackup()
        root.getJSONArray("projects")
            .put(JSONObject().put("id", 1).put("name", "Uno"))
            .put(JSONObject().put("id", 1).put("name", "Dos"))
        assertRejected(root, "duplicados")
    }

    @Test
    fun rejectsItemsWithoutPositiveIds() {
        val root = validBackup()
        root.getJSONArray("tasks").put(JSONObject().put("id", 0).put("title", "Tarea"))
        assertRejected(root, "Identificador")
    }

    @Test
    fun rejectsBlankRequiredNames() {
        val root = validBackup()
        root.getJSONArray("projects").put(JSONObject().put("id", 1).put("name", "  "))
        assertRejected(root, "sin name")
    }

    @Test
    fun rejectsReferencesToMissingProjects() {
        val root = validBackup()
        root.getJSONArray("tasks").put(
            JSONObject().put("id", 1).put("title", "Tarea").put("projectId", 99)
        )
        assertRejected(root, "referencia a proyecto")
    }

    @Test
    fun rejectsMissingProjectReferencesInAllLinkedCollections() {
        val linkedCollections = listOf(
            "tasks" to JSONObject().put("id", 1).put("title", "Tarea").put("projectId", 99),
            "issues" to JSONObject().put("id", 2).put("title", "Problema").put("projectId", 99),
            "technicalRecords" to JSONObject().put("id", 3).put("title", "Registro").put("projectId", 99),
            "notes" to JSONObject().put("id", 4).put("title", "Nota").put("projectId", 99)
        )

        linkedCollections.forEach { (collection, item) ->
            val root = validBackup()
            root.getJSONArray(collection).put(item)
            assertRejected(root, "referencia a proyecto")
        }
    }

    @Test
    fun rejectsBlankTitlesInLinkedCollections() {
        val cases = listOf(
            "tasks" to JSONObject().put("id", 1).put("title", " "),
            "issues" to JSONObject().put("id", 2).put("title", ""),
            "technicalRecords" to JSONObject().put("id", 3).put("title", "  "),
            "notes" to JSONObject().put("id", 4).put("title", "")
        )

        cases.forEach { (collection, item) ->
            val root = validBackup()
            root.getJSONArray(collection).put(item)
            assertRejected(root, "sin title")
        }
    }

    @Test
    fun rejectsMalformedProjectReference() {
        val root = validBackup()
        root.getJSONArray("projects").put(JSONObject().put("id", 1).put("name", "Proyecto"))
        root.getJSONArray("tasks").put(
            JSONObject().put("id", 2).put("title", "Tarea").put("projectId", "no-es-un-id")
        )
        assertRejected(root, "referencia a proyecto")
    }

    @Test
    fun rejectsNonObjectItemsInsideCollections() {
        val root = validBackup()
        root.getJSONArray("notes").put("nota inválida")
        assertRejected(root, "Elemento inválido")
    }

    private fun assertRejected(root: JSONObject, expectedMessage: String) {
        try {
            BackupValidator.validate(root)
            throw AssertionError("Se esperaba que la copia fuera rechazada.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains(expectedMessage))
        }
    }
}
