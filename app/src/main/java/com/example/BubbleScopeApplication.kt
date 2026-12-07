package com.example

import android.app.Application
import com.example.core.arbiter.SurfacePermissionArbiter
import com.example.core.data.PolicyRepository
import com.example.core.engine.BackgroundComputeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Process-wide orchestrator container.
 * Keeping the Compute Engine and Permission Arbiter at the Application level ensures
 * neither Bubble dismissals nor Split-Screen activity reconfigurations disrupt compute.
 */
class SurfaceOrchestrator(application: Application) {
    val policyRepository = PolicyRepository(application)
    val computeEngine = BackgroundComputeEngine()
    val arbiter = SurfacePermissionArbiter(computeEngine)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        appScope.launch {
            policyRepository.policyFlow.collect { storedPolicy ->
                arbiter.applyPolicy(storedPolicy, logChange = false)
            }
        }
    }
}

class BubbleScopeApplication : Application() {
    lateinit var orchestrator: SurfaceOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        orchestrator = SurfaceOrchestrator(this)
    }
}
