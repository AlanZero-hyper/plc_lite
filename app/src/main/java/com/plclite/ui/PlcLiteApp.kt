package com.plclite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

private const val SCREEN_D2 = "d2"
private const val SCREEN_CAPTURE = "capture"

@Composable
fun PlcLiteApp(d2ViewModel: D2ViewModel, captureViewModel: CaptureViewModel) {
    var screen by rememberSaveable { mutableStateOf(SCREEN_D2) }

    when (screen) {
        SCREEN_CAPTURE -> CaptureScreen(
            viewModel = captureViewModel,
            onBack = { screen = SCREEN_D2 },
        )

        else -> D2Screen(
            viewModel = d2ViewModel,
            onOpenLab = {
                captureViewModel.refreshDevices()
                captureViewModel.refreshHistory()
                screen = SCREEN_CAPTURE
            },
        )
    }
}
