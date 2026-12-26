package com.kathamotion.studio.nativeapp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.kathamotion.studio.nativeapp.theme.KathaMotionTheme
import com.kathamotion.studio.nativeapp.ui.StudioScreen
import com.kathamotion.studio.nativeapp.ui.StudioViewModel

class MainActivity : ComponentActivity() {

    private val vm: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val jsonPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    val s = uri.toString().lowercase()
                    if (s.endsWith(".kmproj") || s.endsWith(".zip") || contentResolver.getType(uri)?.contains("zip") == true) {
                        vm.importKmprojBundle(uri)
                    } else {
                        vm.importJsonUri(uri)
                    }
                }
            }
            val voPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) vm.importVoiceoverUri(uri)
            }
            val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    if (vm.pendingStickerImport) {
                        vm.pendingStickerImport = false
                        vm.importStickerUri(uri)
                    } else {
                        vm.importBgImageUri(uri)
                    }
                } else {
                    vm.pendingStickerImport = false
                }
            }
            val wmPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) vm.importWatermarkUri(uri)
            }
            val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) vm.toggleMicRecord()
                else vm.showToast("Microphone permission required to record voiceover")
            }
            val storagePerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    storagePerm.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }

            KathaMotionTheme {
                StudioScreen(
                    vm = vm,
                    onPickJson = { jsonPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onPickVoiceover = { voPicker.launch(arrayOf("audio/*")) },
                    onPickBgImage = { bgPicker.launch(arrayOf("image/*")) },
                    onPickWatermark = { wmPicker.launch(arrayOf("image/*")) },
                    onRequestMic = {
                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED
                        ) {
                            vm.toggleMicRecord()
                        } else {
                            micPerm.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        vm.pausePlayback()
    }
}
