package com.nsa.notes

import androidx.compose.runtime.Composable

/** System back handling (Android back button / gesture); a no-op on iOS where the host manages it. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
