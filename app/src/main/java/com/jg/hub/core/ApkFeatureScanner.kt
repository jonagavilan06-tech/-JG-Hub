package com.jg.hub.core

import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

data class ApkFeatureFinding(
    val category: String,
    val keyword: String,
    val source: String
)

object ApkFeatureScanner {
    private const val MAX_ENTRY_BYTES = 20L * 1024L * 1024L
    private const val MAX_FINDINGS = 80

    private val indicators = linkedMapOf(
        "Facturación / compras" to listOf(
            "billingclient", "billingclientstate", "billingresponse",
            "purchaseupdatedlistener", "querypurchases", "launchbillingflow",
            "googleplaybilling", "com.android.billingclient"
        ),
        "Suscripciones" to listOf(
            "subscription", "subscriptions", "subscribe", "subscriptionoffer",
            "baseplanid", "offerid", "acknowledgesubscription"
        ),
        "Funciones Premium / Pro" to listOf(
            "premium", "ispro", "is_premium", "pro_feature", "premiumfeature",
            "premiumaccess", "unlockpro", "proversion", "upgrade"
        ),
        "Licencias / acceso" to listOf(
            "license", "licensing", "entitlement", "entitlements",
            "hasaccess", "islicensed", "purchase_token", "purchasetoken"
        )
    )

    private val textLikeEntry = Regex(
        "^(classes[0-9]*\\.dex|res/.*\\.(xml|json|txt|html|js)|assets/.*\\.(json|txt|xml|html|js))$",
        RegexOption.IGNORE_CASE
    )
    private val printableStrings = Regex("[A-Za-z0-9_.$:/-]{4,}")

    fun scan(apkFile: File): List<ApkFeatureFinding> {
        require(apkFile.isFile) { "El APK seleccionado no existe." }
        val findings = linkedMapOf<String, ApkFeatureFinding>()
        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements() && findings.size < MAX_FINDINGS) {
                val entry = entries.nextElement()
                if (!textLikeEntry.matches(entry.name)) continue
                if (entry.size < 0L || entry.size > MAX_ENTRY_BYTES) continue
                val bytes = zip.getInputStream(entry).use { input -> input.readBytes() }
                val content = bytes.toString(Charsets.UTF_8)
                printableStrings.findAll(content).forEach { match ->
                    val candidate = match.value
                    val normalized = candidate.lowercase(Locale.ROOT)
                    indicators.forEach { (category, keywords) ->
                        val keyword = keywords.firstOrNull { normalized.contains(it) }
                        if (keyword != null && findings.size < MAX_FINDINGS) {
                            val key = "$category|$keyword|\u0024{entry.name}"
                            findings.putIfAbsent(key, ApkFeatureFinding(category, keyword, entry.name))
                        }
                    }
                }
            }
        }
        return findings.values.toList()
    }
}
