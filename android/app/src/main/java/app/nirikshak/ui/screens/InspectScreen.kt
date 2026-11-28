package app.nirikshak.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nirikshak.R
import app.nirikshak.data.AppGraph
import app.nirikshak.data.InspectContext
import app.nirikshak.ui.components.BigButton
import app.nirikshak.ui.components.EmptyView
import app.nirikshak.ui.components.SourceChip
import app.nirikshak.ui.components.VerdictBadge
import app.nirikshak.ui.components.displaySource
import app.nirikshak.ui.theme.NkColors
import java.util.concurrent.Executors

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun InspectScreen(graph: AppGraph, busy: Boolean, onImage: (Bitmap, InspectContext) -> Unit, onGoSetup: () -> Unit) {
    val sel by graph.selection.collectAsStateWithLifecycle()
    val ctx = sel
    if (ctx == null) {
        EmptyView(
            "Pick a line, SKU and batch first", "Inspect needs to know which batch the pack belongs to.",
            icon = Icons.Filled.CameraAlt, actionLabel = "Go to Setup", onAction = onGoSetup,
        )
        return
    }
    val context = LocalContext.current
    val batch by remember(ctx.batchId) { graph.batch(ctx.batchId) }.collectAsStateWithLifecycle(initialValue = null)
    val skus by graph.skus.collectAsStateWithLifecycle()
    val modelState by graph.model.collectAsStateWithLifecycle()
    val today by remember { graph.todayInspections() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val last = today.firstOrNull()

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionAsked by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it; permissionAsked = true
    }
    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    var captureError by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            runCatching { decodeScaled(context, uri) }
                .onSuccess { onImage(it, ctx) }
                .onFailure { captureError = "Could not open that image." }
        }
    }
    val pickGallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            CameraPreview(onReady = { imageCapture = it })
            FrameGuide()
        } else {
            Column(
                Modifier.fillMaxSize().padding(24.dp).padding(bottom = 140.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Warning, null, Modifier.size(48.dp), tint = NkColors.Queued)
                Spacer(Modifier.height(12.dp))
                Text("Camera permission needed", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Nirikshak photographs the pack label on this device. Photos stay on the device unless a cloud second opinion " +
                        "is configured to send them. You can also pick a seed label from the gallery.",
                    color = Color(0xFFCBD5E1), style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                BigButton("Allow camera", { permissionLauncher.launch(Manifest.permission.CAMERA) })
                if (permissionAsked) {
                    Spacer(Modifier.height(8.dp))
                    BigButton("Open app settings", {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }, outlined = true)
                }
            }
        }

        // Top overlay: context + hold banner
        Column(Modifier.fillMaxWidth().align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xCC0F172A)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val skuName = skus.firstOrNull { it.id == ctx.skuId }?.name ?: ctx.skuId
                Column(Modifier.weight(1f)) {
                    Text(skuName, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("${ctx.line} · Shift ${ctx.shift} · ${ctx.batchId}", color = Color(0xFFCBD5E1), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (batch?.status == "hold") HoldBanner(ctx.batchId)
        }

        // Bottom controls
        Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(Color(0xCC0F172A)).padding(vertical = 14.dp)) {
            captureError?.let {
                Text(it, color = Color(0xFFFCA5A5), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            if (last != null) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Last", color = Color(0xFFCBD5E1), style = MaterialTheme.typography.labelMedium)
                    VerdictBadge(last.verdict)
                    val d = displaySource(last)
                    SourceChip(d.source, d.model, modelState.state, hasQueuedJob = d.queued)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    IconButton(onClick = pickGallery, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Filled.PhotoLibrary, "Pick a seed label from the gallery", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Text("Gallery", color = Color(0xFFCBD5E1), style = MaterialTheme.typography.labelSmall)
                }
                val shutterDesc = stringResource(R.string.action_shutter)
                Box(
                    Modifier.size(84.dp)
                        .semantics { contentDescription = shutterDesc }
                        .border(4.dp, Color.White, CircleShape).padding(7.dp)
                        .clip(CircleShape).background(if (busy || !hasPermission || imageCapture == null) Color(0xFF64748B) else Color.White)
                        .clickable(enabled = !busy && hasPermission && imageCapture != null) {
                            captureError = null
                            val ic = imageCapture ?: return@clickable
                            capture(context, ic, { onImage(it, ctx) }, { captureError = it })
                        },
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun HoldBanner(batchId: String) {
    Row(
        Modifier.fillMaxWidth().background(NkColors.Fail).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { contentDescription = "Batch $batchId is on hold" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Warning, null, tint = Color.White)
        Spacer(Modifier.width(10.dp))
        Text(
            "Batch $batchId is on HOLD. Do not release packs. / बैच होल्ड पर है",
            color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun CameraPreview(onReady: (ImageCapture) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            val p = try { future.get() } catch (e: Exception) { android.util.Log.e("Nirikshak", "Camera provider failed", e); return@addListener }
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
            try {
                p.unbindAll()
                p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                onReady(capture)
            } catch (e: Exception) {
                android.util.Log.e("Nirikshak", "Camera bind failed", e)
                // No back camera (emulator without one): leave preview black; gallery fallback still works.
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }
    AndroidView({ previewView }, Modifier.fillMaxSize())
}

@Composable
private fun FrameGuide() {
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width * 0.84f
            val h = w * 0.78f
            val tl = Offset((size.width - w) / 2, (size.height - h) / 2 - 30.dp.toPx())
            val len = 36.dp.toPx()
            val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            val c = Color.White
            fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                drawLine(c, Offset(x, y), Offset(x + dx * len, y), stroke.width, StrokeCap.Round)
                drawLine(c, Offset(x, y), Offset(x, y + dy * len), stroke.width, StrokeCap.Round)
            }
            corner(tl.x, tl.y, 1f, 1f); corner(tl.x + w, tl.y, -1f, 1f)
            corner(tl.x, tl.y + h, 1f, -1f); corner(tl.x + w, tl.y + h, -1f, -1f)
            drawRoundRect(Color(0x33FFFFFF), tl, Size(w, h), CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
        Text(
            "Fit the whole label inside the frame",
            color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.Center).offset(y = (-200).dp)
                .background(Color(0x990F172A), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

private fun capture(context: Context, ic: ImageCapture, onBitmap: (Bitmap) -> Unit, onError: (String) -> Unit) {
    val main = ContextCompat.getMainExecutor(context)
    ic.takePicture(main, object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            try {
                val raw = image.toBitmap()
                val m = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                onBitmap(scaleDown(rotated, MAX_DIM))
            } catch (e: Exception) {
                onError("Could not read the photo.")
            } finally {
                image.close()
            }
        }

        override fun onError(exception: ImageCaptureException) {
            onError("Camera error. Try again.")
        }
    })
}

private const val MAX_DIM = 1600

private fun scaleDown(b: Bitmap, max: Int): Bitmap {
    val longest = maxOf(b.width, b.height)
    if (longest <= max) return b
    val f = max.toFloat() / longest
    return Bitmap.createScaledBitmap(b, (b.width * f).toInt(), (b.height * f).toInt(), true)
}

private fun decodeScaled(context: Context, uri: Uri): Bitmap {
    val src = ImageDecoder.createSource(context.contentResolver, uri)
    return ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > MAX_DIM) {
            val f = MAX_DIM.toFloat() / longest
            decoder.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt())
        }
    }
}
