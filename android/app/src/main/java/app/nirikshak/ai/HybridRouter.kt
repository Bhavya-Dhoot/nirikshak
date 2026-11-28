package app.nirikshak.ai

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import app.nirikshak.data.ModelState
import app.nirikshak.data.ModelStatus
import app.nirikshak.data.OfflineException
import app.nirikshak.data.RouterRun
import app.nirikshak.domain.DefectClass
import app.nirikshak.domain.ExtractionParser
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.data.InspectStage
import app.nirikshak.domain.Mode
import app.nirikshak.domain.ParseResult
import app.nirikshak.domain.Reason
import app.nirikshak.domain.Sku
import app.nirikshak.domain.Task
import com.google.firebase.Firebase
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceExtension
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.OnDeviceModelOption
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import com.google.firebase.ai.InferenceSource as SdkSource

/** Maps the SDK's InferenceSource (a plain class, not an enum) to the contract enum. */
@OptIn(PublicPreviewAPI::class)
internal fun mapInferenceSource(s: SdkSource?): InferenceSource = when (s) {
    SdkSource.ON_DEVICE -> InferenceSource.ON_DEVICE
    SdkSource.IN_CLOUD -> InferenceSource.IN_CLOUD
    else -> InferenceSource.NONE
}

/** Maps the Remote Config category string to the SDK option (unknown -> STABLE, the SDK default). */
@OptIn(PublicPreviewAPI::class)
internal fun mapModelOption(category: String): OnDeviceModelOption = when (category.trim().uppercase()) {
    "PREVIEW" -> OnDeviceModelOption.PREVIEW
    "PREVIEW_FAST" -> OnDeviceModelOption.PREVIEW_FAST
    else -> OnDeviceModelOption.STABLE
}

/** Everything the router needs to know about the moment of the call. */
data class CallEnv(
    val online: Boolean,
    val forceCloud: Boolean,
    val model: ModelStatus,
    val cfg: RoutingConfig,
    val foreground: Boolean = true,
    val logEvents: Boolean = true,
    val refId: String? = null,
)

data class RoutingEvent(
    val task: Task, val modeRequested: Mode, val inferenceSource: InferenceSource, val reason: Reason,
    val latencyMs: Long, val tokensEst: Int, val model: String, val online: Boolean,
    val bytesToCloud: Long, val imageSentToCloud: Boolean, val refId: String?,
)

fun interface RoutingEventSink { fun log(e: RoutingEvent) }

data class T1Outcome(
    val extracted: Extracted?,            // null: no reading (queued, or schema escalation failed)
    val inferenceSource: InferenceSource,
    val model: String,
    val latencyMs: Long,
    val mode: Mode,
    val reason: Reason,
    val tokensEst: Int,
    val jobReason: String?,               // SecondOpinion reason when a deferred cloud read must be queued
    val bytesToCloud: Long,
    val imageSentToCloud: Boolean,
    val quotaRetryMs: Long? = null,       // set when the cloud call hit a 429 (the outcome is then a NO_LOCAL_MODEL deferral)
)

data class CloudRun<T>(
    val data: T, val model: String, val latencyMs: Long, val tokensEst: Int,
    val bytesToCloud: Long, val imageSentToCloud: Boolean,
)

/**
 * The ONLY file that calls the Firebase AI Logic SDK (ModelLifecycle gets the SDK's OnDeviceExtension handle from
 * [onDeviceExtension]; it never builds models).
 *
 * On-device attempts use InferenceMode.ONLY_ON_DEVICE and cloud attempts a plain cloud model, and this class does the
 * falling back itself. PREFER_ON_DEVICE inside the SDK would swallow BUSY / quota / background errors into a silent cloud
 * fallback, and the routing policy needs to see them (backoff, reasons, offline handling).
 */
