package com.kbul.spicycrab.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.kbul.spicycrab.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** Energy is stored in kcal everywhere; kJ exists only on screen. */
val LocalEnergyKj = staticCompositionLocalOf { false }

const val KJ_PER_KCAL = 4.184

/** A kcal amount in the user's unit, rounded for display. */
@Composable
@ReadOnlyComposable
fun energyInt(kcal: Number): Int =
    (if (LocalEnergyKj.current) kcal.toDouble() * KJ_PER_KCAL else kcal.toDouble()).roundToInt()

@Composable
@ReadOnlyComposable
fun energyUnit(): String = stringResource(if (LocalEnergyKj.current) R.string.unit_kj else R.string.unit_kcal)

/** "Calories (kcal)" or "Energy (kJ)". */
@Composable
@ReadOnlyComposable
fun energyLabel(): String =
    stringResource(if (LocalEnergyKj.current) R.string.label_energy_kj else R.string.label_calories_kcal)

/** Edits a kcal value in the user's unit. */
@Composable
fun EnergyField(label: String, kcal: Double, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (Double) -> Unit) {
    val kj = LocalEnergyKj.current
    fun show(k: Double) = if (k == 0.0) "" else "%.${if (kj) 0 else 1}f".format(if (kj) k * KJ_PER_KCAL else k)
    fun parse(t: String) = (t.replace(',', '.').toDoubleOrNull() ?: 0.0).let { if (kj) it / KJ_PER_KCAL else it }
    var text by remember(kj) { mutableStateOf(show(kcal)) }
    // The typed text is kept as typed, so a kJ→kcal round trip can't rewrite it under the cursor;
    // it only re-syncs when the value changes from outside (a portion scale, a suggestion).
    LaunchedEffect(kcal) { if (abs(parse(text) - kcal) > 0.5) text = show(kcal) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onChange(parse(it)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
