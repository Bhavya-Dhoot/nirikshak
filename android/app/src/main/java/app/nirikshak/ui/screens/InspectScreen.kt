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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import app.nirikshak.ui.doodle.DoodleIcons
import app.nirikshak.ui.doodle.StickyNote
import app.nirikshak.ui.doodle.dotGrid
import app.nirikshak.ui.doodle.waveLinePath
import app.nirikshak.ui.doodle.wobblyBorder
import app.nirikshak.ui.doodle.wobblyCircle
import app.nirikshak.ui.doodle.wobblyRectPath
import app.nirikshak.ui.theme.Nk
import java.util.concurrent.Executors

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun InspectScreen(graph: AppGraph, busy: Boolean, onImage: (Bitmap, InspectContext) -> Unit, onGoSetup: () -> Unit) {
    val sel by graph.selection.collectAsStateWithLifecycle()
    val ctx = sel
    val nk = Nk.palette
    if (ctx == null) {
        EmptyView(
            "Pick a line, SKU and batch first", "Inspect needs to know which batch the pack belongs to.",
            icon = DoodleIcons.Camera, actionLabel = "Go to Setup", onAction = onGoSetup,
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

    Box(Modifier.fillMaxSize().background(if (hasPermission) Color.Black else nk.paper)) {
        if (hasPermission) {
            CameraPreview(onReady = { imageCapture = it })
            FrameGuide()
        } else {
            Column(
                Modifier.fillMaxSize().dotGrid(nk.dot).padding(24.dp).padding(top = 60.dp, bottom = 150.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(DoodleIcons.Warning, null, Modifier.size(56.dp), tint = nk.stampReview)
                Spacer(Modifier.height(12.dp))
                Text("Camera permission needed", style = MaterialTheme.typography.titleLarge, color = nk.ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Nirikshak photographs the pack label on this device. Photos stay on the device unless a cloud second opinion " +
                        "is configured to send them. You can also pick a seed label from the gallery.",
                    color = nk.inkSoft, style = MaterialTheme.typography.bodyMedium,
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

        // Top overlay: context on an opaque notebook strip, then the hold stamp
        Column(Modifier.fillMaxWidth().align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(nk.paperRaised).wavyEdge(nk.ink, atBottom = true).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val skuName = skus.firstOrNull { it.id == ctx.skuId }?.name ?: ctx.skuId
                Column(Modifier.weight(1f)) {
                    Text(skuName, color = nk.ink, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text("${ctx.line} · Shift ${ctx.shift} · ${ctx.batchId}", color = nk.inkSoft, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (batch?.status == "hold") HoldBanner(ctx.batchId)
        }

        // Bottom controls on an opaque notebook panel
        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(nk.paperRaised).wavyEdge(nk.ink, atBottom = false)
                .padding(top = 12.dp, bottom = 14.dp),
        ) {
            captureError?.let {
                Box(Modifier.padding(horizontal = 16.dp)) { MessageRow(it, true) }
            }
            if (last != null) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Last", color = nk.inkSoft, style = MaterialTheme.typography.labelMedium)
                    VerdictBadge(last.verdict, seed = last.id.hashCode())
                    val d = displaySource(last)
                    SourceChip(d.source, d.model, modelState.state, hasQueuedJob = d.queued)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    IconButton(onClick = pickGallery, modifier = Modifier.size(56.dp)) {
                        Icon(DoodleIcons.Gallery, "Pick a seed label from the gallery", tint = nk.ink, modifier = Modifier.size(32.dp))
                    }
                    Text("Gallery", color = nk.inkSoft, style = MaterialTheme.typography.labelSmall)
                }
                val enabled = !busy && hasPermission && imageCapture != null
                Shutter(enabled) {
                    captureError = null
                    val ic = imageCapture ?: return@Shutter
                    capture(context, ic, { onImage(it, ctx) }, { captureError = it })
                }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Panel edge drawn by hand instead of a straight border. */
private fun Modifier.wavyEdge(color: Color, atBottom: Boolean): Modifier = drawBehind {
    val y = if (atBottom) size.height - 1.5.dp.toPx() else 1.5.dp.toPx()
    drawPath(waveLinePath(0f, size.width, y, if (atBottom) 3 else 8, 1.2.dp.toPx(), 26.dp.toPx()), color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
}

/** Big doodle shutter: hand-drawn ring, highlighter-yellow disc, camera mark. 84 dp, well past the 64 dp floor. */
@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val nk = Nk.palette
    val desc = stringResource(R.string.action_shutter)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        Modifier.size(84.dp)
            .graphicsLayer { val s = if (pressed) 0.94f else 1f; scaleX = s; scaleY = s }
            .semantics { contentDescription = desc }
            .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .wobblyCircle(31, nk.ink, 3.5.dp, if (enabled) nk.highlight else nk.marker2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(DoodleIcons.Camera, null, Modifier.size(38.dp), tint = if (enabled) Color(0xFF1C1B19) else nk.inkSoft)
    }
}

/** Batch on hold: a red rubber stamp, double border, flag, English and Hindi. */
@Composable
fun HoldBanner(batchId: String) {
    val nk = Nk.palette
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = "Batch $batchId is on hold" },
    ) {
        Box(
            Modifier.fillMaxWidth().graphicsLayer { rotationZ = -1.2f }
                .wobblyBorder(61, nk.stampFail, 3.dp, nk.paperRaised, radius = 8.dp).padding(7.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().wobblyBorder(62, nk.stampFail, 1.4.dp, radius = 5.dp).padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(DoodleIcons.Flag, null, Modifier.size(26.dp), tint = nk.stampFail)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Batch $batchId is on HOLD. Do not release packs. / बैच होल्ड पर है",
                    color = nk.stampFail, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                )
            }
        }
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


/** Hand-drawn label frame: dark halo under a highlighter-yellow stroke so it reads on any camera scene. */
@Composable
private fun FrameGuide() {
    val nk = Nk.palette
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val frameW = maxWidth * 0.84f
        val frameH = frameW * 0.78f
        val shift = (-30).dp
        Canvas(Modifier.fillMaxSize()) {
            val w = frameW.toPx(); val h = frameH.toPx()
            val tl = Offset((size.width - w) / 2, (size.height - h) / 2 + shift.toPx())
            val path = wobblyRectPath(w, h, 77, 16.dp.toPx(), 1.6.dp.toPx(), 18.dp.toPx())
            translate(tl.x, tl.y) {
                drawPath(path, Color(0x99000000), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, nk.highlight, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        StickyNote(
            Modifier.align(Alignment.Center).offset(y = shift + frameH / 2 + 40.dp), rotation = -1.5f, seed = 29,
        ) {
            Text("Fit the whole label inside the frame", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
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
