package com.jg.hub.core

data class ApkDowngradePlan(
    val status: String,
    val summary: String,
    val apiBlockers: List<ApkKnownApiRequirement>,
    val abiCompatible: Boolean?,
    val actions: List<String>
)

object ApkDowngradePlanner {
    fun create(
        declaredMinSdk: Int,
        desiredApi: Int,
        knownRequirements: List<ApkKnownApiRequirement>,
        nativeAbis: List<String>,
        deviceAbis: List<String>
    ): ApkDowngradePlan {
        require(desiredApi >= 1) { "La API Android deseada no es válida." }
        val blockers = knownRequirements
            .filter { it.introducedApi > desiredApi }
            .distinctBy { "${it.owner}#${it.methodName}#${it.introducedApi}" }
            .sortedBy { it.introducedApi }
        val abiCompatible = when {
            nativeAbis.isEmpty() -> true
            deviceAbis.isEmpty() -> null
            else -> nativeAbis.any { it in deviceAbis }
        }
        val needsMinSdkChange = declaredMinSdk > desiredApi
        val actions = buildList {
            if (needsMinSdkChange) {
                add("Revisar el manifiesto: minSdk actual $declaredMinSdk; objetivo API $desiredApi.")
            } else {
                add("El minSdk declarado no supera la API objetivo; no hace falta reducir ese valor.")
            }
            if (blockers.isNotEmpty()) {
                add("Localizar cada referencia incompatible en el método que la invoca y comprobar si está protegida por una comprobación de versión.")
                add("Sustituir las APIs incompatibles por alternativas API $desiredApi o protegerlas con Build.VERSION.SDK_INT, cuando sea técnicamente correcto.")
            } else {
                add("Ampliar el catálogo de APIs y revisar todas las dependencias; el catálogo actual no es exhaustivo.")
            }
            if (abiCompatible == false) {
                add("Reconstruir o incorporar bibliotecas nativas para una ABI admitida por el dispositivo.")
            }
            add("Revisar dependencias, recursos, permisos y componentes del manifiesto.")
            add("Reconstruir desde el proyecto fuente, firmar con una clave propia y verificar instalación y ejecución en el Android objetivo.")
        }
        val status = when {
            declaredMinSdk < 0 -> "No se puede preparar la reducción: minSdk no pudo leerse."
            abiCompatible == false -> "Reducción bloqueada: no hay ABI nativa compatible."
            needsMinSdkChange || blockers.isNotEmpty() -> "Adaptación necesaria antes de generar una APK compatible."
            else -> "Sin bloqueos conocidos en este análisis; compatibilidad todavía no demostrada."
        }
        val summary = buildString {
            if (needsMinSdkChange) {
                append("La APK declara minSdk $declaredMinSdk y se desea API $desiredApi. ")
            } else {
                append("El minSdk declarado no bloquea API $desiredApi. ")
            }
            append("Se detectaron ${blockers.size} referencias conocidas posteriores a la API seleccionada. ")
            append("El análisis estático no demuestra que esas llamadas se ejecuten ni localiza todavía el método llamador. ")
            append("La modificación segura de una app propia debe realizarse desde su proyecto fuente; cambiar solo el manifiesto no adapta el código.")
        }
        return ApkDowngradePlan(status, summary, blockers, abiCompatible, actions)
    }
}
