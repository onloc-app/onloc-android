/*
 * Copyright (C) 2026 Thomas Lavoie
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the GNU General
 * Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the
 * implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package app.onloc.android.components.settings

import android.icu.number.NumberFormatter
import android.icu.text.MeasureFormat
import android.icu.util.MeasureUnit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.onloc.android.R
import kotlin.math.roundToInt

private data class TimeStep(
    val multiplier: Int,
    val bounds: IntRange,
    val steps: Int,
    val stepSize: Int,
    val unit: MeasureUnit,
)

private val timeSteps = arrayOf(
    TimeStep(
        multiplier = 1,
        bounds = 5..60,
        steps = 12 - 2,
        stepSize = 5,
        unit = MeasureUnit.SECOND,
    ),
    TimeStep(
        multiplier = 60,
        bounds = 5..60,
        steps = 12 - 2,
        stepSize = 5,
        unit = MeasureUnit.MINUTE,
    ),
    TimeStep(
        multiplier = 3600,
        bounds = 1..24,
        steps = 24 - 2,
        stepSize = 1,
        unit = MeasureUnit.HOUR,
    ),
    TimeStep(
        multiplier = 86400,
        bounds = 1..7,
        steps = 7 - 2,
        stepSize = 1,
        unit = MeasureUnit.DAY,
    ),
)

@Composable
fun IntervalPicker(
    value: Int,
    realTime: Boolean,
    onToggleRealTime: (value: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (value: Int) -> Unit = {},
) {
    val bestOptionIndex = remember(value) {
        timeSteps.indexOfLast {
            value >= it.multiplier
        }.coerceAtLeast(0)
    }
    var selectedOption by remember { mutableStateOf(timeSteps[bestOptionIndex]) }
    val locale = LocalLocale.current.platformLocale
    val measureFormat = remember(locale) {
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE)
    }
    val numberFormatter = remember(locale) {
        NumberFormatter.withLocale(locale)
            .unitWidth(NumberFormatter.UnitWidth.FULL_NAME)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.settings_dialog_interval_slider_realtime_label),
                style = MaterialTheme.typography.titleMedium,
            )
            Switch(
                checked = realTime,
                onCheckedChange = { onToggleRealTime(!realTime) },
                enabled = enabled,
            )
        }

        if (!realTime) {
            HorizontalDivider(modifier = Modifier.padding(8.dp))

            MultiChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                timeSteps.forEachIndexed { index, timeStep ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = timeSteps.size,
                        ),
                        checked = timeStep == selectedOption,
                        onCheckedChange = {
                            selectedOption = timeStep
                            onChange(timeStep.bounds.first * timeStep.multiplier)
                        },
                        label = {
                            Text(measureFormat.getUnitDisplayName(timeStep.unit))
                        },
                        enabled = enabled,
                        icon = {},
                    )
                }
            }

            Slider(
                value = (value / selectedOption.multiplier).coerceIn(1, selectedOption.bounds.last).toFloat(),
                onValueChange = {
                    val snapped = (it / selectedOption.stepSize).roundToInt() * selectedOption.stepSize
                    onChange(snapped * selectedOption.multiplier)
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                    inactiveTickColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
                steps = selectedOption.steps.coerceAtLeast(0),
                valueRange = selectedOption.bounds.first.toFloat()..selectedOption.bounds.last.toFloat(),
                enabled = enabled,
            )
            Text(
                text = numberFormatter
                    .unit(selectedOption.unit)
                    .format(value / selectedOption.multiplier)
                    .toString(),
            )
        }
    }
}
