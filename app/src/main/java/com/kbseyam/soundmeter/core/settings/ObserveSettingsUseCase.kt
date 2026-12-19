package com.kbseyam.soundmeter.core.settings

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Observes persisted [AppSettings] changes as a cold stream backed by [SettingsRepository].
 */
class ObserveSettingsUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    operator fun invoke(): Flow<AppSettings> = settingsRepository.settings
}
