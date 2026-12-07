package com.example.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.IsolationPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.policyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bubblescope_isolation_policies",
)

class PolicyRepository(private val context: Context) {

    private object Keys {
        val STRICT_NON_SUPERSEDING = booleanPreferencesKey("strict_non_superseding_guard")
        val DECOUPLE_BACKGROUND = booleanPreferencesKey("decouple_background_compute")
        val PRESERVE_SPLIT_STATE = booleanPreferencesKey("preserve_split_screen_state")
        val SANDBOX_RESTRICTED_BUBBLE = booleanPreferencesKey("sandbox_bubble_restricted_env")
    }

    val policyFlow: Flow<IsolationPolicy> = context.policyDataStore.data.map { prefs ->
        IsolationPolicy(
            strictNonSupersedingGuard = prefs[Keys.STRICT_NON_SUPERSEDING] ?: true,
            decoupleBackgroundCompute = prefs[Keys.DECOUPLE_BACKGROUND] ?: true,
            preserveSplitScreenState = prefs[Keys.PRESERVE_SPLIT_STATE] ?: true,
            sandboxBubbleOnRestrictedEnv = prefs[Keys.SANDBOX_RESTRICTED_BUBBLE] ?: true,
        )
    }

    suspend fun updatePolicy(transform: (IsolationPolicy) -> IsolationPolicy) {
        context.policyDataStore.edit { prefs ->
            val current = IsolationPolicy(
                strictNonSupersedingGuard = prefs[Keys.STRICT_NON_SUPERSEDING] ?: true,
                decoupleBackgroundCompute = prefs[Keys.DECOUPLE_BACKGROUND] ?: true,
                preserveSplitScreenState = prefs[Keys.PRESERVE_SPLIT_STATE] ?: true,
                sandboxBubbleOnRestrictedEnv = prefs[Keys.SANDBOX_RESTRICTED_BUBBLE] ?: true,
            )
            val updated = transform(current)
            prefs[Keys.STRICT_NON_SUPERSEDING] = updated.strictNonSupersedingGuard
            prefs[Keys.DECOUPLE_BACKGROUND] = updated.decoupleBackgroundCompute
            prefs[Keys.PRESERVE_SPLIT_STATE] = updated.preserveSplitScreenState
            prefs[Keys.SANDBOX_RESTRICTED_BUBBLE] = updated.sandboxBubbleOnRestrictedEnv
        }
    }
}
