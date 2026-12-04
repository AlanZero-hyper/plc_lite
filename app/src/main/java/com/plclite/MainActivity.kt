package com.plclite

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.plclite.ui.CaptureViewModel
import com.plclite.ui.D2ViewModel
import com.plclite.ui.PlcLiteApp
import com.plclite.ui.theme.PlcLiteTheme

class MainActivity : ComponentActivity() {

    private val d2ViewModel: D2ViewModel by viewModels()
    private val captureViewModel: CaptureViewModel by viewModels()
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                D2ViewModel.ACTION_USB_PERMISSION -> {
                    @Suppress("DEPRECATION")
                    val device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE) as? UsbDevice
                    val granted = intent.getBooleanExtra(
                        UsbManager.EXTRA_PERMISSION_GRANTED,
                        false,
                    )
                    if (device != null) {
                        // Both screens use the same permission broadcast. Each view model
                        // ignores it unless it is the one that requested this device.
                        d2ViewModel.onPermissionResult(device.deviceId, granted)
                        captureViewModel.onPermissionResult(device.deviceId, granted)
                    }
                }

                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    d2ViewModel.refreshDevices()
                    captureViewModel.refreshDevices()
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    @Suppress("DEPRECATION")
                    val device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE) as? UsbDevice
                    if (device != null) {
                        d2ViewModel.onDeviceDetached(device.deviceId)
                        captureViewModel.onDeviceDetached(device.deviceId)
                    } else {
                        d2ViewModel.refreshDevices()
                        captureViewModel.refreshDevices()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false

        registerUsbReceiver()
        d2ViewModel.refreshDevices()
        captureViewModel.refreshDevices()

        setContent {
            PlcLiteTheme {
                PlcLiteApp(d2ViewModel, captureViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        d2ViewModel.refreshDevices()
        captureViewModel.refreshDevices()
        captureViewModel.refreshHistory()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(usbReceiver)
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun registerUsbReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(D2ViewModel.ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            this,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }
}
