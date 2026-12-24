package com.omnidroid.ide.profiler

import android.app.Application
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

data class PerformanceMetrics(
    val cpuPercentage: Float = 0f,
    val cpuHistory: List<Float> = emptyList(),
    val usedMemoryMb: Long = 0,
    val maxMemoryMb: Long = 0,
    val nativeMemoryMb: Long = 0,
    val memoryHistory: List<Float> = emptyList(),
    val activeThreadsCount: Int = 0,
    val currentFps: Int = 60,
    val frameTimeMs: Float = 16.6f,
    val jankFramesCount: Int = 0
)

enum class PerfettoTraceState {
    IDLE,
    RECORDING,
    EXPORTED
}

data class TraceSample(
    val timestampUs: Long,
    val cpuPercentage: Float,
    val usedHeapMb: Long,
    val nativeHeapMb: Long,
    val fps: Int,
    val frameTimeMs: Float,
    val activeThreads: Int
)

class ProfilerViewModel(application: Application) : AndroidViewModel(application) {

    private val _metrics = MutableStateFlow(PerformanceMetrics())
    val metrics: StateFlow<PerformanceMetrics> = _metrics.asStateFlow()

    private val _traceState = MutableStateFlow(PerfettoTraceState.IDLE)
    val traceState: StateFlow<PerfettoTraceState> = _traceState.asStateFlow()

    private val _traceElapsedSeconds = MutableStateFlow(0)
    val traceElapsedSeconds: StateFlow<Int> = _traceElapsedSeconds.asStateFlow()

    private val _lastTraceFilePath = MutableStateFlow<String?>(null)
    val lastTraceFilePath: StateFlow<String?> = _lastTraceFilePath.asStateFlow()

    private val _lastTraceFileSizeBytes = MutableStateFlow(0L)
    val lastTraceFileSizeBytes: StateFlow<Long> = _lastTraceFileSizeBytes.asStateFlow()

    private val _selectedMetricTab = MutableStateFlow(0) // 0: CPU & Threads, 1: Memory & Heap, 2: Trace Export
    val selectedMetricTab: StateFlow<Int> = _selectedMetricTab.asStateFlow()

    private var samplingJob: Job? = null
    private var traceJob: Job? = null
    private val recordedSamples = mutableListOf<TraceSample>()

