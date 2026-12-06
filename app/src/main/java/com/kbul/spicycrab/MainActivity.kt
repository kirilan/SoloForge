package com.kbul.spicycrab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.kbul.spicycrab.data.prefs.SettingsRepo
import com.kbul.spicycrab.ui.common.LocalEnergyKj
import kotlinx.coroutines.flow.map
import com.kbul.spicycrab.domain.fasting.FastingRepository
import com.kbul.spicycrab.domain.health.HealthConnectRepository
import com.kbul.spicycrab.domain.workout.WorkoutRepository
import com.kbul.spicycrab.ui.nav.AppNav
import com.kbul.spicycrab.ui.theme.SpicyCrabTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var fastingRepository: FastingRepository
    @Inject lateinit var healthConnect: HealthConnectRepository
    @Inject lateinit var workoutRepository: WorkoutRepository
    @Inject lateinit var settingsRepo: SettingsRepo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val energyKj by remember { settingsRepo.settings.map { it.energyUnitKj } }
                .collectAsStateWithLifecycle(initialValue = false)
            SpicyCrabTheme {
                CompositionLocalProvider(LocalEnergyKj provides energyKj) {
                    AppNav()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { fastingRepository.resumeActiveNotification() }
        lifecycleScope.launch { workoutRepository.resumeActiveNotification() }
        lifecycleScope.launch { healthConnect.sync() }
    }
}
