package com.example.core.engine

import com.example.core.model.ComputeJob
import com.example.core.model.ComputeJobStatus
import com.example.core.model.ComputeWorkloadType
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Process-scoped background compute engine decoupled from Activity and Bubble lifecycles.
 * Executes deterministic CPU workloads on Dispatchers.Default so Bubble dismissals and
 * split-screen layout transitions never cancel or reset active jobs.
 */
class BackgroundComputeEngine(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val engineScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val jobCounter = AtomicInteger(100)
    private val activeRunners = ConcurrentHashMap<String, Job>()

    private val _jobs = MutableStateFlow<List<ComputeJob>>(emptyList())
    val jobs: StateFlow<List<ComputeJob>> = _jobs.asStateFlow()

    private val _throughputHistory = MutableStateFlow(List(28) { 0f })
    val throughputHistory: StateFlow<List<Float>> = _throughputHistory.asStateFlow()

    private val _totalOpsPerSecond = MutableStateFlow(0)
    val totalOpsPerSecond: StateFlow<Int> = _totalOpsPerSecond.asStateFlow()

    init {
        // Seed two live background compute pipelines on startup so users immediately see
        // real uninterrupted execution across Bubble and Split-Screen interactions.
        spawnJob(ComputeWorkloadType.SHA256_CHAIN)
        spawnJob(ComputeWorkloadType.MONTE_CARLO_PI)

        // Periodic aggregate telemetry sampler
        engineScope.launch {
            while (isActive) {
                delay(450L)
                val currentOps = _jobs.value
                    .filter { it.status == ComputeJobStatus.RUNNING }
                    .sumOf { it.opsPerSecond }
                _totalOpsPerSecond.value = currentOps
                _throughputHistory.update { history ->
                    (history.drop(1) + currentOps.toFloat())
                }
            }
        }
    }

    fun spawnJob(type: ComputeWorkloadType): ComputeJob {
        val number = jobCounter.incrementAndGet()
        val id = "job_$number"
        val job = ComputeJob(
            id = id,
            title = "${type.displayName} #$number",
            type = type,
            status = ComputeJobStatus.RUNNING,
            progress = 0f,
            iterationsCompleted = 0L,
            opsPerSecond = 0,
            latestArtifact = "Initializing worker...",
        )
        _jobs.update { listOf(job) + it }
        startRunner(job)
        return job
    }

    fun toggleJob(jobId: String) {
        val target = _jobs.value.firstOrNull { it.id == jobId } ?: return
        when (target.status) {
            ComputeJobStatus.RUNNING -> {
                activeRunners.remove(jobId)?.cancel()
                updateJob(jobId) { it.copy(status = ComputeJobStatus.PAUSED, opsPerSecond = 0) }
            }
            ComputeJobStatus.PAUSED -> {
                updateJob(jobId) { it.copy(status = ComputeJobStatus.RUNNING) }
                val resumed = _jobs.value.firstOrNull { it.id == jobId } ?: return
                startRunner(resumed)
            }
            ComputeJobStatus.COMPLETED -> {
                updateJob(jobId) {
                    it.copy(
                        status = ComputeJobStatus.RUNNING,
                        progress = 0f,
                        iterationsCompleted = 0L,
                        latestArtifact = "Restarted pipeline...",
                    )
                }
                val restarted = _jobs.value.firstOrNull { it.id == jobId } ?: return
                startRunner(restarted)
            }
        }
    }

    fun pauseAll() {
        _jobs.value.filter { it.status == ComputeJobStatus.RUNNING }.forEach { job ->
            activeRunners.remove(job.id)?.cancel()
            updateJob(job.id) { it.copy(status = ComputeJobStatus.PAUSED, opsPerSecond = 0) }
        }
    }

    fun resumeAll() {
        _jobs.value.filter { it.status == ComputeJobStatus.PAUSED }.forEach { job ->
            updateJob(job.id) { it.copy(status = ComputeJobStatus.RUNNING) }
            val resumed = _jobs.value.firstOrNull { it.id == job.id }
            if (resumed != null) startRunner(resumed)
        }
    }

    fun toggleAll(): Boolean {
        val anyRunning = _jobs.value.any { it.status == ComputeJobStatus.RUNNING }
        if (anyRunning) {
            pauseAll()
            return false
        } else {
            if (_jobs.value.none { it.status == ComputeJobStatus.PAUSED }) {
                spawnJob(ComputeWorkloadType.MATRIX_CONVOLUTION)
            } else {
                resumeAll()
            }
            return true
        }
    }

    fun removeJob(jobId: String) {
        activeRunners.remove(jobId)?.cancel()
        _jobs.update { list -> list.filterNot { it.id == jobId } }
    }

    fun runningJobCount(): Int = _jobs.value.count { it.status == ComputeJobStatus.RUNNING }

    fun recordSurfaceSurvival(isBubbleEvent: Boolean, isResizeEvent: Boolean): Int {
        var survived = 0
        _jobs.update { list ->
            list.map { job ->
                if (job.status == ComputeJobStatus.RUNNING) {
                    survived++
                    job.copy(
                        bubbleEventsSurvived = job.bubbleEventsSurvived + if (isBubbleEvent) 1 else 0,
                        resizeEventsSurvived = job.resizeEventsSurvived + if (isResizeEvent) 1 else 0,
                    )
                } else {
                    job
                }
            }
        }
        return survived
    }

    private fun startRunner(initialJob: ComputeJob) {
        activeRunners.remove(initialJob.id)?.cancel()
        val runner = engineScope.launch {
            when (initialJob.type) {
                ComputeWorkloadType.SHA256_CHAIN -> runSha256Chain(initialJob.id)
                ComputeWorkloadType.MONTE_CARLO_PI -> runMonteCarloPi(initialJob.id)
                ComputeWorkloadType.MATRIX_CONVOLUTION -> runMatrixConvolution(initialJob.id)
                ComputeWorkloadType.PRIME_SIEVE -> runPrimeSieve(initialJob.id)
            }
        }
        activeRunners[initialJob.id] = runner
    }

    private suspend fun runSha256Chain(jobId: String) {
        val digest = MessageDigest.getInstance("SHA-256")
        var state = "bubblescope:$jobId".toByteArray()
        var total = _jobs.value.firstOrNull { it.id == jobId }?.iterationsCompleted ?: 0L
        val targetTotal = 250_000L

        while (true) {
            val startNs = System.nanoTime()
            val batch = 1_400
            repeat(batch) {
                state = digest.digest(state)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).coerceAtLeast(1.0)
            total += batch
            val opsPerSec = ((batch / elapsedMs) * 1000.0).toInt().coerceAtMost(95_000)
            val hexPreview = state.take(6).joinToString("") { b ->
                String.format(Locale.US, "%02x", b)
            }
            val progress = (total.toFloat() / targetTotal.toFloat()).coerceIn(0f, 1f)
            updateJob(jobId) {
                it.copy(
                    iterationsCompleted = total,
                    opsPerSecond = opsPerSec,
                    progress = progress,
                    latestArtifact = "sha256: $hexPreview…",
                    status = if (total >= targetTotal) ComputeJobStatus.COMPLETED else ComputeJobStatus.RUNNING,
                )
            }
            if (total >= targetTotal) {
                activeRunners.remove(jobId)
                break
            }
            delay(320L)
        }
    }

    private suspend fun runMonteCarloPi(jobId: String) {
        val rng = Random(jobId.hashCode())
        var insideCircle = 0L
        var totalSamples = _jobs.value.firstOrNull { it.id == jobId }?.iterationsCompleted ?: 0L
        val targetSamples = 4_000_000L

        while (true) {
            val startNs = System.nanoTime()
            val batch = 24_000
            repeat(batch) {
                val x = rng.nextDouble()
                val y = rng.nextDouble()
                if (x * x + y * y <= 1.0) insideCircle++
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).coerceAtLeast(1.0)
            totalSamples += batch
            val piEst = 4.0 * insideCircle.toDouble() / totalSamples.toDouble().coerceAtLeast(1.0)
            val delta = abs(PI - piEst)
            val opsPerSec = ((batch / elapsedMs) * 1000.0).toInt().coerceAtMost(320_000)
            val progress = (totalSamples.toFloat() / targetSamples.toFloat()).coerceIn(0f, 1f)
            updateJob(jobId) {
                it.copy(
                    iterationsCompleted = totalSamples,
                    opsPerSecond = opsPerSec,
                    progress = progress,
                    latestArtifact = String.format(Locale.US, "π ≈ %.5f (Δ %.5f)", piEst, delta),
                    status = if (totalSamples >= targetSamples) ComputeJobStatus.COMPLETED else ComputeJobStatus.RUNNING,
                )
            }
            if (totalSamples >= targetSamples) {
                activeRunners.remove(jobId)
                break
            }
            delay(340L)
        }
    }

    private suspend fun runMatrixConvolution(jobId: String) {
        val size = 32
        var grid = FloatArray(size * size) { idx -> ((idx % 17) - 8) * 0.125f }
        val next = FloatArray(size * size)
        var passes = _jobs.value.firstOrNull { it.id == jobId }?.iterationsCompleted ?: 0L
        val targetPasses = 4_000L

        while (true) {
            val startNs = System.nanoTime()
            val batchPasses = 24
            repeat(batchPasses) {
                for (y in 1 until size - 1) {
                    val row = y * size
                    for (x in 1 until size - 1) {
                        val sum =
                            grid[row - size + x] * 0.2f +
                                grid[row + x - 1] * 0.2f +
                                grid[row + x] * 0.2f +
                                grid[row + x + 1] * 0.2f +
                                grid[row + size + x] * 0.2f
                        next[row + x] = sum
                    }
                }
                System.arraycopy(next, 0, grid, 0, grid.size)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).coerceAtLeast(1.0)
            passes += batchPasses
            val cellOps = batchPasses * (size - 2) * (size - 2)
            val opsPerSec = ((cellOps / elapsedMs) * 1000.0).toInt().coerceAtMost(240_000)
            val energy = grid.take(32).sumOf { abs(it.toDouble()) }
            val progress = (passes.toFloat() / targetPasses.toFloat()).coerceIn(0f, 1f)
            updateJob(jobId) {
                it.copy(
                    iterationsCompleted = passes,
                    opsPerSecond = opsPerSec,
                    progress = progress,
                    latestArtifact = String.format(Locale.US, "pass %d • norm %.3f", passes, energy),
                    status = if (passes >= targetPasses) ComputeJobStatus.COMPLETED else ComputeJobStatus.RUNNING,
                )
            }
            if (passes >= targetPasses) {
                activeRunners.remove(jobId)
                break
            }
            delay(360L)
        }
    }

    private suspend fun runPrimeSieve(jobId: String) {
        var candidate = 3L
        var primeCount = 1L
        var highestPrime = 2L
        val targetChecks = 160_000L
        var checked = _jobs.value.firstOrNull { it.id == jobId }?.iterationsCompleted ?: 0L

        while (true) {
            val startNs = System.nanoTime()
            val batch = 1_200
            repeat(batch) {
                if (isPrime(candidate)) {
                    primeCount++
                    highestPrime = candidate
                }
                candidate += 2
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).coerceAtLeast(1.0)
            checked += batch
            val opsPerSec = ((batch / elapsedMs) * 1000.0).toInt().coerceAtMost(150_000)
            val progress = (checked.toFloat() / targetChecks.toFloat()).coerceIn(0f, 1f)
            updateJob(jobId) {
                it.copy(
                    iterationsCompleted = checked,
                    opsPerSecond = opsPerSec,
                    progress = progress,
                    latestArtifact = "p=$highestPrime ($primeCount primes)",
                    status = if (checked >= targetChecks) ComputeJobStatus.COMPLETED else ComputeJobStatus.RUNNING,
                )
            }
            if (checked >= targetChecks) {
                activeRunners.remove(jobId)
                break
            }
            delay(340L)
        }
    }

    private fun isPrime(n: Long): Boolean {
        if (n < 2) return false
        if (n % 2L == 0L) return n == 2L
        var d = 3L
        while (d * d <= n) {
            if (n % d == 0L) return false
            d += 2L
        }
        return true
    }

    private fun updateJob(jobId: String, transform: (ComputeJob) -> ComputeJob) {
        _jobs.update { list ->
            list.map { if (it.id == jobId) transform(it) else it }
        }
    }
}
