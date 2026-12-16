/*
 * Copyright (C) 2026 The Evolution X Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.panels.data.repository

import android.content.Context
import android.os.UserHandle
import android.provider.Settings
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.qs.panels.shared.model.QsPanelStyle
import com.android.systemui.shared.settings.data.repository.SystemSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The selected [QsPanelStyle] as state, defaulting to [QsPanelStyle.COLOROS].
 */
@SysUISingleton
class QsPanelStyleRepository
@Inject
constructor(
    @Application private val context: Context,
    @Application private val scope: CoroutineScope,
    private val systemSettings: SystemSettingsRepository,
) {
    val style: StateFlow<QsPanelStyle> =
        systemSettings
            .intSetting(Settings.System.QS_PANEL_STYLE, QsPanelStyle.COLOROS.value)
            .map { QsPanelStyle.of(it) }
            .distinctUntilChanged()
            .stateIn(
                scope,
                SharingStarted.Eagerly,
                QsPanelStyle.of(
                    Settings.System.getIntForUser(
                        context.contentResolver,
                        Settings.System.QS_PANEL_STYLE,
                        QsPanelStyle.COLOROS.value,
                        UserHandle.USER_CURRENT,
                    )
                ),
            )

    /** Whether the media card of the ColorOS style fills with the album art. */
    val colorOSMediaArtFill: StateFlow<Boolean> =
        systemSettings
            .intSetting(Settings.System.QS_COLOROS_MEDIA_ART_FILL, 0)
            .map { it != 0 }
            .distinctUntilChanged()
            .stateIn(
                scope,
                SharingStarted.Eagerly,
                Settings.System.getIntForUser(
                    context.contentResolver,
                    Settings.System.QS_COLOROS_MEDIA_ART_FILL,
                    0,
                    UserHandle.USER_CURRENT,
                ) != 0,
            )
}
