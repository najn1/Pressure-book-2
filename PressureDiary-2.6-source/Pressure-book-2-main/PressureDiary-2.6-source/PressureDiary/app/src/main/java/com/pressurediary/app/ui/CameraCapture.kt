package com.pressurediary.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pressurediary.app.logic.ScanErrors
import com.pressurediary.app.logic.ScanFailure
import com.pressurediary.app.logic.ScanStage
import com.pressurediary.app.scan.CameraLog
import com.pressurediary.app.scan.MeterScanner
import java.io.File
import java.io.IOException

/**
 * Встроенная камера (CameraX): предпросмотр → снимок → «Переснять» / «Использовать».
 * Камера привязана к жизненному циклу и освобождается при закрытии экрана и во время просмотра снимка.
 * Принятый файл передаётся в [onCaptured]; дальше его удаляет вызывающий код после распознавания.
 */
@Composable
fun CameraCaptureDialog(onCaptured: (File) -> Unit, onCancel: () -> Unit, onFailure: (ScanFailure) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        CameraLog.d(ScanStage.PERMISSION, "result granted=$ok")
        granted = ok
        denied = !ok
    }
    LaunchedEffect(Unit) {
        CameraLog.device()
        CameraLog.d(ScanStage.PERMISSION, "already granted=$granted")
        if (!granted && !denied) request.launch(Manifest.permission.CAMERA)
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            when {
                granted -> CameraBody(onCaptured, onCancel, onFailure)
                denied -> PermissionDenied(onCancel, retry = { denied = false; request.launch(Manifest.permission.CAMERA) })
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
            }
        }
    }
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun PermissionDenied(onCancel: () -> Unit, retry: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Нужен доступ к камере", style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
        Text(
            "Камера используется только для снимка дисплея тонометра. Фото не сохраняется и никуда не отправляется. Можно также выбрать готовое фото из галереи.",
            color = Color.White.copy(alpha = .8f), textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp),
        )
        Button(onClick = retry, modifier = Modifier.fillMaxWidth()) { Text("Разрешить") }
        OutlinedButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Открыть настройки") }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Закрыть") }
    }
}

/** Файл принятого/текущего снимка. Хранится вне состояния Compose, чтобы корректно удаляться при закрытии. */
private class CaptureHolder {
    var file: File? = null
    var handedOver = false
}

@Composable
private fun CameraBody(onCaptured: (File) -> Unit, onCancel: () -> Unit, onFailure: (ScanFailure) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { CaptureHolder() }
    var captured by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var thumbnail by remember { mutableStateOf<Bitmap?>(null) }
    val currentOnFailure by rememberUpdatedState(onFailure)
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).setJpegQuality(90).build() }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }
    val reviewing = captured != null

    // Камера активна, только пока открыт предпросмотр; при просмотре снимка и при закрытии освобождается.
    DisposableEffect(lifecycleOwner, reviewing) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        if (!reviewing) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                try {
                    val p = future.get()
                    provider = p
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    p.unbindAll()
                    p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                    CameraLog.d(ScanStage.PREVIEW, "camera bound")
                } catch (e: Exception) {
                    CameraLog.e(ScanStage.PREVIEW, "bind failed", e)
                    currentOnFailure(ScanErrors.from(ScanStage.PREVIEW, e))
                }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            disposed = true
            provider?.unbindAll()
            if (provider != null) CameraLog.d(ScanStage.PREVIEW, "camera released")
        }
    }

    // Не принятый снимок не оставляем в кэше.
    DisposableEffect(Unit) {
        onDispose {
            if (!holder.handedOver) holder.file?.delete()
        }
    }

    LaunchedEffect(captured) {
        thumbnail = null
        val file = captured ?: return@LaunchedEffect
        thumbnail = try { MeterScanner.loadBitmap(context, Uri.fromFile(file)) } catch (e: ScanFailure) { null }
    }

    fun takePhoto() {
        if (busy) return
        val file = try {
            MeterScanner.newTempFile(context)
        } catch (e: ScanFailure) {
            onFailure(e)
            return
        }
        busy = true
        CameraLog.d(ScanStage.CAPTURE, "takePicture")
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    busy = false
                    CameraLog.d(ScanStage.CAPTURE, "saved, bytes=${file.length()}")
                    val problem = ScanErrors.checkPhotoSize(file.length())
                    if (problem != null) {
                        CameraLog.e(ScanStage.CHECK_SIZE, "bad photo size=${file.length()}")
                        file.delete()
                        onFailure(problem)
                    } else {
                        holder.file = file
                        captured = file
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    busy = false
                    file.delete()
                    CameraLog.e(ScanStage.CAPTURE, "ImageCapture error code=${exception.imageCaptureError}", exception)
                    onFailure(ScanErrors.from(ScanStage.CAPTURE, exception))
                }
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
        if (!reviewing) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            Text(
                "Наведите камеру на дисплей тонометра так, чтобы все цифры были видны",
                color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.statusBarsPadding().padding(16.dp).align(Alignment.TopCenter).background(Color.Black.copy(alpha = .45f), MaterialTheme.shapes.medium).padding(10.dp),
            )
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = ::takePhoto, enabled = !busy, shape = CircleShape, modifier = Modifier.padding(bottom = 12.dp)) {
                    Text(if (busy) "…" else "Снять", modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                }
                OutlinedButton(onClick = onCancel) { Text("Отмена", color = Color.White) }
            }
        } else {
            thumbnail?.let { Image(it.asImageBitmap(), contentDescription = "Снимок", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = {
                    holder.file?.delete()
                    holder.file = null
                    captured = null
                }, modifier = Modifier.weight(1f)) { Text("Переснять", color = Color.White) }
                Button(onClick = {
                    val file = captured ?: return@Button
                    holder.handedOver = true
                    onCaptured(file)
                }, modifier = Modifier.weight(1f)) { Text("Использовать") }
            }
        }
    }
}
