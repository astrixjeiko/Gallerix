package com.astrix.gallerix.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.theme.gallerix

/** A box around a list: pull down from the top of the list to read the library again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullRefresh(
    vm: MediaViewModel,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val refreshing by vm.pulling.collectAsStateWithLifecycle()
    val state = rememberPullToRefreshState()
    Box(
        modifier.pullToRefresh(
            isRefreshing = refreshing, state = state, enabled = enabled, onRefresh = { vm.forceRefresh() }
        )
    ) {
        content()
        PullToRefreshDefaults.Indicator(
            state = state, isRefreshing = refreshing,
            modifier = Modifier.align(Alignment.TopCenter),
            containerColor = MaterialTheme.colorScheme.background,
            color = MaterialTheme.gallerix.accent
        )
    }
}