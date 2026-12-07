package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CapabilityAccess
import com.example.core.model.CapabilityRule
import com.example.core.model.IsolationPolicy
import com.example.ui.viewmodel.MainUiState

private enum class TraceFilter(val label: String) {
    ALL("All"),
    BLOCKED("Blocked"),
    LIFECYCLE("Lifecycle"),
}

@Composable
fun PolicyAuditScreen(
    state: MainUiState,
    onUpdatePolicy: ((IsolationPolicy) -> IsolationPolicy) -> Unit,
    onClearTrace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeFilter by remember { mutableStateOf(TraceFilter.ALL) }
    val filteredEvents = remember(state.events, activeFilter) {
        when (activeFilter) {
            TraceFilter.ALL -> state.events
            TraceFilter.BLOCKED -> state.events.filter { it.blocked }
            TraceFilter.LIFECYCLE -> state.events.filterNot { it.blocked }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Enforced Policy Switches (DataStore-backed)
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.section_isolation_policies),
                        style = MaterialTheme.typography.titleMedium,
                    )

                    PolicySwitchRow(
                        title = "Strict Non-Superseding Guard",
                        subtitle = "Block lower-permissive Bubble close cascades from terminating Primary.",
                        checked = state.policy.strictNonSupersedingGuard,
                        tag = "policy_strict_guard_switch",
                        onCheckedChange = { enabled ->
                            onUpdatePolicy { it.copy(strictNonSupersedingGuard = enabled) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PolicySwitchRow(
                        title = "Decouple Background Compute",
                        subtitle = "Bind workers to Application SupervisorJob so Bubble/Activity closures never cancel jobs.",
                        checked = state.policy.decoupleBackgroundCompute,
                        tag = "policy_decouple_compute_switch",
                        onCheckedChange = { enabled ->
                            onUpdatePolicy { it.copy(decoupleBackgroundCompute = enabled) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PolicySwitchRow(
                        title = "Preserve Split-Screen Geometry",
                        subtitle = "Retain active state & compute pipelines across multi-window resizes.",
                        checked = state.policy.preserveSplitScreenState,
                        tag = "policy_split_preserve_switch",
                        onCheckedChange = { enabled ->
                            onUpdatePolicy { it.copy(preserveSplitScreenState = enabled) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PolicySwitchRow(
                        title = "Auto-Sandbox Restricted Bubbles",
                        subtitle = "Constrain Bubbles in lower-permissive environments to non-destructive scoped dispatch.",
                        checked = state.policy.sandboxBubbleOnRestrictedEnv,
                        tag = "policy_sandbox_bubble_switch",
                        onCheckedChange = { enabled ->
                            onUpdatePolicy { it.copy(sandboxBubbleOnRestrictedEnv = enabled) }
                        },
                    )
                }
            }
        }

        // Permissive Capability Matrix
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.section_permissive_matrix),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "CAPABILITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.7f),
                        )
                        Text(
                            text = "PRIMARY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "BUBBLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "COMPUTE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    state.capabilityMatrix.forEachIndexed { idx, rule ->
                        CapabilityMatrixRow(rule = rule)
                        if (idx < state.capabilityMatrix.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }

        // Audit Log Filter Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${stringResource(R.string.section_audit_trace)} (${filteredEvents.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TextButton(
                        onClick = onClearTrace,
                        modifier = Modifier.testTag("clear_audit_trace_button"),
                    ) {
                        Text(stringResource(R.string.action_clear_log))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TraceFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}_chip"),
                        )
                    }
                }
            }
        }

        if (filteredEvents.isEmpty()) {
            item {
                Text(
                    text = "No arbiter events match this filter yet. Launch or test a Bubble close to inspect live interceptions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else {
            items(filteredEvents, key = { it.id }) { event ->
                ArbiterEventRow(event = event)
            }
        }
    }
}

@Composable
private fun PolicySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun CapabilityMatrixRow(rule: CapabilityRule) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.weight(1.7f)) {
            Text(
                text = rule.capability,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = rule.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        AccessBadge(access = rule.primaryAccess, modifier = Modifier.weight(1f))
        AccessBadge(access = rule.bubbleAccess, modifier = Modifier.weight(1f))
        AccessBadge(access = rule.backgroundAccess, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AccessBadge(
    access: CapabilityAccess,
    modifier: Modifier = Modifier,
) {
    val color = when (access) {
        CapabilityAccess.OWNER -> MaterialTheme.colorScheme.secondary
        CapabilityAccess.SCOPED_DISPATCH -> MaterialTheme.colorScheme.primary
        CapabilityAccess.READ_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
        CapabilityAccess.DENIED_GUARDED -> MaterialTheme.colorScheme.tertiary
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = access.badge,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}