    private val latestFrameTimeMs = AtomicReference(16.6f)
    private val latestFps = AtomicInteger(60)
    private val jankFrameCounter = AtomicInteger(0)
    private var lastFrameNanos = 0L
    private var isFrameCallbackAttached = false

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (lastFrameNanos > 0L) {
                val deltaMs = (frameTimeNanos - lastFrameNanos) / 1_000_000f
                if (deltaMs in 1f..500f) {
                    latestFrameTimeMs.set(deltaMs)
                    latestFps.set((1000f / deltaMs).toInt().coerceIn(1, 120))
                    if (deltaMs > 16.8f) {
                        jankFrameCounter.incrementAndGet()
                    }
                }
            }
            lastFrameNanos = frameTimeNanos
            if (isFrameCallbackAttached) {
                runCatching { Choreographer.getInstance().postFrameCallback(this) }
            }
        }
    }

    init {
        attachFrameCallback()
        startProfiling()
    }

    private fun attachFrameCallback() {
        runCatching {
            mainHandler.post {
                if (!isFrameCallbackAttached) {
                    isFrameCallbackAttached = true
                    runCatching { Choreographer.getInstance().postFrameCallback(frameCallback) }
                }
            }
        }
    }

    fun selectMetricTab(tab: Int) {
        _selectedMetricTab.value = tab
    }

    fun startProfiling() {
        samplingJob?.cancel()
        samplingJob = viewModelScope.launch(Dispatchers.Default) {
            val cpuPoints = ArrayDeque<Float>()
            val memPoints = ArrayDeque<Float>()

            var prevCpuMs = runCatching { Process.getElapsedCpuTime() }.getOrDefault(0L)
            var prevWallMs = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(System.currentTimeMillis())
            val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

            while (true) {
                delay(600)

                // 1. Real JVM + Native Memory Metrics
                val runtime = Runtime.getRuntime()
                val usedMemMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).coerceAtLeast(0L)
                val maxMemMb = (runtime.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)
                val nativeMemMb = runCatching {
                    Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
                }.getOrDefault(0L)

                // 2. Real Process CPU %
                val nowCpuMs = runCatching { Process.getElapsedCpuTime() }.getOrDefault(prevCpuMs)
                val nowWallMs = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(System.currentTimeMillis())
                val deltaCpuMs = (nowCpuMs - prevCpuMs).coerceAtLeast(0L)
                val deltaWallMs = (nowWallMs - prevWallMs).coerceAtLeast(1L)
                prevCpuMs = nowCpuMs
                prevWallMs = nowWallMs

                val cpuPct = ((deltaCpuMs.toFloat() / (deltaWallMs * coreCount).toFloat()) * 100f)
                    .coerceIn(0f, 100f)

                val threadCount = Thread.activeCount()
                if (cpuPoints.size >= 30) cpuPoints.removeFirst()
                cpuPoints.addLast(cpuPct)

                val memPct = ((usedMemMb.toFloat() / maxMemMb.toFloat()) * 100f).coerceIn(0f, 100f)
                if (memPoints.size >= 30) memPoints.removeFirst()
                memPoints.addLast(memPct)

                val frameMs = latestFrameTimeMs.get()
                val fps = latestFps.get()
                val jankTotal = jankFrameCounter.get()

                _metrics.value = PerformanceMetrics(
                    cpuPercentage = cpuPct,
                    cpuHistory = cpuPoints.toList(),
                    usedMemoryMb = usedMemMb,
                    maxMemoryMb = maxMemMb,
                    nativeMemoryMb = nativeMemMb,
                    memoryHistory = memPoints.toList(),
                    activeThreadsCount = threadCount,
                    currentFps = fps,
                    frameTimeMs = frameMs,
                    jankFramesCount = jankTotal
                )

                if (_traceState.value == PerfettoTraceState.RECORDING) {
                    synchronized(recordedSamples) {
                        recordedSamples.add(
                            TraceSample(
                                timestampUs = SystemClock.elapsedRealtimeNanos() / 1000L,
                                cpuPercentage = cpuPct,
                                usedHeapMb = usedMemMb,
                                nativeHeapMb = nativeMemMb,
                                fps = fps,
                                frameTimeMs = frameMs,
                                activeThreads = threadCount
                            )
                        )
                    }
                }
            }
        }
    }

    fun triggerGarbageCollection() {
        System.gc()
    }

    fun startPerfettoTrace(durationSec: Int = 10) {
        if (_traceState.value == PerfettoTraceState.RECORDING) return

        traceJob?.cancel()
        synchronized(recordedSamples) { recordedSamples.clear() }
        _traceState.value = PerfettoTraceState.RECORDING
        _traceElapsedSeconds.value = 0

        traceJob = viewModelScope.launch {
            for (i in 1..durationSec) {
                delay(1000)
                _traceElapsedSeconds.value = i
            }
            exportTraceToFile()
        }
    }

    fun stopPerfettoTraceEarly() {
        traceJob?.cancel()
        viewModelScope.launch {
            exportTraceToFile()
        }
    }

    private fun exportTraceToFile() {
        val tracesDir = File(getApplication<Application>().filesDir, "traces").apply { mkdirs() }
        val outFile = File(tracesDir, "omnidroid_trace_${System.currentTimeMillis()}.json")
        val pid = runCatching { Process.myPid() }.getOrDefault(0)
        val tid = Thread.currentThread().id

        val snapshot = synchronized(recordedSamples) { recordedSamples.toList() }
        val traceEvents = JSONArray()

        snapshot.forEach { sample ->
            traceEvents.put(
                JSONObject().apply {
                    put("name", "CPU & Memory")
                    put("ph", "C")
                    put("ts", sample.timestampUs)
                    put("pid", pid)
                    put("tid", tid)
                    put(
                        "args",
                        JSONObject().apply {
                            put("cpu_pct", sample.cpuPercentage.toDouble())
                            put("jvm_heap_mb", sample.usedHeapMb)
                            put("native_heap_mb", sample.nativeHeapMb)
                            put("fps", sample.fps)
                            put("frame_time_ms", sample.frameTimeMs.toDouble())
                            put("threads", sample.activeThreads)
                        }
                    )
                }
            )
        }

        val root = JSONObject().apply {
            put("displayTimeUnit", "ms")
            put("traceEvents", traceEvents)
        }
        outFile.writeText(root.toString(2))

        _lastTraceFilePath.value = outFile.absolutePath
        _lastTraceFileSizeBytes.value = outFile.length()
        _traceState.value = PerfettoTraceState.EXPORTED
        IdeLogBus.log(LogLevel.INFO, "Profiler", "Exported real trace (${outFile.length()} B) to ${outFile.absolutePath}")
    }

    fun resetTraceState() {
        _traceState.value = PerfettoTraceState.IDLE
        _traceElapsedSeconds.value = 0
    }

    override fun onCleared() {
        isFrameCallbackAttached = false
        runCatching {
            mainHandler.post {
                runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
            }
        }
        super.onCleared()
    }
}
