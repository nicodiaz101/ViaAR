package com.moovar.android.core.network.update

object VersionComparator {

    fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val latest = parseVersion(latestRaw) ?: return false
        val current = parseVersion(currentRaw) ?: return false

        val maxLength = maxOf(latest.parts.size, current.parts.size)
        for (i in 0 until maxLength) {
            val l = latest.parts.getOrElse(i) { 0 }
            val c = current.parts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }

        return !latest.hasPrerelease && current.hasPrerelease
    }

    internal fun normalizeVersionName(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    private data class ParsedVersion(
        val parts: List<Int>,
        val hasPrerelease: Boolean
    )

    private fun parseVersion(raw: String): ParsedVersion? {
        val cleaned = normalizeVersionName(raw)
        if (cleaned.isEmpty()) return null

        val withoutBuild = cleaned.substringBefore("+")
        if (withoutBuild.isEmpty()) return null

        val hasPrerelease = withoutBuild.contains("-")
        val numericPart = withoutBuild.substringBefore("-")
        if (numericPart.isEmpty()) return null

        val segments = numericPart.split(".")
        val parsedParts = mutableListOf<Int>()
        for (segment in segments) {
            if (segment.isEmpty() || !segment.all { it.isDigit() }) return null
            val number = segment.toIntOrNull() ?: return null
            if (number < 0) return null
            parsedParts.add(number)
        }

        return ParsedVersion(parts = parsedParts, hasPrerelease = hasPrerelease)
    }
}
