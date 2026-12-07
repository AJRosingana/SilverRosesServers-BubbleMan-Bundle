package com.example.bubble

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BubbleScopeApplication
import com.example.MainActivity
import com.example.R
import com.example.core.model.BubbleScopedCommand
import com.example.core.model.ComputeJobStatus
import com.example.core.model.ComputeWorkloadType
import com.example.ui.theme.BubbleScopeTheme

/**
 * Isolated Bubble Activity configured in AndroidManifest.xml with:
 *  - allowEmbedded="true"
 *  - resizeableActivity="true"
 *  - documentLaunchMode="always"
 *  - taskAffinity="com.aistudio.bubblescope.bubble.sandbox"
 *
 * Closing or dismissing this surface disposes ONLY this bubble task without
 * superseding MainActivity or terminating Application-scoped Background Compute.
 */
class BubbleSurfaceActivity : ComponentActivity() {

    private val orchestrator by lazy {
        (application as BubbleScopeApplication).orchestrator
    }
    private var lowerPermissiveEnv: Boolean = true
    private var closeRecorded: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lowerPermissiveEnv =
            intent?.getBooleanExtra(BubbleNotificationHelper.EXTRA_LOWER_PERMISSIVE, true) ?: true

        orchestrator.arbiter.registerBubbleOpened(
            taskId = taskId,
            lowerPermissive = lowerPermissiveEnv,
        )

        setContent {
            BubbleScopeTheme {
                BubbleSandboxScreen(
                    bubbleTaskId = taskId,
                    onDispatchCommand = { cmd ->
                        orchestrator.arbiter.dispatchScopedBubbleCommand(cmd).summary
                    },
                    onReturnToPrimary = {
                        val primaryIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        }
                        startActivity(primaryIntent)
                    },
                    onCloseIsolated = {
                        recordSafeCloseOnce()
                        finishAndRemoveTask()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            recordSafeCloseOnce()
        }
        super.onDestroy()
    }

    private fun recordSafeCloseOnce() {
        if (!closeRecorded) {
            closeRecorded = true
            orchestrator.arbiter.handleBubbleCloseSignal(
                requestedCascadeToPrimary = false,
                lowerPermissiveContext = lowerPermissiveEnv,
            )
        }
    }
}

@Composable
private fun BubbleSandboxScreen(
    bubbleTaskId: Int,
    onDispatchCommand: (BubbleScopedCommand) -> String,
    onReturnToPrimary: () -> Unit,
    onCloseIsolated: () -> Unit,
) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as BubbleScopeApplication
    val jobs by app.orchestrator.computeEngine.jobs.collectAsStateWithLifecycle()
    val totalOps by app.orchestrator.computeEngine.totalOpsPerSecond.collectAsStateWithLifecycle()
    val telemetry by app.orchestrator.arbiter.telemetry.collectAsStateWithLifecycle()

    var lastDecisionMessage by remember {
        mutableStateOf("Bubble running in isolated lower-permissive sandbox.")
    }
    var lastDecisionBlocked by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }

    val runningJobs = remember(jobs) { jobs.filter { it.status == ComputeJobStatus.RUNNING } }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header Banner
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = stringResource(R.string.cd_bubble_surface),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        Column {
                            Text(
                                text = "Bubble Sandbox",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "TASK #$bubbleTaskId • LOWER-PERMISSIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }

                    IconButton(
                        onClick = onCloseIsolated,
                        modifier = Modifier.testTag("bubble_close_icon_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close_bubble_isolated),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Live Arbitration Feedback Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (lastDecisionBlocked) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                },
                border = BorderStroke(
                    1.dp,
                    if (lastDecisionBlocked) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (lastDecisionBlocked) Icons.Filled.Security else Icons.Filled.Memory,
                        contentDescription = null,
                        tint = if (lastDecisionBlocked) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = lastDecisionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Live Decoupled Background Compute Snapshot
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Decoupled Compute",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "${runningJobs.size} active • $totalOps ops/s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    jobs.take(2).forEach { job ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = job.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = job.latestArtifact,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { job.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            )
                        }
                    }
                    Text(
                        text = "Primary Task #${telemetry.primaryTaskId} protected • ${telemetry.blockedSupersedes} supersede(s) blocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Allowed Scoped Commands
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        lastDecisionBlocked = false
                        lastDecisionMessage = onDispatchCommand(
                            BubbleScopedCommand.SpawnComputeJob(ComputeWorkloadType.PRIME_SIEVE),
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bubble_spawn_compute_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Enqueue", maxLines = 1)
                }

                FilledTonalButton(
                    onClick = {
                        lastDecisionBlocked = false
                        lastDecisionMessage = onDispatchCommand(BubbleScopedCommand.ToggleAllCompute)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bubble_toggle_compute_button"),
                ) {
                    Icon(
                        imageVector = if (runningJobs.isNotEmpty()) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (runningJobs.isNotEmpty()) "Pause" else "Resume", maxLines = 1)
                }
            }

            // Handoff Note to Primary
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    placeholder = { Text("Sync note to Primary...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bubble_handoff_note_input"),
                )
                IconButton(
                    onClick = {
                        if (noteDraft.isNotBlank()) {
                            lastDecisionBlocked = false
                            lastDecisionMessage = onDispatchCommand(
                                BubbleScopedCommand.SendHandoffNote(noteDraft),
                            )
                            noteDraft = ""
                        }
                    },
                    modifier = Modifier.testTag("bubble_send_note_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send handoff note",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Supersede Boundary Stress Buttons
            OutlinedButton(
                onClick = {
                    lastDecisionBlocked = true
                    lastDecisionMessage = onDispatchCommand(BubbleScopedCommand.AttemptPrimaryTeardown)
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.tertiary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bubble_test_teardown_button"),
            ) {
                Icon(Icons.Filled.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_trigger_downgrade))
            }

            // Navigation & Safe Isolated Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onReturnToPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bubble_return_primary_button"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Primary", maxLines = 1)
                }
                Button(
                    onClick = onCloseIsolated,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bubble_close_safely_button"),
                ) {
                    Text(stringResource(R.string.action_close_bubble_isolated), maxLines = 1)
                }
            }
        }
    }
}
