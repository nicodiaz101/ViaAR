package com.moovar.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.moovar.android.core.network.update.GithubUpdateChecker
import com.moovar.android.update.UpdatePromptActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        private val hasCheckedUpdateThisLaunch = AtomicBoolean(false)
    }

    @Inject
    lateinit var updateChecker: GithubUpdateChecker

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MoovArAppContent()
        }

        if (hasCheckedUpdateThisLaunch.compareAndSet(false, true)) {
            lifecycleScope.launch {
                val updateInfo = updateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
                if (
                    updateInfo != null &&
                    !isFinishing &&
                    !isDestroyed &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) {
                    startActivity(
                        UpdatePromptActivity.createIntent(
                            context = this@MainActivity,
                            currentVersion = BuildConfig.VERSION_NAME,
                            updateInfo = updateInfo
                        )
                    )
                }
            }
        }
    }
}
