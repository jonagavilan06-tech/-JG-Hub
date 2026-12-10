package com.jg.hub.core

data class AndroidRelease(
    val api: Int,
    val label: String
)

data class ApkTargetPlan(
    val desiredApi: Int,
    val status: String,
    val explanation: String,
    val targetSdkExplanation: String,
    val installGatePassed: Boolean
)

object ApkTargetCompatibility {
    val releases = listOf(
        AndroidRelease(21, "Android 5.0 Lollipop"),
        AndroidRelease(22, "Android 5.1 Lollipop"),
        AndroidRelease(23, "Android 6.0 Marshmallow"),
        AndroidRelease(24, "Android 7.0 Nougat"),
        AndroidRelease(25, "Android 7.1 Nougat"),
        AndroidRelease(26, "Android 8.0 Oreo"),
        AndroidRelease(27, "Android 8.1 Oreo"),
        AndroidRelease(28, "Android 9 Pie"),
        AndroidRelease(29, "Android 10"),
        AndroidRelease(30, "Android 11"),
        AndroidRelease(31, "Android 12"),
        AndroidRelease(32, "Android 12L"),
        AndroidRelease(33, "Android 13"),
        AndroidRelease(34, "Android 14"),
        AndroidRelease(35, "Android 15"),
        AndroidRelease(36, "Android 16")
    )

    fun releaseFor(api: Int): AndroidRelease? = releases.firstOrNull { it.api == api }

    fun evaluate(
        declaredMinSdk: Int,
        declaredTargetSdk: Int,
        desiredMinimumApi: Int
    ): ApkTargetPlan {
        val release = releaseFor(desiredMinimumApi)
        val installGatePassed = declaredMinSdk >= 0 && desiredMinimumApi >= declaredMinSdk

        val status = when {
            release == null -> "Versión Android no reconocida."
            declaredMinSdk < 0 -> "No se pudo leer el SDK mínimo del APK."
            installGatePassed -> "El SDK mínimo declarado no bloquea esta versión."
            else -> "El SDK mínimo declarado bloquea esta versión."
        }

        val explanation = when {
            release == null ->
                "Selecciona una versión Android incluida en la lista."
            declaredMinSdk < 0 ->
                "No es seguro proponer una adaptación sin conocer el minSdk real del manifiesto."
            installGatePassed ->
                "El APK declara minSdk $declaredMinSdk y se está evaluando API $desiredMinimumApi (${release.label}). Esto solo supera el control de versión mínima; aún deben revisarse APIs usadas, recursos, bibliotecas nativas y dependencias."
            else ->
                "El APK declara minSdk $declaredMinSdk, superior a API $desiredMinimumApi. Para soportar ${release.label} habría que revisar y posiblemente reducir el minSdk, adaptar llamadas a APIs posteriores, recursos y dependencias. Cambiar solo el manifiesto no es una adaptación segura."
        }

        val targetExplanation = when {
            declaredTargetSdk < 0 ->
                "SDK objetivo: no disponible. El targetSdk no determina por sí solo la versión Android máxima compatible."
            else ->
                "SDK objetivo actual: $declaredTargetSdk. targetSdk declara el nivel de comportamiento al que apunta la app; no es el Android máximo compatible ni reemplaza el análisis de APIs."
        }

        return ApkTargetPlan(
            desiredApi = desiredMinimumApi,
            status = status,
            explanation = explanation,
            targetSdkExplanation = targetExplanation,
            installGatePassed = installGatePassed
        )
    }
}
