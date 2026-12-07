package com.example.core.model

enum class SurfaceTier(val label: String) {
    PRIMARY("Primary"),
    BUBBLE("Bubble Sandbox"),
    BACKGROUND_COMPUTE("Background Compute"),
}

enum class PermissiveLevel(val label: String) {
    FULL_PRIMARY("Full Interactive"),
    SCOPED_BUBBLE("Scoped Bubble"),
    LOWER_PERMISSIVE_SANDBOX("Lower-Permissive"),
    BACKGROUND_EXECUTION("Decoupled Worker"),
}

enum class CapabilityAccess(val badge: String) {
    OWNER("OWNER"),
    SCOPED_DISPATCH("SCOPED"),
    READ_ONLY("READ"),
    DENIED_GUARDED("BLOCKED"),
}

data class CapabilityRule(
    val id: String,
    val capability: String,
    val description: String,
    val primaryAccess: CapabilityAccess,
    val bubbleAccess: CapabilityAccess,
    val backgroundAccess: CapabilityAccess,
)

data class IsolationPolicy(
    val strictNonSupersedingGuard: Boolean = true,
    val decoupleBackgroundCompute: Boolean = true,
    val preserveSplitScreenState: Boolean = true,
    val sandboxBubbleOnRestrictedEnv: Boolean = true,
)

enum class SurfaceLifecycleState(val label: String) {
    ACTIVE("Active"),
    BACKGROUNDED("Retained"),
    EMBEDDED_BUBBLE("Embedded"),
    CLOSED_ISOLATED("Closed Safely"),
    IDLE("Standby"),
}

enum class ArbiterEventType(val code: String) {
    SUPERSEDE_BLOCKED("GUARD_BLOCK"),
    BUBBLE_LAUNCHED("BUBBLE_OPEN"),
    BUBBLE_CLOSED_ISOLATED("BUBBLE_CLOSE"),
    COMPUTE_SURVIVED("COMPUTE_OK"),
    MULTI_WINDOW_CHANGED("SPLIT_SYNC"),
    HANDOFF_TO_PRIMARY("HANDOFF"),
    POLICY_UPDATED("POLICY"),
    JOB_SPAWNED("JOB_START"),
}

data class ArbiterEvent(
    val id: String,
    val timestampMs: Long,
    val type: ArbiterEventType,
    val sourceTier: SurfaceTier,
    val targetTier: SurfaceTier,
    val headline: String,
    val detail: String,
    val blocked: Boolean = false,
)

enum class ComputeWorkloadType(val displayName: String, val unitLabel: String) {
    SHA256_CHAIN("SHA-256 Digest Chain", "hashes/s"),
    MONTE_CARLO_PI("Monte Carlo Pi Estimator", "samples/s"),
    MATRIX_CONVOLUTION("2D Kernel Convolution", "ops/s"),
    PRIME_SIEVE("Segmented Prime Sieve", "checks/s"),
}

enum class ComputeJobStatus(val label: String) {
    RUNNING("Running"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
}

data class ComputeJob(
    val id: String,
    val title: String,
    val type: ComputeWorkloadType,
    val status: ComputeJobStatus,
    val progress: Float,
    val iterationsCompleted: Long,
    val opsPerSecond: Int,
    val latestArtifact: String,
    val bubbleEventsSurvived: Int = 0,
    val resizeEventsSurvived: Int = 0,
)

data class EnvironmentTelemetry(
    val isInMultiWindowMode: Boolean = false,
    val bubblesEnabledInSystem: Boolean = false,
    val notificationsGranted: Boolean = false,
    val apiLevel: Int = 0,
    val primaryTaskId: Int = -1,
    val bubbleTaskId: Int = -1,
    val primaryState: SurfaceLifecycleState = SurfaceLifecycleState.ACTIVE,
    val bubbleState: SurfaceLifecycleState = SurfaceLifecycleState.IDLE,
    val bubblePermissiveLevel: PermissiveLevel = PermissiveLevel.LOWER_PERMISSIVE_SANDBOX,
    val primarySurvivals: Int = 0,
    val computeSurvivals: Int = 0,
    val blockedSupersedes: Int = 0,
    val splitResizesSurvived: Int = 0,
)

data class SurfaceNote(
    val id: String,
    val authorTier: SurfaceTier,
    val text: String,
    val timestampMs: Long,
)

sealed interface BubbleScopedCommand {
    data class SpawnComputeJob(val type: ComputeWorkloadType) : BubbleScopedCommand
    data object ToggleAllCompute : BubbleScopedCommand
    data class SendHandoffNote(val text: String) : BubbleScopedCommand
    data object AttemptPrimaryTeardown : BubbleScopedCommand
    data object AttemptKillBackgroundCompute : BubbleScopedCommand
}

data class ArbiterDecision(
    val allowed: Boolean,
    val summary: String,
)
