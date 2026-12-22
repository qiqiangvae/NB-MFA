package com.nbmfa.authenticator

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlin.math.min

@Composable
fun ScanScreen(
    active: Boolean,
    onClose: () -> Unit,
    onDecoded: (String) -> Unit,
    onManual: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permLauncher.launch(Manifest.permission.CAMERA) }

    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    var scanEnabled by remember { mutableStateOf(true) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(scanEnabled, active) {
        if (!scanEnabled && active) {
            kotlinx.coroutines.delay(200)
            scanEnabled = true
        }
    }

    val albumLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            val raw = decodeImageUri(context, uri)
            if (raw == null) onMessage("照片里没有找到二维码") else onDecoded(raw)
        }
    }
    val gallery = {
        albumLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraPreview(
                active = active,
                scanEnabled = scanEnabled,
                onCamera = { camera = it },
                onCode = { raw ->
                    if (scanEnabled) {
                        scanEnabled = false
                        onDecoded(raw)
                    }
                },
            )
        }

        // 取景框四角
        Canvas(Modifier.align(Alignment.Center).size(232.dp)) {
            val len = 28.dp.toPx()
            val sw = 3.dp.toPx()
            val w = size.width
            val h = size.height
            val c = C.brass
            fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                drawLine(c, Offset(x, y), Offset(x + dx, y), sw, StrokeCap.Round)
                drawLine(c, Offset(x, y), Offset(x, y + dy), sw, StrokeCap.Round)
            }
            corner(0f, 0f, len, len)
            corner(w, 0f, -len, len)
            corner(0f, h, len, -len)
            corner(w, h, -len, -len)
        }

        if (!granted) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("需要相机权限才能扫码", color = C.t1, fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "点这里再试一次",
                    color = C.brass,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { permLauncher.launch(Manifest.permission.CAMERA) },
                )
            }
        }

        // 顶部玻璃条
        Row(
            Modifier.align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glass(Modifier, radius = 22.dp) {
                Box(
                    Modifier.size(44.dp).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Ico(R.drawable.ic_close, C.t1) }
            }
            Spacer(Modifier.weight(1f))
            Text("扫码添加", color = C.t1, fontSize = 15.sp)
            Spacer(Modifier.weight(1f))
            Glass(Modifier, radius = 22.dp) {
                Box(
                    Modifier.size(44.dp).clickable(enabled = granted) {
                        torch = !torch
                        camera?.cameraControl?.enableTorch(torch)
                    },
                    contentAlignment = Alignment.Center,
                ) { Ico(R.drawable.ic_torch, if (torch) C.brass else C.t1) }
            }
        }

        // 底部玻璃面板
        Glass(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            radius = 26.dp,
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("将二维码放入框内", color = C.t2, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScanAction(R.drawable.ic_image, "相册选图", Modifier.weight(1f)) { gallery() }
                    ScanAction(R.drawable.ic_link, "粘贴链接", Modifier.weight(1f)) {
                        val text = clipboard.getText()?.text?.trim().orEmpty()
                        if (text.isEmpty()) onMessage("剪贴板里没有内容") else onDecoded(text)
                    }
                    ScanAction(R.drawable.ic_keyboard, "手动输入", Modifier.weight(1f)) { onManual() }
                }
                Spacer(Modifier.height(10.dp))
                Text("支持 otpauth:// 链接与 Google 迁移二维码", color = C.t3, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ScanAction(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x14FFFFFF))
            .border(1.dp, C.hair, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ico(icon, C.t2, 20.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, color = C.t1, fontSize = 12.sp)
    }
}

@Composable
private fun CameraPreview(
    active: Boolean,
    scanEnabled: Boolean,
    onCamera: (androidx.camera.core.Camera) -> Unit,
    onCode: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    val scanEnabledRef = remember { mutableStateOf(scanEnabled) }
    scanEnabledRef.value = scanEnabled

    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    LaunchedEffect(active, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        val provider = ProcessCameraProvider.getInstance(context).get()
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(executor) { image ->
            try {
                if (scanEnabledRef.value) {
                    val raw = analyzeYuv(image)
                    if (raw != null) ContextCompat.getMainExecutor(context).execute { onCode(raw) }
                }
            } finally {
                image.close()
            }
        }
        try {
            provider.unbindAll()
            val cam = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis,
            )
            onCamera(cam)
        } catch (e: Exception) {
            // 没有相机或绑定失败时保持页面可用，用户仍可相册/手动导入
        }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

private fun analyzeYuv(image: ImageProxy): String? {
    val plane = image.planes[0]
    val width = image.width
    val height = image.height
    val buffer = plane.buffer
    val rowStride = plane.rowStride
    val data = ByteArray(width * height)
    if (rowStride == width) {
        buffer.get(data, 0, min(buffer.remaining(), data.size))
    } else {
        val row = ByteArray(rowStride)
        var offset = 0
        for (y in 0 until height) {
            buffer.position(y * rowStride)
            val n = min(rowStride, buffer.remaining())
            buffer.get(row, 0, n)
            val len = min(width, n)
            System.arraycopy(row, 0, data, offset, len)
            offset += len
        }
    }
    return decodeLuminance(data, width, height)
}

fun decodeImageUri(context: android.content.Context, uri: Uri): String? {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > 1600 || opts.outHeight / sample > 1600) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        decodeBitmap(bmp)
    } catch (e: Exception) {
        null
    }
}
