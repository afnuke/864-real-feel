package com.afnuke.realfeel

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.afnuke.realfeel.audio.MusicTrack
import com.afnuke.realfeel.audio.WeatherSynthPlayer
import com.afnuke.realfeel.data.WeatherRepository
import com.afnuke.realfeel.notify.FirstSnowNotifier
import com.afnuke.realfeel.notify.FirstSnowStore
import com.afnuke.realfeel.ui.RealFeelScreen
import com.afnuke.realfeel.ui.RealFeelUiState
import com.afnuke.realfeel.ui.RealFeelViewModel
import com.afnuke.realfeel.ui.theme.RealFeelTheme
import com.afnuke.realfeel.update.UpdateCheck
import com.afnuke.realfeel.update.UpdateInfo
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {

    private val viewModel: RealFeelViewModel by viewModels()
    private lateinit var synthPlayer: WeatherSynthPlayer

    // v1.6: the first-snow notification needs POST_NOTIFICATIONS on
    // Android 13+. Asked once at launch; if it's declined, the in-app
    // first-snow celebration still shows — only the notification is lost.
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        synthPlayer = WeatherSynthPlayer(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            RealFeelTheme {
                val uiState by viewModel.uiState.collectAsState()
                val isMusicMuted by synthPlayer.isMuted.collectAsState()
                val currentTrack by synthPlayer.currentTrack.collectAsState()

                // Off-store update check (v1.6): ask realfeel-update.json on
                // the project's GitHub Pages site once per launch; if it
                // names a newer build, offer the one-tap trip to the APK.
                var pendingUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
                LaunchedEffect(Unit) {
                    UpdateCheck.checkAsync(this@MainActivity) { info ->
                        runOnUiThread { pendingUpdate = info }
                    }
                }
                pendingUpdate?.let { info ->
                    AlertDialog(
                        onDismissRequest = { pendingUpdate = null },
                        title = { Text("Update available") },
                        text = {
                            Text(
                                if (info.notes.isNotBlank())
                                    "Real Feel ${info.versionName} is ready.\n\n${info.notes}"
                                else
                                    "Real Feel ${info.versionName} is ready."
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                UpdateCheck.openDownload(this@MainActivity, info)
                                pendingUpdate = null
                            }) { Text("UPDATE") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                pendingUpdate = null
                            }) { Text("LATER") }
                        }
                    )
                }

                // First snow of the season (v1.6): the first day the app's
                // own data says snow, fire the one-time notification and
                // mark the day on screen. The season flag is persisted, so
                // it fires once per season; later launches on the same day
                // still show the first-snow card, without re-notifying.
                var isFirstSnowToday by remember { mutableStateOf(false) }
                LaunchedEffect(uiState) {
                    val state = uiState
                    if (state is RealFeelUiState.Success &&
                        state.weather.snowCelebration.isSnowToday
                    ) {
                        val today = ZonedDateTime.ofInstant(
                            java.time.Instant.ofEpochMilli(state.weather.fetchedAtEpochMs),
                            WeatherRepository.GREENVILLE_ZONE
                        ).toLocalDate()
                        val seasonKey = FirstSnowStore.seasonKeyFor(today)
                        if (!FirstSnowStore.hasFired(this@MainActivity, seasonKey)) {
                            FirstSnowStore.markFired(this@MainActivity, seasonKey, today)
                            isFirstSnowToday = true
                            FirstSnowNotifier.notifyFirstSnow(this@MainActivity)
                        } else {
                            isFirstSnowToday =
                                FirstSnowStore.firedDate(this@MainActivity, seasonKey) == today
                        }
                    } else if (state is RealFeelUiState.Success) {
                        isFirstSnowToday = false
                    }
                }

                RealFeelScreen(
                    uiState = uiState,
                    isMusicMuted = isMusicMuted,
                    onToggleMusic = { synthPlayer.toggleMute() },
                    onRefresh = { viewModel.refresh() },
                    isChristmasTrack = currentTrack == MusicTrack.JINGLE_BELLS,
                    onToggleTrack = { synthPlayer.toggleTrack() },
                    isFirstSnowToday = isFirstSnowToday
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        synthPlayer.onResume()
    }

    override fun onPause() {
        super.onPause()
        synthPlayer.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        synthPlayer.release()
    }
}
