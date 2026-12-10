package com.jg.hub.core

import org.json.JSONArray
import org.json.JSONObject

object BackupValidator {
    fun validate(root: JSONObject) {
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
}

fun JSONObject.optNullableLong(name: String): Long? =
    if (isNull(name) || !has(name)) null else optLong(name)
