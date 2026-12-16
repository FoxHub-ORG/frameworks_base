/*
 * Copyright (C) 2026 The Evolution X Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.media.remedia.ui.compose

import android.app.PendingIntent
import androidx.compose.runtime.staticCompositionLocalOf
import com.android.systemui.media.controls.shared.model.MediaData

/**
 * Where styled media cards get their session while the media controls are not in compose.
 */
class LegacyMediaSource(
    val current: () -> MediaData?,
    val open: (PendingIntent) -> Unit,
    val outputSwitcher: (MediaData) -> Unit = {},
)

val LocalLegacyMediaSource = staticCompositionLocalOf<LegacyMediaSource?> { null }
