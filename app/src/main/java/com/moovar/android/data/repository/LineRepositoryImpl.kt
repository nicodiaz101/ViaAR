package com.moovar.android.data.repository

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll


import android.util.Log
import com.moovar.android.core.common.Result
import com.moovar.android.core.database.DatabaseSeeder
import com.moovar.android.core.database.dao.BranchDao
import com.moovar.android.core.database.dao.LineDao
import com.moovar.android.core.database.entity.LineEntity
import com.moovar.android.core.domain.model.Branch
import com.moovar.android.core.domain.model.Line
import com.moovar.android.core.domain.model.LineStatus
import com.moovar.android.core.domain.model.NetworkType
import com.moovar.android.core.domain.repository.LineRepository
import com.moovar.android.core.network.sofse.api.SofseApiService
import com.moovar.android.core.network.sofse.dto.RamalDto
import com.moovar.android.core.network.sofse.dto.SofseAlertaDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LineRepositoryImpl @Inject constructor(
    private val lineDao: LineDao,
    private val branchDao: BranchDao,
    private val sofseApiService: SofseApiService,
    private val databaseSeeder: DatabaseSeeder
) : LineRepository {

    companion object {
        private const val TAG = "LineRepositoryImpl"
        private val ARGENTINA_ZONE = ZoneId.of("America/Argentina/Buenos_Aires")

        private val GERENCIA_TO_LINE = mapOf(
            11 to "roca",
            1 to "sarmiento",
            5 to "mitre",
            31 to "san_martin",
            21 to "belgrano_sur",
            41 to "tren_costa"
        )
        private val HIDDEN_LINE_IDS = setOf("belgrano_norte", "urquiza")

        private val SINGLE_SERVICE_REGEX = Regex("""(?i)el tren de las?\s*(\d{1,2}):(\d{2})""")
    }

    var clock: java.time.Clock = java.time.Clock.system(ARGENTINA_ZONE)
    var minRefreshIntervalMs: Long = 60_000L

    private val refreshMutex = Mutex()
    @Volatile
    private var lastRefreshAtMs: Long = 0L

    private enum class AlertCategory {
        INTERRUPTED,
        LIMITED_ROUTE,
        CANCELLED,
        DELAY,
        HOLIDAY_SCHEDULE,
        FUTURE_SCHEDULED,
        INFO_WORKS,
        IGNORED
    }

    override fun observeLines(): Flow<Result<List<Line>>> = flow {
        emit(Result.Loading)
        lineDao.observeAll().collect { entities ->
            if (entities.isEmpty()) {
                databaseSeeder.seedInitialData()
            }
            val allBranches = branchDao.getAll().groupBy { it.lineId }
            val lines = entities
                .filterNot { it.id in HIDDEN_LINE_IDS }
                .map { entity ->
                    val branches = allBranches[entity.id].orEmpty().map { b ->
                        Branch(
                            id = b.id,
                            lineId = b.lineId,
                            name = b.name,
                            originTerminus = b.originTerminus,
                            destinationTerminus = b.destinationTerminus
                        )
                    }
                    Line(
                        id = entity.id,
                        name = entity.name,
                        networkType = if (entity.networkType == com.moovar.android.core.database.entity.NetworkType.SUBTE) NetworkType.SUBTE else NetworkType.TREN,
                        colorHex = entity.colorHex,
                        status = mapStatus(entity.status),
                        statusMessage = entity.statusMessage,
                        branches = branches
                    )
                }
            emit(Result.Success(lines))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun refreshLines() = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val nowMs = clock.millis()
            if (lastRefreshAtMs > 0L && (nowMs - lastRefreshAtMs) < minRefreshIntervalMs) {
                return@withLock
            }

            try {
                val gerencias = try {
                    sofseApiService.getGerencias()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to get SOFSE gerencias: ${e.message}")
                    emptyList()
                }

                if (gerencias.isEmpty()) return@withLock

                val gerenciaMap = gerencias.associateBy { it.id }

                // Get existing line entities to preserve names, colors, and order
                val existing = lineDao.getAll()
                if (existing.isEmpty()) return@withLock

                val updated = coroutineScope {
                    existing.map { entity ->
                        async {
                            if (entity.id in HIDDEN_LINE_IDS) {
                                return@async entity
                            }

                            val gerenciaId = GERENCIA_TO_LINE.entries.firstOrNull { it.value == entity.id }?.key
                            if (gerenciaId != null) {
                                val gerencia = gerenciaMap[gerenciaId]
                                if (gerencia != null) {
                                    val ramales = try {
                                        sofseApiService.getRamales(idGerencia = gerencia.id)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Failed to get ramales for gerencia $gerenciaId: ${e.message}")
                                        null // Return null on error instead of emptyList
                                    }

                                    if (ramales == null) {
                                        // On network error, retain existing status instead of declaring it NORMAL
                                        entity
                                    } else {
                                        val lineAlerts = gerencia.alerta.filterNot { SofseAlertClassifier.isCudAlert(it.contenido) }
                                        val (newStatus, newMsg) = evaluateLine(ramales, lineAlerts)

                                        entity.copy(
                                            status = newStatus,
                                            statusMessage = newMsg,
                                            lastUpdatedAt = clock.millis()
                                        )
                                    }
                                } else {
                                    entity
                                }
                            } else {
                                entity
                            }
                        }
                    }.awaitAll()
                }

                lineDao.upsertAll(updated)
                lastRefreshAtMs = clock.millis()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error refreshing lines: ${e.message}", e)
            }
        }
    }

    private fun evaluateLine(
        ramales: List<RamalDto>,
        lineAlerts: List<SofseAlertaDto>
    ): Pair<com.moovar.android.core.database.entity.LineStatus, String> {
        val ramalCats = ramales.map { evaluateRamal(it) }
        val lineCatList = lineAlerts.map { classifyAlert(it) }

        val interruptedCount = ramalCats.count { it == AlertCategory.INTERRUPTED }
        val limitedCount = ramalCats.count { it == AlertCategory.LIMITED_ROUTE }
        val cancelledCount = ramalCats.count { it == AlertCategory.CANCELLED }
        val delayCount = ramalCats.count { it == AlertCategory.DELAY }
        val holidayCount = ramalCats.count { it == AlertCategory.HOLIDAY_SCHEDULE } +
                lineCatList.count { it == AlertCategory.HOLIDAY_SCHEDULE }
        val ramalFutureCount = ramalCats.count { it == AlertCategory.FUTURE_SCHEDULED }
        val lineFutureCount = lineCatList.count { it == AlertCategory.FUTURE_SCHEDULED }
        val infoWorksCount = ramalCats.count { it == AlertCategory.INFO_WORKS } +
                lineCatList.count { it == AlertCategory.INFO_WORKS }

        val hasTotalLineInterruption = lineAlerts.zip(lineCatList).any { (alert, cat) ->
            cat == AlertCategory.INTERRUPTED && !SofseAlertClassifier.isBranchScopedLineAlert(alert.contenido, ramales.size)
        }
        val hasPartialLineInterruption = lineAlerts.zip(lineCatList).any { (alert, cat) ->
            cat == AlertCategory.INTERRUPTED && SofseAlertClassifier.isBranchScopedLineAlert(alert.contenido, ramales.size)
        }
        val effectiveInterruptedCount = if (hasPartialLineInterruption && interruptedCount == 0) 1 else interruptedCount

        // Total Line Interruption: All ramales interrupted or line-level alert interrupts the entire line
        val isTotalInterruption = (ramales.isNotEmpty() && interruptedCount >= ramales.size) ||
                hasTotalLineInterruption

        if (isTotalInterruption) {
            return Pair(com.moovar.android.core.database.entity.LineStatus.SIN_SERVICIO, "Servicio interrumpido")
        }

        // Active disruptions happening NOW
        val hasActiveDisruption = effectiveInterruptedCount > 0 || limitedCount > 0 || cancelledCount > 0 || delayCount > 0 ||
                (AlertCategory.DELAY in lineCatList) || (AlertCategory.LIMITED_ROUTE in lineCatList)

        if (hasActiveDisruption) {
            val totalDelays = delayCount + lineCatList.count { it == AlertCategory.DELAY }
            val totalLimited = limitedCount + lineCatList.count { it == AlertCategory.LIMITED_ROUTE }

            val msg = when {
                // Single issue type
                effectiveInterruptedCount > 0 && totalLimited == 0 && cancelledCount == 0 && totalDelays == 0 -> {
                    if (effectiveInterruptedCount == 1) "Ramal interrumpido" else "Ramales interrumpidos"
                }
                totalDelays > 0 && effectiveInterruptedCount == 0 && totalLimited == 0 && cancelledCount == 0 -> {
                    if (totalDelays == 1) "Ramal con demoras" else "Ramales con demoras"
                }
                totalLimited > 0 && effectiveInterruptedCount == 0 && cancelledCount == 0 && totalDelays == 0 -> {
                    if (totalLimited == 1) "Ramal con recorrido limitado" else "Ramales con recorrido limitado"
                }
                cancelledCount > 0 && effectiveInterruptedCount == 0 && totalLimited == 0 && totalDelays == 0 -> {
                    if (cancelledCount == 1) "Cancelaciones en ramal" else "Cancelaciones en varios ramales"
                }
                // Mixed combinations
                totalDelays > 0 && cancelledCount > 0 -> "Demoras y cancelaciones"
                effectiveInterruptedCount > 0 && totalDelays > 0 -> {
                    if (effectiveInterruptedCount == 1) "Ramal interrumpido y demoras"
                    else "Ramales interrumpidos y con demoras"
                }
                effectiveInterruptedCount > 0 && totalLimited > 0 -> {
                    if (effectiveInterruptedCount == 1) "Ramal interrumpido y recorrido limitado"
                    else "Ramales interrumpidos y limitados"
                }
                totalLimited > 0 && totalDelays > 0 -> "Demoras y recorrido limitado"
                else -> "Ramales con servicio afectado"
            }
            return Pair(com.moovar.android.core.database.entity.LineStatus.DEMORADO, msg)
        }

        // Holiday / Sunday schedule advisory (AVISO)
        if (holidayCount > 0) {
            val today = currentDate()
            val holidayAlertTexts = (lineAlerts + ramales.flatMap { it.alerta.orEmpty() })
                .filter {
                    SofseAlertClassifier.isHolidayScheduleAlert(
                        content = it.contenido,
                        today = today,
                        vigenciaHasta = SofseAlertClassifier.parseVigenciaDate(it.vigenciaHasta)
                    )
                }
                .map { it.contenido }
            val mentionsSunday = holidayAlertTexts.any { it.contains("domingo", ignoreCase = true) }
            val msg = if (mentionsSunday) {
                "Horarios de domingo por feriado"
            } else {
                "Cronograma especial por feriado"
            }
            return Pair(com.moovar.android.core.database.entity.LineStatus.AVISO, msg)
        }

        // Future Scheduled Works or Info Works (AVISO)
        if (ramalFutureCount > 0 || lineFutureCount > 0 || infoWorksCount > 0) {
            val lineFutureBranchScoped = lineAlerts.zip(lineCatList).any { (alert, cat) ->
                cat == AlertCategory.FUTURE_SCHEDULED && SofseAlertClassifier.isBranchScopedLineAlert(alert.contenido, ramales.size)
            }
            val msg = when {
                ramalFutureCount == 1 -> "Obras programadas en ramal"
                ramalFutureCount > 1 -> "Obras programadas en ramales"
                lineFutureCount > 0 && lineFutureBranchScoped -> "Obras programadas en ramal"
                lineFutureCount > 0 -> "Obras programadas en la línea"
                else -> "Obras en zona de vías"
            }
            return Pair(com.moovar.android.core.database.entity.LineStatus.AVISO, msg)
        }

        return Pair(com.moovar.android.core.database.entity.LineStatus.NORMAL, "Servicio normal")
    }

    private fun evaluateRamal(ramal: RamalDto): AlertCategory {
        if (ramal.operativo == 0) {
            return AlertCategory.INTERRUPTED
        }
        val alerts = (ramal.alerta ?: emptyList()).filterNot { SofseAlertClassifier.isCudAlert(it.contenido) }
        if (alerts.isEmpty()) return AlertCategory.IGNORED

        val categories = alerts.map { classifyAlert(it) }
        return when {
            AlertCategory.INTERRUPTED in categories -> AlertCategory.INTERRUPTED
            AlertCategory.LIMITED_ROUTE in categories -> AlertCategory.LIMITED_ROUTE
            AlertCategory.CANCELLED in categories -> AlertCategory.CANCELLED
            AlertCategory.DELAY in categories -> AlertCategory.DELAY
            AlertCategory.HOLIDAY_SCHEDULE in categories -> AlertCategory.HOLIDAY_SCHEDULE
            AlertCategory.FUTURE_SCHEDULED in categories -> AlertCategory.FUTURE_SCHEDULED
            AlertCategory.INFO_WORKS in categories -> AlertCategory.INFO_WORKS
            else -> AlertCategory.IGNORED
        }
    }

    private fun classifyAlert(alerta: SofseAlertaDto): AlertCategory {
        val clean = alerta.contenido.replace('\u00A0', ' ').trim()
        if (SofseAlertClassifier.isCudAlert(clean)) return AlertCategory.IGNORED

        val today = currentDate()
        val vigenciaHasta = SofseAlertClassifier.parseVigenciaDate(alerta.vigenciaHasta)

        // 0. Check if holiday / Sunday schedule advisory
        if (SofseAlertClassifier.isHolidayScheduleAlert(clean, today, vigenciaHasta)) {
            return AlertCategory.HOLIDAY_SCHEDULE
        }

        val lower = clean.lowercase()

        // 1. Check if future scheduled works/advisory
        if (SofseAlertClassifier.isFutureAlert(clean, today, vigenciaHasta, alerta.criticidadOrden)) {
            return AlertCategory.FUTURE_SCHEDULED
        }

        // 2. Check if it refers to a single past service that departed >40min ago
        if (isPastSingleService(clean)) {
            return AlertCategory.IGNORED
        }

        // 3. Active real-time disruptions
        if (lower.contains("interrumpid") || lower.contains("sin servicio") || lower.contains("servicio suspendido")) {
            return AlertCategory.INTERRUPTED
        }
        if (lower.contains("recorrido limitado") || lower.contains("no saldrán ni llegarán") || lower.contains("no saldra ni llegara")) {
            return AlertCategory.LIMITED_ROUTE
        }
        if (lower.contains("demora") || lower.contains("demorado")) {
            return AlertCategory.DELAY
        }
        if (lower.contains("cancelad") || lower.contains("cancelacion")) {
            return AlertCategory.CANCELLED
        }

        // 4. Informational works / notices
        if (lower.contains("obras") || lower.contains("renovaci") || lower.contains("andén") || lower.contains("anden")) {
            return AlertCategory.INFO_WORKS
        }

        return AlertCategory.IGNORED
    }

    private fun currentDate(): LocalDate = try {
        LocalDate.now(clock)
    } catch (_: Exception) {
        LocalDate.now()
    }

    private fun isPastSingleService(content: String): Boolean {
        val match = SINGLE_SERVICE_REGEX.find(content) ?: return false
        val hour = match.groupValues[1].toIntOrNull() ?: return false
        val minute = match.groupValues[2].toIntOrNull() ?: return false

        return try {
            val now = LocalTime.now(clock)
            val serviceTime = LocalTime.of(hour, minute)
            now.isAfter(serviceTime.plusMinutes(40))
        } catch (e: Exception) {
            false
        }
    }

    private fun mapStatus(status: com.moovar.android.core.database.entity.LineStatus): LineStatus = when (status) {
        com.moovar.android.core.database.entity.LineStatus.NORMAL -> LineStatus.NORMAL
        com.moovar.android.core.database.entity.LineStatus.AVISO -> LineStatus.AVISO
        com.moovar.android.core.database.entity.LineStatus.DEMORADO -> LineStatus.DEMORADO
        com.moovar.android.core.database.entity.LineStatus.CANCELADO -> LineStatus.CANCELADO
        com.moovar.android.core.database.entity.LineStatus.SIN_SERVICIO -> LineStatus.SIN_SERVICIO
        com.moovar.android.core.database.entity.LineStatus.DESCONOCIDO -> LineStatus.DESCONOCIDO
    }
}
