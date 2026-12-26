package com.moovar.android

import android.app.Application
import com.moovar.android.core.database.DatabaseSeeder
import com.moovar.android.core.domain.repository.AlertRepository
import com.moovar.android.core.domain.repository.LineRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class MoovArApp : Application() {
    @Inject
    lateinit var databaseSeeder: DatabaseSeeder
    @Inject
    lateinit var alertRepository: AlertRepository
    @Inject
    lateinit var lineRepository: LineRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            databaseSeeder.seedInitialData()
            coroutineScope {
                launch {
                    try {
                        lineRepository.refreshLines()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
                launch {
                    try {
                        alertRepository.refreshAlerts()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}

