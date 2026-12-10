package com.jg.hub.core

object PackageInventoryParser {
    private val packagePattern = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    fun parse(rawText: String): Set<String> =
        rawText.lineSequence().mapNotNull { line ->
            val clean = line.trim()
            val candidate = when {
                clean.startsWith("package:") && clean.contains("=") ->
                    clean.substringAfter("=").trim()
                clean.startsWith("package:") ->
                    clean.removePrefix("package:").trim()
                else -> ""
            }
            candidate.takeIf { it.matches(packagePattern) }
        }.toSet()
}
