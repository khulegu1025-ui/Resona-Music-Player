package com.example.data.repository

import com.example.data.local.EqualizerPresetDao
import com.example.data.model.EqualizerPresetEntity
import kotlinx.coroutines.flow.Flow

class EqualizerRepository(
    private val presetDao: EqualizerPresetDao,
) {
    val allPresets: Flow<List<EqualizerPresetEntity>> = presetDao.observePresets()

    suspend fun saveCustomPreset(
        name: String,
        bandLevelsMb: List<Int>,
        bassBoost: Int,
        virtualizer: Int,
    ): Long {
        return presetDao.insertPreset(
            EqualizerPresetEntity(
                name = name.trim(),
                description = "Custom saved tuning",
                bandLevelsCsv = bandLevelsMb.joinToString(","),
                bassBoost = bassBoost.coerceIn(0, 1000),
                virtualizer = virtualizer.coerceIn(0, 1000),
                isBuiltIn = false,
            )
        )
    }

    suspend fun deletePreset(preset: EqualizerPresetEntity) {
        if (!preset.isBuiltIn) {
            presetDao.deletePreset(preset)
        }
    }
}
