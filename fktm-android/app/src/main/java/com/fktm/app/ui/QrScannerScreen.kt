package com.fktm.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.TorchState
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 扫二维码（只认 QR）。
 *
 * 用 CameraX 出帧 + ZXing 纯 Java 解码，**不依赖 Google Play 服务** ——
 * 国内 ROM 上 ML Kit 不一定能用，而扫个 QR 也不需要它。
 *
 * 识别成功后立刻回调并把分析器关掉（`found` 一次性），避免同一张码触发多次。
 */
@Composable
fun QrScannerScreen(
    onDetected: (String) -> Unit,
    onManualInput: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    val found = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    DisposableEffect(granted, lifecycleOwner) {
        if (!granted) return@DisposableEffect onDispose { }
        val disposed = AtomicBoolean(false)
        val main = ContextCompat.getMainExecutor(context)
        val future = runCatching { ProcessCameraProvider.getInstance(context) }.getOrNull()
        if (future == null) {
            cameraFailed = true
            return@DisposableEffect onDispose { }
        }
        future.addListener({
            if (disposed.get()) return@addListener
            val provider = runCatching { future.get() }.getOrElse {
                cameraFailed = true
                return@addListener
            }
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            val decoder = QrFrameDecoder()
            analysis.setAnalyzer(executor) { proxy ->
                val text = try {
                    if (found.get() || disposed.get() || !decoder.shouldAnalyze(proxy.imageInfo.timestamp)) return@setAnalyzer
                    val y = proxy.planes[0]
                    decoder.decode(y.buffer, proxy.width, proxy.height, y.rowStride, y.pixelStride)
                } finally {
                    proxy.close()
                }
                if (text != null && found.compareAndSet(false, true)) {
                    main.execute { if (!disposed.get()) onDetected(text) }
                }
            }
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            }.onFailure { cameraFailed = true }
        }, main)

        onDispose {
            disposed.set(true)
            camera?.cameraControl?.enableTorch(false)
            camera = null
            runCatching {
                if (future.isDone) future.get().unbindAll()
            }
        }
    }

    DisposableEffect(camera, lifecycleOwner) {
        val state = camera?.cameraInfo?.torchState
        val observer = androidx.lifecycle.Observer<Int> { torchOn = it == TorchState.ON }
        state?.observe(lifecycleOwner, observer)
        onDispose { state?.removeObserver(observer) }
    }

    Box(Modifier.fillMaxSize()) {
        if (granted && !cameraFailed) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (cameraFailed) "相机不可用，请手动输入设备号" else "需要相机权限才能扫码", fontSize = 15.sp)
                if (!granted) Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                    Text("授予权限")
                }
                Button(onClick = onManualInput) { Text("手动输入") }
            }
        }

        if (granted && !cameraFailed) Text(
            "将饮水机二维码对准画面中央",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp),
        )
        camera?.takeIf { it.cameraInfo.hasFlashUnit() }?.let { active ->
            Button(
                onClick = { active.cameraControl.enableTorch(!torchOn) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp),
            ) { Text(if (torchOn) "关闭手电筒" else "打开手电筒") }
        }
        Button(
            onClick = onClose,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
        ) {
            Text("取消")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            found.set(true)
            executor.shutdownNow()
        }
    }
}
