package com.jg.hub.core

import java.io.File
import java.io.InputStream
import java.util.LinkedHashMap
import java.util.Locale
import java.util.zip.ZipFile

data class ApkFeatureFinding(
    val category: String,
    val keyword: String,
    val source: String
)

object ApkFeatureScanner {
    private const val MAX_ENTRY_BYTES = 32L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 48L * 1024L * 1024L
    private const val MAX_ENTRIES = 96
    private const val BUFFER_SIZE = 32 * 1024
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
    private val allKeywords = indicators.values.flatten().distinct()
    private val textLikeEntry = Regex(
        "^(classes[0-9]*\\.dex|res/.*\\.(xml|json|txt|html|js)|assets/.*\\.(json|txt|xml|html|js))$",
        RegexOption.IGNORE_CASE
    )

    fun scan(apkFile: File): List<ApkFeatureFinding> {
        require(apkFile.isFile) { "El APK seleccionado no existe." }
        val findings = LinkedHashMap<String, ApkFeatureFinding>()
        var totalBytes = 0L
        var entriesScanned = 0

        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements() &&
                findings.size < MAX_FINDINGS &&
                entriesScanned < MAX_ENTRIES &&
                totalBytes < MAX_TOTAL_BYTES
            ) {
                val entry = entries.nextElement()
                if (!textLikeEntry.matches(entry.name)) continue
                if (entry.size <= 0L || entry.size > MAX_ENTRY_BYTES) continue

                val allowed = minOf(MAX_ENTRY_BYTES, MAX_TOTAL_BYTES - totalBytes)
                val foundInEntry = LinkedHashMap<String, String>()
                val bytesRead = zip.getInputStream(entry).use { input ->
                    scanStream(input, allowed) { keyword ->
                        foundInEntry.putIfAbsent(keyword, keyword)
                    }
                }
                totalBytes += bytesRead
                entriesScanned++

                foundInEntry.keys.forEach { keyword ->
                    val category = indicators.entries.firstOrNull { item ->
                        item.value.contains(keyword)
                    }?.key ?: return@forEach
                    val key = category + "|" + keyword + "|" + entry.name
                    findings.putIfAbsent(key, ApkFeatureFinding(category, keyword, entry.name))
                }
            }
        }
        return findings.values.toList()
    }

    private fun scanStream(
        input: InputStream,
        maxBytes: Long,
        onKeyword: (String) -> Unit
    ): Long {
        val buffer = ByteArray(BUFFER_SIZE)
        val overlap = (allKeywords.maxOfOrNull { it.length } ?: 1) - 1
        var tail = ""
        var total = 0L
        val found = HashSet<String>()

        while (total < maxBytes) {
            val allowed = minOf(buffer.size.toLong(), maxBytes - total).toInt()
            val count = input.read(buffer, 0, allowed)
            if (count < 0) break
            if (count == 0) continue
            total += count

            val chunk = String(buffer, 0, count, Charsets.ISO_8859_1).lowercase(Locale.ROOT)
            val searchable = tail + chunk
            allKeywords.forEach { keyword ->
                if (keyword !in found && searchable.contains(keyword)) {
                    found += keyword
                    onKeyword(keyword)
                }
            }
            tail = if (searchable.length > overlap) searchable.takeLast(overlap) else searchable
            if (found.size == allKeywords.size) break
        }
        return total
    }
}
