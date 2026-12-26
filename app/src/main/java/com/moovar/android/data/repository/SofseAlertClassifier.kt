package com.moovar.android.data.repository

import java.time.LocalDate

internal object SofseAlertClassifier {

    private val DATE_REGEX = Regex("""\b(\d{1,2})/(\d{1,2})\b""")
    private val SPANISH_MONTH_DATE_REGEX = Regex(
        """(?i)\b(\d{1,2})\s+de\s+(enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre)\b"""
    )
    private val HASTA_REGEX = Regex(
        """(?i)hasta\s+el\s+(?:lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo)?\s*\d{1,2}(?:/\d{1,2}|\s+de\s+(?:enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre))"""
    )
    private val RANGE_START_REGEX = Regex(
        """(?i)\b(?:desde(?:\s+el)?|del?)\s+(?:lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo)?\s*\d{1,2}(?:/\d{1,2}|\s+de\s+(?:enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre))"""
    )
    private val BRANCH_PAIR_REGEX = Regex(
        """(?i)\b(?:servicio|trenes?)\s+[a-záéíóúñ.]+(?:\s+[a-záéíóúñ.]+){0,2}\s*-\s*[a-záéíóúñ.]+"""
    )

    private val SPANISH_MONTHS = mapOf(
        "enero" to 1,
        "febrero" to 2,
        "marzo" to 3,
        "abril" to 4,
        "mayo" to 5,
        "junio" to 6,
        "julio" to 7,
        "agosto" to 8,
        "septiembre" to 9,
        "setiembre" to 9,
        "octubre" to 10,
        "noviembre" to 11,
        "diciembre" to 12
    )

    private val RELATIVE_FUTURE_MARKERS = listOf(
        "próximo fin de semana",
        "proximo fin de semana",
        "a partir de mañana",
        "desde mañana",
        "desde manana",
        "a partir de manana"
    )

    private val FUTURE_ANNOUNCEMENT_PHRASES = listOf(
        "estará interrumpid",
        "estara interrumpid",
        "estarán interrumpid",
        "estaran interrumpid",
        "se verá interrumpid",
        "se vera interrumpid",
        "se interrumpirá",
        "se interrumpira",
        "estará suspendid",
        "estara suspendid",
        "estarán suspendid",
        "estaran suspendid",
        "el próximo ",
        "el proximo ",
        "a partir del próximo",
        "a partir del proximo"
    )

    fun isCudAlert(content: String): Boolean {
        val clean = content.replace('\u00A0', ' ')
        return clean.contains("CUD", ignoreCase = true) || clean.contains("discapacidad", ignoreCase = true)
    }

    fun parseVigenciaDate(vigencia: String?): LocalDate? {
        if (vigencia.isNullOrBlank() || vigencia.length < 10) return null
        return try {
            LocalDate.parse(vigencia.substring(0, 10))
        } catch (_: Exception) {
            null
        }
    }

    fun extractDates(
        content: String,
        today: LocalDate,
        vigenciaHasta: LocalDate? = null
    ): List<LocalDate> {
        val clean = content.replace('\u00A0', ' ')
        val results = mutableListOf<LocalDate>()

        for (match in DATE_REGEX.findAll(clean)) {
            val day = match.groupValues[1].toIntOrNull() ?: continue
            val month = match.groupValues[2].toIntOrNull() ?: continue
            resolveDateYear(day, month, today, vigenciaHasta)?.let { results.add(it) }
        }

        for (match in SPANISH_MONTH_DATE_REGEX.findAll(clean)) {
            val day = match.groupValues[1].toIntOrNull() ?: continue
            val month = SPANISH_MONTHS[match.groupValues[2].lowercase()] ?: continue
            resolveDateYear(day, month, today, vigenciaHasta)?.let { results.add(it) }
        }

        return results
    }

