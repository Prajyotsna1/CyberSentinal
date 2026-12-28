// Adapted from https://suiss.app/ui/r/kotlin-suiss/collapsible.json
// Copyright (c) 2026 ademceper. MIT license in THIRD_PARTY_NOTICES.md.
package com.example.scamcallmonitor.ui.suiss

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics

@Immutable
private data class CollapsibleState(
    val requester: BringIntoViewRequester,
    val expanded: Boolean,
    val enabled: Boolean,
    val onExpandedChange: (Boolean) -> Unit,
)

private val LocalCollapsible = staticCompositionLocalOf<CollapsibleState?> { null }

@Composable
internal fun Collapsible(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    CompositionLocalProvider(LocalCollapsible provides CollapsibleState(requester, expanded, enabled, onExpandedChange)) {
        Column(modifier = modifier.bringIntoViewRequester(requester), content = content)
    }
}

@Composable
internal fun CollapsibleTrigger(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val state = LocalCollapsible.current ?: error("CollapsibleTrigger must be used within a Collapsible.")
    Row(
        modifier = modifier
            .semantics {
                if (state.enabled) {
                    if (state.expanded) {
                        collapse { state.onExpandedChange(false); true }
                    } else {
                        expand { state.onExpandedChange(true); true }
                    }
                }
            }
            .clickable(
                enabled = state.enabled,
                role = Role.Button,
                onClick = { state.onExpandedChange(!state.expanded) },
            ),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun CollapsibleContent(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = LocalCollapsible.current ?: error("CollapsibleContent must be used within a Collapsible.")
    AnimatedVisibility(
        visible = state.expanded,
        modifier = modifier,
        enter = expandVertically(tween(250), expandFrom = Alignment.Top) + fadeIn(tween(250)),
        exit = shrinkVertically(tween(200), shrinkTowards = Alignment.Top) + fadeOut(tween(200)),
    ) {
        // Wait for the expanded bounds. Requesting during the enter animation only reveals the header.
        if (state.expanded && transition.currentState == EnterExitState.Visible) {
            LaunchedEffect(state.requester) { state.requester.bringIntoView() }
        }
        Column(content = content)
    }
}