@OptIn(PublicPreviewAPI::class)
class HybridRouter(
    private val prompts: Prompts,
    private val schemas: Schemas,
    private val events: RoutingEventSink?,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private enum class Shape { T1_OBJECT, T2_OBJECT, JSON_TEXT, TEXT }

    private sealed interface Attempt {
        class Got(val text: String, val source: InferenceSource) : Attempt
        class Failed(val kind: Fail, val quotaMs: Long? = null) : Attempt
    }

    private enum class Fail { BUSY, QUOTA, BACKGROUND, LOCAL_UNUSABLE, CLOUD_ERROR }

    private class Orch<R>(
        val data: R?, val source: InferenceSource, val model: String, val latencyMs: Long, val mode: Mode,
        val reason: Reason, val tokensEst: Int, val jobReason: String?, val bytes: Long, val imageSent: Boolean,
        val quotaMs: Long? = null,
    )

    private val ai by lazy { Firebase.ai(backend = GenerativeBackend.googleAI()) }
    private val models = ConcurrentHashMap<String, GenerativeModel>()
    private val json = Json { encodeDefaults = true }
    private val objectPathFailures = AtomicInteger(0)

    private fun onDeviceModel(cfg: RoutingConfig, maxOut: Int): GenerativeModel =
        models.getOrPut("od|${cfg.cloudLiteModelName}|${cfg.ondeviceModelCategory}|$maxOut") {
            ai.generativeModel(
                modelName = cfg.cloudLiteModelName,
                onDeviceConfig = OnDeviceConfig(
                    mode = InferenceMode.ONLY_ON_DEVICE,
                    maxOutputTokens = maxOut,
                    temperature = 0f,
                    modelOption = mapModelOption(cfg.ondeviceModelCategory),
                ),
            )
        }

    private fun cloudModel(name: String, jsonOut: Boolean): GenerativeModel =
        models.getOrPut("cl|$name|$jsonOut") {
            ai.generativeModel(
                modelName = name,
                generationConfig = if (jsonOut) generationConfig { responseMimeType = "application/json" } else null,
            )
        }

    /** Handle for ModelLifecycle: the on-device extension of the same model instance used for inference. */
    fun onDeviceExtension(cfg: RoutingConfig): OnDeviceExtension? =
        try { onDeviceModel(cfg, T1_MAX_OUT).onDeviceExtension } catch (e: Exception) {
            Log.w(TAG, "no on-device extension: ${e.message}")
            null
        }

    // ---------------------------------------------------------------- T1

    suspend fun extractT1(
        image: Bitmap, sku: Sku, env: CallEnv,
        onStage: (InspectStage) -> Unit = {},
        cloudOnlyReason: Reason? = null,
    ): T1Outcome {
        val small = downscale(image, MAX_EDGE)
        val full = prompts.t1(env.cfg.promptT1Version, sku)
        val o = orchestrate(
            task = Task.T1, shape = Shape.T1_OBJECT, full = full, short = prompts.t1Short(sku), bitmap = small,
            env = env, forcedCloudReason = cloudOnlyReason, maxOut = T1_MAX_OUT, cloudModelName = env.cfg.cloudLiteModelName,
            parse = { (ExtractionParser.parseT1(it) as? ParseResult.Ok)?.extracted }, onStage = onStage,
        )
        return T1Outcome(o.data, o.source, o.model, o.latencyMs, o.mode, o.reason, o.tokensEst, o.jobReason, o.bytes, o.imageSent, o.quotaMs)
    }

    // ---------------------------------------------------------------- T2

    /** On-device preferred. source NONE means it could not run (offline, no local model): the caller keeps the note only. */
    suspend fun classifyNote(note: String, env: CallEnv): RouterRun<DefectClass> {
        val o = orchestrate(
            task = Task.T2, shape = Shape.T2_OBJECT, full = prompts.t2(note), short = null, bitmap = null, env = env,
            forcedCloudReason = null, maxOut = 32, cloudModelName = env.cfg.cloudLiteModelName,
            parse = { ExtractionParser.parseT2(it) }, onStage = {},
        )
        o.quotaMs?.let { throw QuotaException(it) }
        return RouterRun(o.data ?: DefectClass.OTHER, o.source, o.model, o.latencyMs, o.mode, o.reason, o.tokensEst)
    }

    // ---------------------------------------------------------------- cloud-only tasks

    suspend fun secondOpinion(
        skuJson: String, extractedJson: String, checksJson: String, image: Bitmap?, env: CallEnv,
    ): CloudRun<T3Parsed> {
        val prompt = prompts.t3(skuJson, extractedJson, checksJson) +
            "\nRespond with one JSON object only, matching this schema: " + schemas.schemaText("T3")
        val small = image?.let { downscale(it, MAX_EDGE) }
        return cloudOnly(Task.T3, prompt, small, env, env.cfg.cloudModelName) { ResponseParsers.parseT3(it) }
    }

    suspend fun capa(batchJson: String, inspectionsJson: String, env: CallEnv): CloudRun<JsonObject> {
        val prompt = prompts.t4(batchJson, inspectionsJson) +
            "\nRespond with one JSON object only, matching this schema: " + schemas.schemaText("T4")
        return cloudOnly(Task.T4, prompt, null, env, env.cfg.cloudModelName) { ResponseParsers.parseCapa(it) }
    }

    suspend fun explainHindi(failedChecksJson: String, skuName: String, env: CallEnv): RouterRun<String> {
        val prompt = prompts.t6(failedChecksJson, skuName)
        val r = try {
            // Interactive: the inspector waits for this, so it uses the fast model (measured 1.1 s vs 87 s).
            cloudOnly(Task.T6, prompt, null, env, env.cfg.cloudLiteModelName, jsonOut = false) { it.trim() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            quotaRetryMs(e)?.let { throw QuotaException(it) }
            throw e
        }
        return RouterRun(r.data, InferenceSource.IN_CLOUD, r.model, r.latencyMs, Mode.ONLY_IN_CLOUD, Reason.POLICY, r.tokensEst)
    }

    private suspend fun <R> cloudOnly(
        task: Task, prompt: String, bitmap: Bitmap?, env: CallEnv, modelName: String, jsonOut: Boolean = true,
        parse: (String) -> R,
    ): CloudRun<R> {
        val tokens = TokenEstimator.estimate(prompt, if (bitmap != null) 1 else 0)
        val d = RoutingPolicy.decide(RouteInput(task, Platform.android, env.online, tokens, forceCloud = env.forceCloud), env.cfg)
        if (d.mode == Mode.QUEUE) {
            emit(env, RoutingEvent(task, Mode.QUEUE, InferenceSource.NONE, d.reason, 0, tokens, "", env.online, 0, false, env.refId))
            throw OfflineException()
        }
        val bytes = utf8(prompt) + (bitmap?.let { jpegSize(it) } ?: 0)
        val start = SystemClock.elapsedRealtime()
        try {
            val r = cloudModel(modelName, jsonOut).generateContent(content {
                if (bitmap != null) image(bitmap)
                text(prompt)
            })
            val out = parse(r.text ?: throw ModelOutputException("empty response"))
            val ms = SystemClock.elapsedRealtime() - start
            emit(env, RoutingEvent(task, d.mode, InferenceSource.IN_CLOUD, d.reason, ms, tokens, modelName, env.online, bytes, bitmap != null, env.refId))
            return CloudRun(out, modelName, ms, tokens, bytes, bitmap != null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val ms = SystemClock.elapsedRealtime() - start
            emit(env, RoutingEvent(task, d.mode, InferenceSource.NONE, d.reason, ms, tokens, modelName, env.online, bytes, bitmap != null, env.refId))
            throw e
        }
    }

    // ---------------------------------------------------------------- shared T1/T2 orchestration

    private suspend fun <R> orchestrate(
        task: Task, shape: Shape, full: String, short: String?, bitmap: Bitmap?, env: CallEnv,
        forcedCloudReason: Reason?, maxOut: Int, cloudModelName: String,
        parse: (String) -> R?, onStage: (InspectStage) -> Unit,
    ): Orch<R> {
        val cfg = env.cfg
        val start = SystemClock.elapsedRealtime()
        val tokens = TokenEstimator.estimate(full, if (bitmap != null) 1 else 0)
        val localUsable = env.model.state == ModelState.AVAILABLE
        val localName = env.model.baseModelName ?: "on-device"

        var d = if (forcedCloudReason != null) {
            if (env.online) RouteDecision(Mode.ONLY_IN_CLOUD, forcedCloudReason) else RouteDecision(Mode.QUEUE, Reason.OFFLINE_QUEUED)
        } else {
            RoutingPolicy.decide(RouteInput(task, Platform.android, env.online, tokens, forceCloud = env.forceCloud), cfg)
        }
        if (d.mode == Mode.PREFER_ON_DEVICE && (!localUsable || !env.foreground)) {
            val r = if (!localUsable) Reason.NO_LOCAL_MODEL else Reason.POLICY   // background: never call on-device
            d = if (env.online) RouteDecision(Mode.ONLY_IN_CLOUD, r) else RouteDecision(Mode.QUEUE, r)
        }
        val requested = d.mode
        var mode = d.mode
        var reason = d.reason
        var prompt = full
        var failures = 0
        var bytes = 0L
        var imageSent = false
        val imageBytes by lazy { bitmap?.let { jpegSize(it) } ?: 0L }
        val noLocalJob = if (!localUsable) "NO_LOCAL_MODEL" else "SCHEMA_ESCALATE"

        fun done(data: R?, source: InferenceSource, model: String, jobReason: String?, finalReason: Reason, quotaMs: Long? = null): Orch<R> {
            val ms = SystemClock.elapsedRealtime() - start
            emit(env, RoutingEvent(task, requested, source, finalReason, ms, tokens, model, env.online, bytes, imageSent, env.refId))
            return Orch(data, source, model, ms, requested, finalReason, tokens, jobReason, bytes, imageSent, quotaMs)
        }

        if (mode == Mode.QUEUE) return done(null, InferenceSource.NONE, "", "NO_LOCAL_MODEL", reason)

        while (true) {
            val attempt: Attempt = if (mode == Mode.PREFER_ON_DEVICE) {
                onStage(InspectStage.RUNNING_ON_DEVICE)
                runOnDevice(shape, prompt, bitmap, cfg, maxOut)
            } else {
                onStage(InspectStage.RUNNING_IN_CLOUD)
                bytes += utf8(prompt) + imageBytes
                imageSent = imageSent || bitmap != null
                runCloud(shape, prompt, bitmap, cloudModelName)
            }
            when (attempt) {
                is Attempt.Got -> {
                    val parsed = parse(attempt.text)
                    if (parsed != null) {
                        val model = if (attempt.source == InferenceSource.ON_DEVICE) localName else cloudModelName
                        return done(parsed, attempt.source, model, null, reason)
                    }
                    failures++
                    val a = RoutingPolicy.onSchemaFailure(minOf(failures, 2), env.online, mode == Mode.ONLY_IN_CLOUD)
                    when (a.action) {
                        SchemaAction.RETRY_SHORT -> {
                            prompt = short ?: full
                            reason = Reason.SCHEMA_RETRY
                            onStage(InspectStage.SCHEMA_RETRY)
                        }
                        SchemaAction.CLOUD -> { mode = Mode.ONLY_IN_CLOUD; prompt = full; reason = Reason.SCHEMA_ESCALATE }
                        SchemaAction.NEEDS_REVIEW -> return done(null, InferenceSource.NONE, "", null, Reason.SCHEMA_ESCALATE)
                        SchemaAction.NEEDS_REVIEW_QUEUE -> return done(null, InferenceSource.NONE, "", "SCHEMA_ESCALATE", Reason.SCHEMA_ESCALATE)
                    }
                }
                is Attempt.Failed -> {
                    if (mode == Mode.PREFER_ON_DEVICE) {
                        reason = when (attempt.kind) {
                            Fail.BUSY -> Reason.BUSY_FALLBACK
                            Fail.QUOTA -> Reason.QUOTA_FALLBACK
                            Fail.BACKGROUND -> Reason.POLICY
                            else -> Reason.NO_LOCAL_MODEL
                        }
                        if (!env.online) return done(null, InferenceSource.NONE, "", "NO_LOCAL_MODEL", reason)
                        mode = Mode.ONLY_IN_CLOUD
                        prompt = full
                    } else {
                        // Free-tier 429: keep the inspector working by deferring exactly like "no local model".
                        attempt.quotaMs?.let { return done(null, InferenceSource.NONE, "", "NO_LOCAL_MODEL", Reason.QUOTA_FALLBACK, it) }
                        return done(null, InferenceSource.NONE, "", noLocalJob, reason)
                    }
                }
            }
        }
    }

    private suspend fun runOnDevice(shape: Shape, prompt: String, bitmap: Bitmap?, cfg: RoutingConfig, maxOut: Int): Attempt {
        val model = try { onDeviceModel(cfg, maxOut) } catch (e: Exception) { return Attempt.Failed(Fail.LOCAL_UNUSABLE) }
        var retry = 0
        while (true) {
            try {
                val (text, src) = generate(model, shape, prompt, bitmap)
                return Attempt.Got(text, src)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val f = OnDeviceErrors.classify(e)
                Log.w(TAG, "on-device failure $f: ${e.javaClass.simpleName} ${e.message}")
                when (f) {
                    OnDeviceFailure.BUSY -> {
                        if (retry < OnDeviceErrors.BUSY_BACKOFF_MS.size) { pause(OnDeviceErrors.BUSY_BACKOFF_MS[retry]); retry++ } else return Attempt.Failed(Fail.BUSY)
                    }
                    OnDeviceFailure.QUOTA_EXCEEDED -> return Attempt.Failed(Fail.QUOTA)
                    OnDeviceFailure.BACKGROUND_BLOCKED -> return Attempt.Failed(Fail.BACKGROUND)
                    else -> return Attempt.Failed(Fail.LOCAL_UNUSABLE)
                }
            }
        }
    }

    private suspend fun runCloud(shape: Shape, prompt: String, bitmap: Bitmap?, modelName: String): Attempt = try {
        val (text, src) = generate(cloudModel(modelName, jsonOut = true), shape, prompt, bitmap)
        Attempt.Got(text, if (src == InferenceSource.NONE) InferenceSource.IN_CLOUD else src)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "cloud failure: ${e.javaClass.simpleName} ${e.message}")
        Attempt.Failed(Fail.CLOUD_ERROR, quotaRetryMs(e))
    }

    /**
     * T1/T2 prefer `generateObject` with the @Generable schema (works on-device and in cloud). If that path throws for a
     * reason other than routing (serialization, structured-output error), the same request is retried once with
     * `generateContent` and parsed by the tolerant ExtractionParser.
     */
    private suspend fun generate(model: GenerativeModel, shape: Shape, prompt: String, bitmap: Bitmap?): Pair<String, InferenceSource> {
        fun input(text: String) = content {
            if (bitmap != null) image(bitmap)
            text(text)
        }
        var objectPathFailed = false
        if (objectPathFailures.get() < OBJECT_PATH_GIVE_UP) {
            try {
                when (shape) {
                    Shape.T1_OBJECT -> {
                        val r = model.generateObject(T1Reading.firebaseAISchema(), input(prompt))
                        val o = r.getObject() ?: throw ModelOutputException("no object in response")
                        objectPathFailures.set(0)
                        return json.encodeToString(T1Reading.serializer(), o) to mapInferenceSource(r.response.inferenceSource)
                    }
                    Shape.T2_OBJECT -> {
                        val r = model.generateObject(T2Reading.firebaseAISchema(), input(prompt))
                        val o = r.getObject() ?: throw ModelOutputException("no object in response")
                        objectPathFailures.set(0)
                        return o.defectClass to mapInferenceSource(r.response.inferenceSource)
                    }
                    else -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (OnDeviceErrors.isRoutingFailure(OnDeviceErrors.classify(e))) throw e
                if (quotaRetryMs(e) != null) throw e   // a 429 would only burn another request on the fallback path
                objectPathFailed = true
                Log.w(TAG, "generateObject failed, trying generateContent: ${e.javaClass.simpleName} ${e.message}")
            }
        }
        // generateContent path: the prompts do not name the JSON keys (the schema normally travels with generateObject),
        // so spell them out, otherwise a reply with guessed keys would parse as an all-null reading.
        val rawPrompt = when (shape) {
            Shape.T1_OBJECT -> prompt + "\nReturn one JSON object only, matching this schema: " + schemas.schemaText("T1")
            Shape.T2_OBJECT -> prompt + "\nAnswer with exactly one of: " + DefectClass.entries.joinToString(", ") { it.name }
            else -> prompt
        }
        val r = model.generateContent(input(rawPrompt))
        val text = r.text ?: throw ModelOutputException("empty response")
        // Count the failure only now: the same request succeeded as plain text, so generateObject was the problem
        // rather than the transport (App Check, network, quota), which must never switch the structured path off.
        if (objectPathFailed) {
            val n = objectPathFailures.incrementAndGet()
            Log.w(TAG, "generateObject-only failures: $n of $OBJECT_PATH_GIVE_UP")
        }
        return text to mapInferenceSource(r.inferenceSource)
    }

    private fun emit(env: CallEnv, e: RoutingEvent) {
        if (!env.logEvents) return
        try { events?.log(e) } catch (t: Exception) { Log.w(TAG, "routing event not written: ${t.message}") }
    }

    private companion object {
        const val TAG = "HybridRouter"
        const val MAX_EDGE = 1024
        const val T1_MAX_OUT = 256
        const val OBJECT_PATH_GIVE_UP = 3

        fun utf8(s: String): Long = s.toByteArray(Charsets.UTF_8).size.toLong()

        fun jpegSize(b: Bitmap): Long {
            val out = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, 85, out)
            return out.size().toLong()
        }

        fun downscale(b: Bitmap, maxEdge: Int): Bitmap {
            val longEdge = maxOf(b.width, b.height)
            if (longEdge <= maxEdge) return b
            val s = maxEdge.toFloat() / longEdge
            return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
        }
    }
}
