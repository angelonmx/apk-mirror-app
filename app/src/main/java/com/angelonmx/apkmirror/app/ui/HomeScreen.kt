package com.angelonmx.apkmirror.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.angelonmx.apkmirror.app.R
import com.angelonmx.apkmirror.app.SearchPrefs
import com.angelonmx.apkmirror.app.data.AppEntry

/** Main screen: title centered with Settings top right, the tab's own controls, the list, and the three tabs at the bottom. */
@Composable
fun SearchScreen(vm: MainViewModel) {
    val tab by vm.tab.collectAsState()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.autoCheckOnOpen() }
    LaunchedEffect(tab) { if (tab == 0 && vm.home.value is Load.Idle) vm.loadHome() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(120.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f).semantics { heading() })
            Box(Modifier.width(120.dp), contentAlignment = Alignment.CenterEnd) {
                OutlinedButton(onClick = { vm.open(Screen.Settings) }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.settings_button)) }
            }
        }
        when (tab) {
            0 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(onClick = { vm.loadHome() }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.refresh_recent)) }
            }
            1 -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_hint)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.doSearch(query) }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = { vm.doSearch(query) }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.search_button)) }
            }
            else -> {}
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> ExploreTab(vm)
                1 -> SearchTab(vm)
                else -> FavoritesTab(vm)
            }
        }
        NavigationBar {
            listOf(R.string.tab_explore, R.string.tab_search, R.string.tab_favorites).forEachIndexed { i, id ->
                NavigationBarItem(selected = tab == i, onClick = { vm.tab.value = i }, icon = { Spacer(Modifier.size(1.dp)) },
                    label = { Text(stringResource(id), style = MaterialTheme.typography.titleSmall) }, alwaysShowLabel = true,
                    modifier = Modifier.heightIn(min = 56.dp))
            }
        }
    }
}

@Composable
private fun AppEntryRow(e: AppEntry, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val by = e.developer?.let { ctx.getString(R.string.by_dev, it) }
    val latest = e.latestVersion?.let { ctx.getString(R.string.latest_version_found, it) }
    val spoken = listOfNotNull(e.name, by, latest, e.date).joinToString(", ")
    A11yRow(spoken, ctx.getString(R.string.open_versions), onOpen) {
        Text(e.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        by?.let { Text(it) }
        latest?.let { Text(it) }
        e.date?.let { Text(it) }
    }
}

@Composable
private fun ExploreTab(vm: MainViewModel) {
    val state by vm.home.collectAsState()
    val status by vm.homeStatus.collectAsState()
    Column(Modifier.fillMaxSize()) {
        LoadView(state, stringResource(R.string.loading_home), { vm.loadHome() }, { vm.open(Screen.Verify(vm.base)) }) { items ->
            Text(stringResource(R.string.apps_count, items.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (status.isNotEmpty()) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            LazyColumn(Modifier.fillMaxSize()) {
                items(items) { e -> AppEntryRow(e) { vm.open(Screen.Releases(e.appPath, e.name)) } }
            }
        }
    }
}

@Composable
private fun SearchTab(vm: MainViewModel) {
    val ctx = LocalContext.current
    val state by vm.search.collectAsState()
    if (state is Load.Idle) { Text(stringResource(R.string.type_name)); return }
    LoadView(state, stringResource(R.string.searching), { (state as? Load.Ok)?.value?.query?.let { vm.doSearch(it) } }, { vm.open(Screen.Verify(vm.base)) }) { sv ->
        Text(if (sv.entries.isEmpty()) stringResource(R.string.no_results, sv.query) else stringResource(R.string.results_count, sv.entries.size, sv.query),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        LazyColumn(Modifier.fillMaxSize()) {
            items(sv.entries) { e -> AppEntryRow(e) { vm.open(Screen.Releases(e.appPath, e.name)) } }
            item {
                Column(Modifier.padding(vertical = 8.dp)) {
                    if (sv.loadingMore) Text(stringResource(R.string.loading_more), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    sv.moreError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
                    if (sv.hasMore && !sv.loadingMore) BigButton(stringResource(R.string.load_more)) { vm.loadMore() }
                    if (sv.limitReached) Text(stringResource(R.string.limit_reached, SearchPrefs.limit(ctx)), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    else if (!sv.hasMore && !sv.loadingMore && sv.entries.isNotEmpty()) Text(stringResource(R.string.no_more_results))
                }
            }
        }
    }
}

@Composable
private fun FavoritesTab(vm: MainViewModel) {
    val ctx = LocalContext.current
    val favs by vm.favorites.collectAsState()
    if (favs.isEmpty()) { Text(stringResource(R.string.no_favorites)); return }
    Text(stringResource(R.string.apps_count, favs.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    LazyColumn(Modifier.fillMaxSize()) {
        items(favs) { f ->
            A11yRow(f.name, ctx.getString(R.string.open_versions), { vm.open(Screen.Releases(f.appPath, f.name)) }) {
                Text(f.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
