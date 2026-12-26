package com.moovar.android.data.repository

import android.util.Log
import com.moovar.android.core.common.Result
import com.moovar.android.core.database.dao.AlertDao
import com.moovar.android.core.database.entity.AlertEntity
import com.moovar.android.core.domain.model.AlertSeverity
import com.moovar.android.core.domain.model.ServiceAlert
import com.moovar.android.core.domain.repository.AlertRepository
import com.moovar.android.core.network.sofse.api.SofseApiService
import com.moovar.android.core.network.sofse.dto.SofseAlertaDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlertRepositoryImpl @Inject constructor(
    private val alertDao: AlertDao,
    private val sofseApiService: SofseApiService
) : AlertRepository {

    companion object {
        private const val TAG = "AlertRepositoryImpl"
        private val ARGENTINA_ZONE = ZoneId.of("America/Argentina/Buenos_Aires")

        // Map SOFSE gerencia IDs to local line IDs
        private val GERENCIA_TO_LINE = mapOf(
            11 to "roca",
            1 to "sarmiento",
            5 to "mitre",
            31 to "san_martin",
            21 to "belgrano_sur",
            41 to "tren_costa"
        )
    }

    var clock: Clock = Clock.system(ARGENTINA_ZONE)
    var minRefreshIntervalMs: Long = 60_000L

    private val refreshMutex = Mutex()
    @Volatile
    private var lastRefreshAtMs: Long = 0L

    override fun observeAlerts(lineId: String?): Flow<Result<List<ServiceAlert>>> {
        val effectiveLineId = if (lineId.isNullOrBlank()) null else lineId

        return alertDao.observeAlerts(effectiveLineId).map { entities ->
            val alerts = entities.map { entity ->
                ServiceAlert(
                    id = entity.id,
                    lineId = entity.lineId,
                    branchId = entity.branchId,
                    title = entity.title,
                    description = entity.description,
                    severity = when (entity.severity) {
                        com.moovar.android.core.database.entity.AlertSeverity.INFO -> AlertSeverity.INFO
                        com.moovar.android.core.database.entity.AlertSeverity.WARNING -> AlertSeverity.WARNING
                        com.moovar.android.core.database.entity.AlertSeverity.CRITICAL -> AlertSeverity.CRITICAL
                    }
                )
            }
            Result.Success(alerts)
        }.flowOn(Dispatchers.IO)
    }

    override suspend fun refreshAlerts(): Unit = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val nowMs = clock.millis()
            if (lastRefreshAtMs > 0L && (nowMs - lastRefreshAtMs) < minRefreshIntervalMs) {
                return@withLock
            }

            try {
                // 1. Fetch real SOFSE gerencias (train lines) and line alerts
                val gerencias = try {
                    sofseApiService.getGerencias()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Error fetching SOFSE gerencias: ${e.message}")
                    emptyList()
                }

                if (gerencias.isEmpty()) return@withLock

                val perGerenciaResults = coroutineScope {
                    gerencias.mapNotNull { gerencia ->
                        val lineId = GERENCIA_TO_LINE[gerencia.id] ?: return@mapNotNull null
                        async {
                            val localEntities = mutableListOf<AlertEntity>()
                            var hadError = false

                            // Add line-level alerts (excluding purely informative CUD notifications)
                            gerencia.alerta.forEach { alertaDto ->
                                val cleanText = alertaDto.contenido.replace('\u00A0', ' ').trim()
                                if (SofseAlertClassifier.isCudAlert(cleanText)) {
                                    return@forEach
                                }
                                localEntities.add(
                                    AlertEntity(
                                        id = "sofse_line_${alertaDto.id}",
                                        lineId = lineId,
                                        branchId = null,
                                        title = "Línea ${gerencia.nombre}",
                                        description = cleanText,
                                        severity = mapSofseSeverity(alertaDto, cleanText),
                                        publishedAt = nowMs,
                                        expiresAt = null,
                                        cachedAt = nowMs
                                    )
                                )
                            }

                            // Query ramales for this gerencia to get real-time cancellation/disruption alerts
                            try {
                                val ramales = sofseApiService.getRamales(idGerencia = gerencia.id)
                                for (ramal in ramales) {
                                    val ramalAlerts = ramal.alerta?.filterNot { SofseAlertClassifier.isCudAlert(it.contenido) } ?: emptyList()
                                    for (alertaDto in ramalAlerts) {
                                        val cleanText = alertaDto.contenido.replace('\u00A0', ' ').trim()
                                        localEntities.add(
                                            AlertEntity(
                                                id = "sofse_ramal_${ramal.id}_${alertaDto.id}",
                                                lineId = lineId,
                                                branchId = "${lineId}_${ramal.id}",
                                                title = "Línea ${gerencia.nombre} • ${ramal.nombre}",
                                                description = cleanText,
                                                severity = mapSofseSeverity(alertaDto, cleanText),
                                                publishedAt = nowMs,
                                                expiresAt = null,
                                                cachedAt = nowMs
                                            )
                                        )
                                    }

                                    // If branch is marked non-operational in SOFSE and has no specific alert text, synthesize an alert
                                    if (ramal.operativo == 0 && ramalAlerts.isEmpty()) {
                                        localEntities.add(
                                            AlertEntity(
                                                id = "sofse_ramal_inop_${ramal.id}",
                                                lineId = lineId,
                                                branchId = "${lineId}_${ramal.id}",
                                                title = "Línea ${gerencia.nombre} • ${ramal.nombre}",
                                                description = "Servicio interrumpido en este ramal.",
                                                severity = com.moovar.android.core.database.entity.AlertSeverity.CRITICAL,
                                                publishedAt = nowMs,
                                                expiresAt = null,
                                                cachedAt = nowMs
                                            )
                                        )
                                    }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                hadError = true
                                Log.w(TAG, "Error fetching ramales for ${gerencia.nombre}: ${e.message}")
                            }

                            localEntities to hadError
                        }
                    }.awaitAll()
                }

                val entities = perGerenciaResults.flatMap { it.first }
                val hadRamalError = perGerenciaResults.any { it.second }

                if (!hadRamalError) {
                    // Replace even when empty so cleared alerts don't stay stale in Room
                    alertDao.replaceAll(entities)
                    lastRefreshAtMs = clock.millis()
                } else if (entities.isNotEmpty()) {
                    alertDao.upsertAll(entities)
                }

                Log.d(TAG, "Refreshed ${entities.size} active SOFSE alerts (hadRamalError=$hadRamalError)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to refresh alerts: ${e.message}", e)
            }
        }
    }

    private fun mapSofseSeverity(
        alerta: SofseAlertaDto,
        content: String
    ): com.moovar.android.core.database.entity.AlertSeverity {
        val today = try {
            LocalDate.now(clock)
        } catch (_: Exception) {
            LocalDate.now()
        }
        val vigenciaHasta = SofseAlertClassifier.parseVigenciaDate(alerta.vigenciaHasta)
        if (SofseAlertClassifier.isFutureAlert(content, today, vigenciaHasta, alerta.criticidadOrden) ||
            SofseAlertClassifier.isHolidayScheduleAlert(content, today, vigenciaHasta)
        ) {
            return com.moovar.android.core.database.entity.AlertSeverity.INFO
        }

        val lower = content.lowercase()
        val orden = alerta.criticidadOrden
        val colorHex = alerta.criticidadColorFondo
        return when {
            orden == 1 || lower.contains("interrumpid") || lower.contains("sin servicio") ->
                com.moovar.android.core.database.entity.AlertSeverity.CRITICAL
            orden in listOf(2, 3) || colorHex?.lowercase() in listOf("#c9302c", "#a94442") ->
                com.moovar.android.core.database.entity.AlertSeverity.CRITICAL
            lower.contains("demora") || lower.contains("cancelad") || lower.contains("recorrido limitado") ||
            colorHex?.lowercase() in listOf("#d49532", "#f0ad4e", "#d9534f", "#faebcc") ->
                com.moovar.android.core.database.entity.AlertSeverity.WARNING
            else -> com.moovar.android.core.database.entity.AlertSeverity.INFO
        }
    }
}
