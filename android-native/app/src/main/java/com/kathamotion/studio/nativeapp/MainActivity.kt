package com.kathamotion.studio.nativeapp

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kathamotion.studio.nativeapp.theme.KathaMotionTheme
import com.kathamotion.studio.nativeapp.ui.StudioScreen
import com.kathamotion.studio.nativeapp.ui.StudioViewModel

class MainActivity : ComponentActivity() {

    private val vm: StudioViewModel by viewModels()

    private fun applyImmersiveLandscapeBars() {
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        ctrl.isAppearanceLightStatusBars = false
        ctrl.isAppearanceLightNavigationBars = false
        ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val crashPrefs = getSharedPreferences("kathamotion_crash_log", Context.MODE_PRIVATE)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = buildString {
                    appendLine("KathaMotion v4.9.0-native (code 30)")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine(throwable.stackTraceToString().take(6000))
                }
                crashPrefs.edit().putString("last_crash", report).commit()
            } catch (_: Throwable) {}
            prevHandler?.uncaughtException(thread, throwable)
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        applyImmersiveLandscapeBars()
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            var crashReport by remember { mutableStateOf(crashPrefs.getString("last_crash", null)) }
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
                crashReport?.let { rep ->
                    AlertDialog(
                        onDismissRequest = {
                            crashPrefs.edit().remove("last_crash").apply()
                            crashReport = null
                        },
                        title = { Text("Previous Crash Details") },
                        text = {
                            Column(
                                Modifier
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(rep, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("KathaMotion Crash", rep))
                                Toast.makeText(this@MainActivity, "Crash log copied!", Toast.LENGTH_SHORT).show()
                            }) { Text("Copy Log") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                crashPrefs.edit().remove("last_crash").apply()
                                crashReport = null
                            }) { Text("Dismiss") }
                        }
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveLandscapeBars()
    }

    override fun onPause() {
        super.onPause()
        vm.pausePlayback()
    }
}
