package com.moovar.android.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moovar.android.core.network.update.AppUpdateInfo
import com.moovar.android.feature.home.theme.TransportArTheme

class UpdatePromptActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_CURRENT_VERSION = "extra_current_version"
        private const val EXTRA_LATEST_VERSION = "extra_latest_version"
        private const val EXTRA_RELEASE_NAME = "extra_release_name"
        private const val EXTRA_RELEASE_NOTES = "extra_release_notes"
        private const val EXTRA_RELEASE_URL = "extra_release_url"
        private const val ALLOWED_PREFIX = "https://github.com/"
        private const val FALLBACK_URL = "https://github.com/nicodiaz101/MoovAR/releases/latest"

        fun createIntent(
            context: Context,
            currentVersion: String,
            updateInfo: AppUpdateInfo
        ): Intent = Intent(context, UpdatePromptActivity::class.java).apply {
            putExtra(EXTRA_CURRENT_VERSION, currentVersion)
            putExtra(EXTRA_LATEST_VERSION, updateInfo.latestVersion)
            putExtra(EXTRA_RELEASE_NAME, updateInfo.releaseName)
            putExtra(EXTRA_RELEASE_NOTES, updateInfo.releaseNotes)
            putExtra(EXTRA_RELEASE_URL, updateInfo.releaseUrl)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val currentVersion = intent.getStringExtra(EXTRA_CURRENT_VERSION)
            .orEmpty()
            .removePrefix("v")
            .removePrefix("V")
        val latestVersion = intent.getStringExtra(EXTRA_LATEST_VERSION)
            .orEmpty()
            .removePrefix("v")
            .removePrefix("V")
        val releaseNotes = intent.getStringExtra(EXTRA_RELEASE_NOTES).orEmpty()
        val rawUrl = intent.getStringExtra(EXTRA_RELEASE_URL).orEmpty()
        val safeUrl = if (rawUrl.startsWith(ALLOWED_PREFIX)) rawUrl else FALLBACK_URL

        setContent {
            TransportArTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { finish() }
                        )
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 400.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { }
                            ),
                        shape = RoundedCornerShape(28.dp),
                        tonalElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "Nueva actualización disponible",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (currentVersion.isNotBlank() && latestVersion.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "v$currentVersion → v$latestVersion",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            if (releaseNotes.isNotBlank()) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Text(
                                        text = releaseNotes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .verticalScroll(rememberScrollState())
                                            .padding(14.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Hay una nueva versión de MoovAR lista para descargar en GitHub Releases.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { finish() }) {
                                    Text("Más tarde")
                                }
                                Button(
                                    onClick = {
                                        openReleasePage(safeUrl)
                                        finish()
                                    }
                                ) {
                                    Text("Ir a GitHub")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openReleasePage(url: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            // No browser available
        }
    }
}
