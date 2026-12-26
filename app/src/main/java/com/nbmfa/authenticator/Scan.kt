package com.nbmfa.authenticator

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
    // 扫码页永远深色：相机画面上的玻璃与文字按深色 Palette 取色，不跟随主题
    CompositionLocalProvider(LocalPalette provides DarkPalette) {
        ScanBody(active, onClose, onDecoded, onManual, onMessage)
    }
}

@Composable
private fun ScanBody(
    active: Boolean,
    onClose: () -> Unit,
    onDecoded: (String) -> Unit,
    onManual: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var deniedOnce by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) deniedOnce = true
    }
    LaunchedEffect(Unit) { if (!granted) permLauncher.launch(Manifest.permission.CAMERA) }

    // 从系统设置回到页面时重新检查权限
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activity = context as? android.app.Activity
    val permanentlyDenied = !granted && deniedOnce && activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)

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

    val p = palette()
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val viewfinder = minOf(232.dp, maxHeight * 0.32f)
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

        // 取景框四角（没有权限时不画，避免和权限提示叠在一起）
        if (granted) {
            Canvas(Modifier.align(Alignment.Center).size(viewfinder)) {
                val len = 28.dp.toPx()
                val sw = 3.dp.toPx()
                val w = this.size.width
                val h = this.size.height
                val i = sw / 2f
                fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                    drawLine(p.brass, Offset(x, y), Offset(x + dx, y), sw, StrokeCap.Round)
                    drawLine(p.brass, Offset(x, y), Offset(x, y + dy), sw, StrokeCap.Round)
                }
                corner(i, i, len, len)
                corner(w - i, i, -len, len)
                corner(i, h - i, len, -len)
                corner(w - i, h - i, -len, -len)
            }
        }

        if (!granted) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("需要相机权限才能扫码", color = p.t1, fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (permanentlyDenied) "去系统设置" else "点这里再试一次",
                    color = p.brass,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable {
                        if (permanentlyDenied) {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        } else {
                            permLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                )
            }
        }

        // 顶部玻璃条（压在相机画面上，加一层 scrim 才读得清）
        Box(
            Modifier.align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color(0x00000000))))
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Glass(Modifier, radius = 24.dp) {
                    Box(
                        Modifier.size(48.dp).clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) { Ico(R.drawable.ic_close, p.t1) }
                }
                Spacer(Modifier.weight(1f))
                Text("扫码添加", color = p.t1, fontSize = 15.sp)
                Spacer(Modifier.weight(1f))
                Glass(Modifier, radius = 24.dp) {
                    Box(
                        Modifier.size(48.dp).clickable(enabled = granted) {
                            torch = !torch
                            camera?.cameraControl?.enableTorch(torch)
                        },
                        contentAlignment = Alignment.Center,
                    ) { Ico(R.drawable.ic_torch, if (torch) p.brass else p.t1) }
                }
            }
        }

        // 底部面板，外侧再加一层反向 scrim
        Box(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0x00000000), Color(0xCC000000))))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
        ) {
            Glass(Modifier.fillMaxWidth(), radius = 28.dp) {
                Column(Modifier.padding(16.dp)) {
                    Text("将二维码放入框内", color = p.t2, fontSize = 13.sp)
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
                    Text("支持 otpauth:// 链接与 Google 迁移二维码", color = p.t3, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ScanAction(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    val p = palette()
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(p.field)
            .border(1.dp, p.hair, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ico(icon, p.t2, 20.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, color = p.t1, fontSize = 12.sp)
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
    val luma = remember { LumaBuffer() }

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
                    val raw = analyzeYuv(image, luma)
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

/** 每帧复用同一份亮度缓冲，只有尺寸变化时才重新分配。 */
private class LumaBuffer {
    var data = ByteArray(0)
    var row = ByteArray(0)
}

private fun analyzeYuv(image: ImageProxy, buf: LumaBuffer): String? {
    val plane = image.planes[0]
    val width = image.width
    val height = image.height
    val buffer = plane.buffer
    val rowStride = plane.rowStride
    val n = width * height
    if (buf.data.size != n) buf.data = ByteArray(n)
    val data = buf.data
    if (rowStride == width) {
        buffer.get(data, 0, min(buffer.remaining(), data.size))
    } else {
        if (buf.row.size != rowStride) buf.row = ByteArray(rowStride)
        val row = buf.row
        var offset = 0
        for (y in 0 until height) {
            buffer.position(y * rowStride)
            val count = min(rowStride, buffer.remaining())
            buffer.get(row, 0, count)
            val len = min(width, count)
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
