package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BubbleScopeApplication
import com.example.core.model.ArbiterEvent
import com.example.core.model.BubbleScopedCommand
import com.example.core.model.CapabilityRule
import com.example.core.model.ComputeJob
import com.example.core.model.ComputeWorkloadType
import com.example.core.model.EnvironmentTelemetry
import com.example.core.model.IsolationPolicy
import com.example.core.model.SurfaceNote
import com.example.core.model.SurfaceTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val routeId: String) {
    ARBITER("arbiter_overview"),
    SPLIT_SCREEN("split_screen_workbench"),
    COMPUTE("background_compute"),
    POLICY("policy_audit"),
}

data class MainUiState(
    val selectedTab: AppTab = AppTab.ARBITER,
    val policy: IsolationPolicy = IsolationPolicy(),
    val telemetry: EnvironmentTelemetry = EnvironmentTelemetry(),
    val capabilityMatrix: List<CapabilityRule> = emptyList(),
    val jobs: List<ComputeJob> = emptyList(),
    val throughputHistory: List<Float> = emptyList(),
    val totalOpsPerSecond: Int = 0,
    val events: List<ArbiterEvent> = emptyList(),
    val notes: List<SurfaceNote> = emptyList(),
    val bannerMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val orchestrator = (application as BubbleScopeApplication).orchestrator
    private val arbiter = orchestrator.arbiter
    private val computeEngine = orchestrator.computeEngine
    private val policyRepository = orchestrator.policyRepository

    private val selectedTab = MutableStateFlow(AppTab.ARBITER)
    private val bannerMessage = MutableStateFlow<String?>(null)

    private val coreFlow = combine(
        arbiter.policy,
        arbiter.telemetry,
        computeEngine.jobs,
        computeEngine.throughputHistory,
        computeEngine.totalOpsPerSecond,
    ) { policy, telemetry, jobs, history, totalOps ->
        CoreBundle(policy, telemetry, jobs, history, totalOps)
    }

    val uiState: StateFlow<MainUiState> = combine(
        selectedTab,
        coreFlow,
        arbiter.events,
        arbiter.notes,
        bannerMessage,
    ) { tab, core, events, notes, banner ->
        MainUiState(
            selectedTab = tab,
            policy = core.policy,
            telemetry = core.telemetry,
            capabilityMatrix = arbiter.capabilityMatrix(core.policy),
            jobs = core.jobs,
            throughputHistory = core.history,
            totalOpsPerSecond = core.totalOps,
            events = events,
            notes = notes,
            bannerMessage = banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(
            policy = arbiter.policy.value,
            telemetry = arbiter.telemetry.value,
            capabilityMatrix = arbiter.capabilityMatrix(arbiter.policy.value),
            jobs = computeEngine.jobs.value,
            throughputHistory = computeEngine.throughputHistory.value,
            totalOpsPerSecond = computeEngine.totalOpsPerSecond.value,
            events = arbiter.events.value,
            notes = arbiter.notes.value,
        ),
    )

    fun selectTab(tab: AppTab) {
        selectedTab.value = tab
    }

    fun refreshSystemStatus(bubblesEnabled: Boolean, notificationsGranted: Boolean) {
        arbiter.updateSystemCapabilities(
            bubblesEnabled = bubblesEnabled,
            notificationsGranted = notificationsGranted,
        )
    }

    fun onPrimaryAttached(taskId: Int, isInMultiWindow: Boolean) {
        arbiter.registerPrimaryAttached(taskId, isInMultiWindow)
    }

    fun onPrimaryPaused() {
        arbiter.registerPrimaryPaused()
    }

    fun onMultiWindowChanged(isInMultiWindow: Boolean, widthDp: Int, heightDp: Int) {
        arbiter.registerPrimaryMultiWindowChanged(isInMultiWindow, widthDp, heightDp)
    }

    fun onSystemBubblePosted(bubblesEnabledInSystem: Boolean) {
        bannerMessage.value = if (bubblesEnabledInSystem) {
            "System Bubble posted on isolated taskAffinity. Tap the floating bubble to inspect."
        } else {
            "Bubble notification posted. Enable Bubbles in system settings or tap Open Isolated Bubble."
        }
    }

    fun showBanner(message: String) {
        bannerMessage.value = message
    }

    fun dismissBanner() {
        bannerMessage.value = null
    }

    fun simulateLowerPermissiveBubbleClose() {
        val teardownDecision = arbiter.dispatchScopedBubbleCommand(
            BubbleScopedCommand.AttemptPrimaryTeardown,
        )
        arbiter.dispatchScopedBubbleCommand(
            BubbleScopedCommand.AttemptKillBackgroundCompute,
        )
        bannerMessage.value = teardownDecision.summary
    }

    fun spawnComputeJob(type: ComputeWorkloadType) {
        val job = computeEngine.spawnJob(type)
        bannerMessage.value = "Started ${job.title} on decoupled background pool."
    }

    fun toggleComputeJob(jobId: String) {
        computeEngine.toggleJob(jobId)
    }

    fun removeComputeJob(jobId: String) {
        computeEngine.removeJob(jobId)
    }

    fun pauseAllCompute() {
        computeEngine.pauseAll()
        bannerMessage.value = "Paused all background compute workers."
    }

    fun resumeAllCompute() {
        computeEngine.resumeAll()
        bannerMessage.value = "Resumed background compute workers."
    }

    fun addPrimaryNote(text: String) {
        arbiter.addSurfaceNote(SurfaceTier.PRIMARY, text)
    }

    fun updatePolicy(transform: (IsolationPolicy) -> IsolationPolicy) {
        viewModelScope.launch {
            val updated = transform(arbiter.policy.value)
            arbiter.applyPolicy(updated, logChange = true)
            policyRepository.updatePolicy { updated }
        }
    }

    fun clearAuditLog() {
        arbiter.clearEvents()
    }

    private data class CoreBundle(
        val policy: IsolationPolicy,
        val telemetry: EnvironmentTelemetry,
        val jobs: List<ComputeJob>,
        val history: List<Float>,
        val totalOps: Int,
    )
}