    private fun resolveDateYear(
        day: Int,
        month: Int,
        today: LocalDate,
        vigenciaHasta: LocalDate?
    ): LocalDate? {
        val sameYear = try {
            LocalDate.of(today.year, month, day)
        } catch (_: Exception) {
            null
        }
        val nextYear = try {
            LocalDate.of(today.year + 1, month, day)
        } catch (_: Exception) {
            null
        }

        if (sameYear == null && nextYear == null) return null
        if (sameYear == null) return nextYear

        if (nextYear != null) {
            val farPastThisYear = sameYear.isBefore(today.minusDays(60)) &&
                (!nextYear.isAfter(today.plusDays(180)) || (vigenciaHasta != null && !nextYear.isAfter(vigenciaHasta)))
            val spansIntoNextYearVigencia = vigenciaHasta != null &&
                vigenciaHasta.year > today.year &&
                sameYear.isBefore(today.minusDays(30)) &&
                !nextYear.isAfter(vigenciaHasta)

            if (farPastThisYear || spansIntoNextYearVigencia) {
                return nextYear
            }
        }

        return sameYear
    }

    fun isFutureAlert(
        content: String,
        today: LocalDate,
        vigenciaHasta: LocalDate? = null,
        @Suppress("UNUSED_PARAMETER") criticidadOrden: Int? = null
    ): Boolean {
        val clean = content.replace('\u00A0', ' ').trim()
        val lower = clean.lowercase()

        if (RELATIVE_FUTURE_MARKERS.any { lower.contains(it) }) {
            return true
        }

        val parsedDates = extractDates(clean, today, vigenciaHasta)
        if (parsedDates.isNotEmpty()) {
            val hasHastaEl = HASTA_REGEX.containsMatchIn(lower)
            val hasRangeStart = RANGE_START_REGEX.containsMatchIn(lower)
            if (hasHastaEl && (parsedDates.size == 1 || !hasRangeStart)) {
                return false
            }
            return parsedDates.all { it.isAfter(today) }
        }

        return FUTURE_ANNOUNCEMENT_PHRASES.any { lower.contains(it) }
    }

    fun isHolidayScheduleAlert(
        content: String,
        today: LocalDate,
        vigenciaHasta: LocalDate? = null
    ): Boolean {
        if (isCudAlert(content)) return false

        val clean = content.replace('\u00A0', ' ').trim()
        val lower = clean.lowercase()
        val mentionsHoliday = lower.contains("feriado") || lower.contains("feriados")
        val mentionsSunday = lower.contains("domingo") || lower.contains("domingos")
        val mentionsSchedule = lower.contains("cronograma") || lower.contains("horario") ||
            lower.contains("itinerario") || lower.contains("diagrama") || lower.contains("esquema")

        val matchesHolidayPhrasing = lower.contains("cronograma de domingo") || lower.contains("horario de domingo") ||
            lower.contains("horarios de domingo") || lower.contains("horarios de domingos") ||
            lower.contains("itinerario de domingo") || lower.contains("diagrama de domingo") ||
            lower.contains("diagrama de domingos") || lower.contains("itinerario de domingos") ||
            lower.contains("domingos y feriados") || lower.contains("domingo y feriados") ||
            lower.contains("domingos y feriado") || lower.contains("cronograma de feriado") ||
            lower.contains("cronograma por feriado") || lower.contains("horarios de feriado") ||
            lower.contains("horarios por feriado") || (mentionsHoliday && (mentionsSchedule || mentionsSunday))

        if (!matchesHolidayPhrasing) return false

        val parsedDates = extractDates(clean, today, vigenciaHasta)
        if (parsedDates.isNotEmpty() && parsedDates.all { it.isBefore(today) }) {
            return false
        }

        return true
    }

    fun isBranchScopedLineAlert(content: String, ramalCount: Int): Boolean {
        if (ramalCount <= 1) return false
        val lower = content.replace('\u00A0', ' ').lowercase()
        val mentionsOtherBranchesOk = lower.contains("circularán con recorrido completo") ||
            lower.contains("circularan con recorrido completo") ||
            lower.contains("circulan con recorrido completo") ||
            lower.contains("circulan con normalidad") ||
            lower.contains("circularán con normalidad") ||
            lower.contains("circularan con normalidad") ||
            lower.contains("el resto de los ramales") ||
            lower.contains("los demás ramales") ||
            lower.contains("los demas ramales")
        val mentionsSpecificBranch = lower.contains("el ramal ") ||
            lower.contains("del ramal ") ||
            BRANCH_PAIR_REGEX.containsMatchIn(lower)
        return mentionsOtherBranchesOk || mentionsSpecificBranch
    }
}
