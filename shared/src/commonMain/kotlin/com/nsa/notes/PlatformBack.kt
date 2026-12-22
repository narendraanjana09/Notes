package com.nsa.notes

import androidx.compose.runtime.Composable

/** System back: Android back button / gesture, and the iOS edge-swipe back gesture. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
