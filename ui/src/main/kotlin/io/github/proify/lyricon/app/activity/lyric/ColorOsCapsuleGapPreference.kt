/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.app.activity.lyric

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.proify.lyricon.app.R
import io.github.proify.lyricon.app.compose.preference.rememberFloatPreference
import io.github.proify.lyricon.lyric.style.BasicStyle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
internal fun ColorOsCapsuleGapPreference(preferences: SharedPreferences) {
    var storedGap by rememberFloatPreference(
        preferences,
        BasicStyle.KEY_COLOR_OS_CAPSULE_GAP,
        BasicStyle.Defaults.COLOR_OS_CAPSULE_GAP
    )
    val gap = BasicStyle.normalizeColorOsCapsuleGap(storedGap)
    val colors = MiuixTheme.colorScheme

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.item_coloros_capsule_gap), Modifier.weight(1f))
            Text(
                stringResource(R.string.value_coloros_capsule_gap, gap.roundToInt()),
                color = colors.onSurfaceVariantSummary
            )
        }
        Text(
            text = stringResource(R.string.summary_coloros_capsule_gap),
            color = colors.onSurfaceVariantSummary
        )
        Slider(
            value = gap,
            onValueChange = { value ->
                val nextGap = value.roundToInt().toFloat()
                if (nextGap != storedGap) storedGap = nextGap
            },
            modifier = Modifier.fillMaxWidth(),
            valueRange = 0f..BasicStyle.MAX_COLOR_OS_CAPSULE_GAP.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.secondaryVariant
            )
        )
    }
}
