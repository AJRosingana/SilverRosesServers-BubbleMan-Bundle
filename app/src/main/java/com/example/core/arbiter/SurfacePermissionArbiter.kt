package com.example.core.arbiter

import android.os.Build
import com.example.core.engine.BackgroundComputeEngine
import com.example.core.model.ArbiterDecision
import com.example.core.model.ArbiterEvent
import com.example.core.model.ArbiterEventType
import com.example.core.model.BubbleScopedCommand
import com.example.core.model.CapabilityAccess
import com.example.core.model.CapabilityRule
import com.example.core.model.EnvironmentTelemetry
import com.example.core.model.IsolationPolicy
import com.example.core.model.PermissiveLevel
import com.example.core.model.SurfaceLifecycleState
import com.example.core.model.SurfaceNote
import com.example.core.model.SurfaceTier
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Enforces non-superseding surface isolation rules between:
 *  1) Primary Surface (Full Interactive Task)
 *  2) Bubble Surface (Lower-Permissive Embedded Sandbox)
 *  3) Background Compute (Application-Scoped Worker Pool)
 *
 * Prevents lower-permissive Bubble environments or Bubble closure cascades from
 * tearing down Primary tasks or cancelling Background Compute pipelines.
 */
class SurfacePermissionArbiter(
    private val computeEngine: BackgroundComputeEngine,
) {
    private val eventIdGen = AtomicInteger(1)
    private val noteIdGen = AtomicInteger(1)

    private val _policy = MutableStateFlow(IsolationPolicy())
    val policy: StateFlow<IsolationPolicy> = _policy.asStateFlow()

    private val _telemetry = MutableStateFlow(
        EnvironmentTelemetry(apiLevel = Build.VERSION.SDK_INT),
    )
    val telemetry: StateFlow<EnvironmentTelemetry> = _telemetry.asStateFlow()

    private val _events = MutableStateFlow<List<ArbiterEvent>>(
        listOf(
            ArbiterEvent(
                id = "evt_0",
                timestampMs = System.currentTimeMillis(),
                type = ArbiterEventType.POLICY_UPDATED,
                sourceTier = SurfaceTier.PRIMARY,
                targetTier = SurfaceTier.BUBBLE,
                headline = "Non-superseding boundary armed",
                detail = "Bubble sandbox isolated on separate taskAffinity; background compute detached from Activity lifecycles.",
                blocked = false,
            ),
        ),
    )
    val events: StateFlow<List<ArbiterEvent>> = _events.asStateFlow()

    private val _notes = MutableStateFlow<List<SurfaceNote>>(
        listOf(
            SurfaceNote(
                id = "note_0",
                authorTier = SurfaceTier.PRIMARY,
                text = "Primary surface initialized. Compute workers running independently.",
                timestampMs = System.currentTimeMillis(),
            ),
        ),
    )
    val notes: StateFlow<List<SurfaceNote>> = _notes.asStateFlow()

    fun applyPolicy(newPolicy: IsolationPolicy, logChange: Boolean = false) {
        _policy.value = newPolicy
        if (logChange) {
            recordEvent(
                type = ArbiterEventType.POLICY_UPDATED,
                sourceTier = SurfaceTier.PRIMARY,
                targetTier = SurfaceTier.BUBBLE,
                headline = "Isolation policy updated",
                detail = "Guard=${newPolicy.strictNonSupersedingGuard}, ComputeDecoupled=${newPolicy.decoupleBackgroundCompute}, SplitPreserve=${newPolicy.preserveSplitScreenState}",
            )
        }
    }

    fun updateSystemCapabilities(
        bubblesEnabled: Boolean,
        notificationsGranted: Boolean,
    ) {
        _telemetry.update {
            it.copy(
                bubblesEnabledInSystem = bubblesEnabled,
                notificationsGranted = notificationsGranted,
            )
        }
    }

    fun registerPrimaryAttached(taskId: Int, isInMultiWindow: Boolean) {
        _telemetry.update {
            it.copy(
                primaryTaskId = taskId,
                isInMultiWindowMode = isInMultiWindow,
                primaryState = SurfaceLifecycleState.ACTIVE,
            )
        }
    }

    fun registerPrimaryPaused() {
        _telemetry.update { current ->
            current.copy(
                primaryState = SurfaceLifecycleState.BACKGROUNDED,
            )
        }
    }

    fun registerPrimaryMultiWindowChanged(
        isInMultiWindow: Boolean,
        widthDp: Int,
        heightDp: Int,
    ) {
        val survivedJobs = computeEngine.recordSurfaceSurvival(
            isBubbleEvent = false,
            isResizeEvent = true,
        )
        _telemetry.update {
            it.copy(
                isInMultiWindowMode = isInMultiWindow,
                splitResizesSurvived = it.splitResizesSurvived + 1,
                computeSurvivals = it.computeSurvivals + if (survivedJobs > 0) 1 else 0,
            )
        }
        val modeLabel = if (isInMultiWindow) "Split-Screen Active" else "Full-Screen Active"
        recordEvent(
            type = ArbiterEventType.MULTI_WINDOW_CHANGED,
            sourceTier = SurfaceTier.PRIMARY,
            targetTier = SurfaceTier.BACKGROUND_COMPUTE,
            headline = "$modeLabel (${widthDp}x${heightDp}dp)",
            detail = "Layout adapted without Activity teardown. $survivedJobs compute job(s) continued uninterrupted.",
        )
    }

    fun registerBubbleOpened(taskId: Int, lowerPermissive: Boolean) {
        val level = if (lowerPermissive || _policy.value.sandboxBubbleOnRestrictedEnv) {
            PermissiveLevel.LOWER_PERMISSIVE_SANDBOX
        } else {
            PermissiveLevel.SCOPED_BUBBLE
        }
        val primaryTaskId = _telemetry.value.primaryTaskId
        val taskIsolated = primaryTaskId != -1 && taskId != primaryTaskId
        _telemetry.update {
            it.copy(
                bubbleTaskId = taskId,
                bubbleState = SurfaceLifecycleState.EMBEDDED_BUBBLE,
                bubblePermissiveLevel = level,
            )
        }
        recordEvent(
            type = ArbiterEventType.BUBBLE_LAUNCHED,
            sourceTier = SurfaceTier.BUBBLE,
            targetTier = SurfaceTier.PRIMARY,
            headline = "Isolated Bubble attached (task #$taskId)",
            detail = if (taskIsolated) {
                "Verified distinct taskAffinity (Primary #$primaryTaskId vs Bubble #$taskId). Scope: ${level.label}."
            } else {
                "Bubble surface active in ${level.label} scope. Non-superseding boundary enforced."
            },
        )
    }

    /**
     * Core solution: handles a Bubble close or lower-permissive teardown attempt.
     * Intercepts any superseding teardown cascade so Primary stays alive and
     * Background Compute continues executing without interruption.
     */
    fun handleBubbleCloseSignal(
        requestedCascadeToPrimary: Boolean,
        lowerPermissiveContext: Boolean,
    ): ArbiterDecision {
        val activePolicy = _policy.value
        val runningJobs = computeEngine.runningJobCount()

        if (activePolicy.strictNonSupersedingGuard) {
            val survived = computeEngine.recordSurfaceSurvival(
                isBubbleEvent = true,
                isResizeEvent = false,
            )
            _telemetry.update {
                it.copy(
                    bubbleState = SurfaceLifecycleState.CLOSED_ISOLATED,
                    primaryState = SurfaceLifecycleState.ACTIVE,
                    blockedSupersedes = it.blockedSupersedes + if (requestedCascadeToPrimary) 1 else 0,
                    primarySurvivals = it.primarySurvivals + 1,
                    computeSurvivals = it.computeSurvivals + if (survived > 0) 1 else 0,
                )
            }
            if (requestedCascadeToPrimary) {
                recordEvent(
                    type = ArbiterEventType.SUPERSEDE_BLOCKED,
                    sourceTier = SurfaceTier.BUBBLE,
                    targetTier = SurfaceTier.PRIMARY,
                    headline = "Blocked lower-permissive Bubble teardown",
                    detail = "Intercepted cascade from ${if (lowerPermissiveContext) "lower-permissive" else "scoped"} Bubble. Primary retained and $survived compute pipeline(s) preserved.",
                    blocked = true,
                )
            } else {
                recordEvent(
                    type = ArbiterEventType.BUBBLE_CLOSED_ISOLATED,
                    sourceTier = SurfaceTier.BUBBLE,
                    targetTier = SurfaceTier.BACKGROUND_COMPUTE,
                    headline = "Bubble closed without superseding Primary",
                    detail = "Bubble task disposed independently. $survived background compute job(s) kept ticking.",
                    blocked = false,
                )
            }
            return ArbiterDecision(
                allowed = false,
                summary = "Bubble closed cleanly; Primary & $runningJobs compute job(s) protected.",
            )
        } else {
            // Even when strict guard is toggled off for demonstration, we never crash the app;
            // we show the audit warning indicating what legacy unguarded Bubbles would disrupt.
            _telemetry.update {
                it.copy(bubbleState = SurfaceLifecycleState.CLOSED_ISOLATED)
            }
            recordEvent(
                type = ArbiterEventType.BUBBLE_CLOSED_ISOLATED,
                sourceTier = SurfaceTier.BUBBLE,
                targetTier = SurfaceTier.PRIMARY,
                headline = "Guard disabled: legacy cascade warning",
                detail = "Without Strict Non-Superseding Guard, lower-permissive Bubble dismissal attempts to tear down shared task affinity.",
                blocked = false,
            )
            return ArbiterDecision(
                allowed = true,
                summary = "Warning: guard disabled. Re-enable Strict Guard to quarantine Bubble teardowns.",
            )
        }
    }

    fun dispatchScopedBubbleCommand(command: BubbleScopedCommand): ArbiterDecision {
        val activePolicy = _policy.value
        return when (command) {
            is BubbleScopedCommand.AttemptPrimaryTeardown -> {
                handleBubbleCloseSignal(
                    requestedCascadeToPrimary = true,
                    lowerPermissiveContext = true,
                )
            }
            is BubbleScopedCommand.AttemptKillBackgroundCompute -> {
                if (activePolicy.decoupleBackgroundCompute || activePolicy.strictNonSupersedingGuard) {
                    val survived = computeEngine.recordSurfaceSurvival(
                        isBubbleEvent = true,
                        isResizeEvent = false,
                    )
                    _telemetry.update {
                        it.copy(
                            blockedSupersedes = it.blockedSupersedes + 1,
                            computeSurvivals = it.computeSurvivals + if (survived > 0) 1 else 0,
                        )
                    }
                    recordEvent(
                        type = ArbiterEventType.SUPERSEDE_BLOCKED,
                        sourceTier = SurfaceTier.BUBBLE,
                        targetTier = SurfaceTier.BACKGROUND_COMPUTE,
                        headline = "Blocked Bubble kill on Background Compute",
                        detail = "Lower-permissive Bubble lacks OWNER capability on Background Compute. $survived job(s) unaffected.",
                        blocked = true,
                    )
                    ArbiterDecision(
                        allowed = false,
                        summary = "Blocked: Bubble cannot terminate decoupled Background Compute.",
                    )
                } else {
                    computeEngine.pauseAll()
                    recordEvent(
                        type = ArbiterEventType.COMPUTE_SURVIVED,
                        sourceTier = SurfaceTier.BUBBLE,
                        targetTier = SurfaceTier.BACKGROUND_COMPUTE,
                        headline = "Compute paused (decoupling off)",
                        detail = "Background decoupling disabled; Bubble command paused workers.",
                    )
                    ArbiterDecision(
                        allowed = true,
                        summary = "Compute paused because Background Decoupling is turned off.",
                    )
                }
            }
            is BubbleScopedCommand.SpawnComputeJob -> {
                val job = computeEngine.spawnJob(command.type)
                recordEvent(
                    type = ArbiterEventType.JOB_SPAWNED,
                    sourceTier = SurfaceTier.BUBBLE,
                    targetTier = SurfaceTier.BACKGROUND_COMPUTE,
                    headline = "Bubble enqueued ${job.title}",
                    detail = "Non-destructive scoped dispatch succeeded without touching Primary task.",
                )
                ArbiterDecision(allowed = true, summary = "Enqueued ${job.title}")
            }
            is BubbleScopedCommand.ToggleAllCompute -> {
                val running = computeEngine.toggleAll()
                recordEvent(
                    type = ArbiterEventType.COMPUTE_SURVIVED,
                    sourceTier = SurfaceTier.BUBBLE,
                    targetTier = SurfaceTier.BACKGROUND_COMPUTE,
                    headline = if (running) "Bubble resumed compute pool" else "Bubble paused compute pool",
                    detail = "Scoped compute control executed via process-level orchestrator.",
                )
                ArbiterDecision(
                    allowed = true,
                    summary = if (running) "Compute pool running" else "Compute pool paused",
                )
            }
            is BubbleScopedCommand.SendHandoffNote -> {
                addSurfaceNote(SurfaceTier.BUBBLE, command.text)
                recordEvent(
                    type = ArbiterEventType.HANDOFF_TO_PRIMARY,
                    sourceTier = SurfaceTier.BUBBLE,
                    targetTier = SurfaceTier.PRIMARY,
                    headline = "Bubble synced handoff note",
                    detail = command.text,
                )
                ArbiterDecision(allowed = true, summary = "Synced to Primary workspace")
            }
        }
    }

    fun addSurfaceNote(tier: SurfaceTier, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val note = SurfaceNote(
            id = "note_${noteIdGen.incrementAndGet()}",
            authorTier = tier,
            text = trimmed,
            timestampMs = System.currentTimeMillis(),
        )
        _notes.update { (listOf(note) + it).take(20) }
    }

    fun clearEvents() {
        _events.value = emptyList()
    }

    fun capabilityMatrix(currentPolicy: IsolationPolicy): List<CapabilityRule> = listOf(
        CapabilityRule(
            id = "primary_lifecycle",
            capability = "Primary Task Lifecycle",
            description = "Controls MainActivity foreground task affinity & finish signals.",
            primaryAccess = CapabilityAccess.OWNER,
            bubbleAccess = if (currentPolicy.strictNonSupersedingGuard) {
                CapabilityAccess.DENIED_GUARDED
            } else {
                CapabilityAccess.SCOPED_DISPATCH
            },
            backgroundAccess = CapabilityAccess.READ_ONLY,
        ),
        CapabilityRule(
            id = "background_compute",
            capability = "Background Compute Pool",
            description = "Process-scoped Dispatchers.Default pipeline surviving Activity & Bubble closes.",
            primaryAccess = CapabilityAccess.OWNER,
            bubbleAccess = if (currentPolicy.decoupleBackgroundCompute) {
                CapabilityAccess.SCOPED_DISPATCH
            } else {
                CapabilityAccess.OWNER
            },
            backgroundAccess = CapabilityAccess.OWNER,
        ),
        CapabilityRule(
            id = "split_window_state",
            capability = "Split-Screen Geometry",
            description = "Preserves multi-window panes & active work across divider resizes.",
            primaryAccess = CapabilityAccess.OWNER,
            bubbleAccess = CapabilityAccess.READ_ONLY,
            backgroundAccess = CapabilityAccess.READ_ONLY,
        ),
        CapabilityRule(
            id = "bubble_sandbox",
            capability = "Bubble Embedded Surface",
            description = "Isolated documentLaunchMode=always container with distinct taskAffinity.",
            primaryAccess = CapabilityAccess.SCOPED_DISPATCH,
            bubbleAccess = if (currentPolicy.sandboxBubbleOnRestrictedEnv) {
                CapabilityAccess.SCOPED_DISPATCH
            } else {
                CapabilityAccess.OWNER
            },
            backgroundAccess = CapabilityAccess.READ_ONLY,
        ),
        CapabilityRule(
            id = "permission_downgrade",
            capability = "Lower-Permissive Propagation",
            description = "Blocks restricted Bubble permission scopes from downgrading Primary.",
            primaryAccess = CapabilityAccess.OWNER,
            bubbleAccess = CapabilityAccess.DENIED_GUARDED,
            backgroundAccess = CapabilityAccess.DENIED_GUARDED,
        ),
    )

    private fun recordEvent(
        type: ArbiterEventType,
        sourceTier: SurfaceTier,
        targetTier: SurfaceTier,
        headline: String,
        detail: String,
        blocked: Boolean = false,
    ) {
        val event = ArbiterEvent(
            id = "evt_${eventIdGen.incrementAndGet()}",
            timestampMs = System.currentTimeMillis(),
            type = type,
            sourceTier = sourceTier,
            targetTier = targetTier,
            headline = headline,
            detail = detail,
            blocked = blocked,
        )
        _events.update { (listOf(event) + it).take(50) }
    }
}
