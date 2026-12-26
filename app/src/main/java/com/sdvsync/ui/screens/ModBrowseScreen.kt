package com.sdvsync.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.mods.api.NexusSortOrder
import com.sdvsync.ui.animation.StaggeredAnimatedItem
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.BrowseModCard
import com.sdvsync.ui.components.PixelIcon
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.PixelLoadingSpinner
import com.sdvsync.ui.components.SearchData
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.viewmodels.BrowseCategory
import com.sdvsync.ui.viewmodels.ModBrowseViewModel
import com.sdvsync.ui.viewmodels.NexusErrorAction
import com.sdvsync.ui.viewmodels.remoteModSourceIdentifier

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModBrowseScreen(
    viewModel: ModBrowseViewModel,
    onBack: () -> Unit,
    onModClick: (modId: String, source: String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val uriHandler = LocalUriHandler.current
    val browseError = state.error
    val loadMoreError = state.loadMoreError
    var apiKeyInput by remember { mutableStateOf("") }

    LaunchedEffect(state.hasApiKey) {
        if (state.hasApiKey) {
            apiKeyInput = ""
        }
    }

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = stringResource(R.string.mods_browse_title),
                navigationIcon = {
                    PixelIconButton(
                        pixelData = ArrowLeftData,
                        onClick = onBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.hasApiKey) {
                item {
                    StardewCard {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                stringResource(R.string.mods_api_key_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.mods_api_key_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            com.sdvsync.ui.components.StardewTextField(
                                value = apiKeyInput,
                                onValueChange = { apiKeyInput = it },
                                label = stringResource(R.string.mods_api_key_hint),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            state.apiKeyErrorRes?.let { apiKeyErrorRes ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(apiKeyErrorRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            StardewButton(
                                onClick = { viewModel.validateAndSaveApiKey(apiKeyInput) },
                                enabled = apiKeyInput.isNotBlank() && !state.isValidatingKey,
                                variant = StardewButtonVariant.Action
                            ) {
                                if (state.isValidatingKey) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(stringResource(R.string.mods_api_key_save))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.mods_api_key_get),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable {
                                    uriHandler.openUri("https://www.nexusmods.com/users/myaccount?tab=api+access")
                                }
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            item {
                com.sdvsync.ui.components.StardewTextField(
                    value = state.searchQuery,
                    onValueChange = { viewModel.search(it) },
                    placeholder = stringResource(R.string.mods_search_hint),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = state.searchNeedsMoreCharacters,
                    supportingText = if (state.searchNeedsMoreCharacters) {
                        stringResource(R.string.mods_search_minimum_characters)
                    } else {
                        null
                    },
                    leadingIcon = {
                        PixelIcon(
                            pixelData = SearchData,
                            palette = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            size = 16.dp
                        )
                    }
                )
            }

            state.detectedNexusLinkModId?.let { linkModId ->
                item {
                    StardewCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.mods_nexus_link_detected_title),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    stringResource(R.string.mods_nexus_link_detected_id, linkModId),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StardewButton(
                                onClick = { onModClick(linkModId, "nexus") },
                                variant = StardewButtonVariant.Action
                            ) {
                                Text(stringResource(R.string.mods_nexus_link_open))
                            }
                        }
                    }
                }
            }

            if (state.searchQuery.isBlank()) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.category == BrowseCategory.TRENDING,
                            onClick = { viewModel.loadCategory(BrowseCategory.TRENDING) },
                            label = stringResource(R.string.mods_trending)
                        )
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.category == BrowseCategory.LATEST,
                            onClick = { viewModel.loadCategory(BrowseCategory.LATEST) },
                            label = stringResource(R.string.mods_latest)
                        )
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.category == BrowseCategory.RECENTLY_UPDATED,
                            onClick = { viewModel.loadCategory(BrowseCategory.RECENTLY_UPDATED) },
                            label = stringResource(R.string.mods_recently_updated)
                        )
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.category == BrowseCategory.BOOKMARKS,
                            onClick = { viewModel.loadCategory(BrowseCategory.BOOKMARKS) },
                            label = stringResource(
                                R.string.mods_bookmarks_tab,
                                state.bookmarkedModIds.size
                            )
                        )
                    }
                }
            } else if (state.detectedNexusLinkModId == null) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.sortOrder == NexusSortOrder.ENDORSEMENTS,
                            onClick = { viewModel.setSortOrder(NexusSortOrder.ENDORSEMENTS) },
                            label = stringResource(R.string.mods_sort_endorsements)
                        )
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.sortOrder == NexusSortOrder.DOWNLOADS,
                            onClick = { viewModel.setSortOrder(NexusSortOrder.DOWNLOADS) },
                            label = stringResource(R.string.mods_sort_downloads)
                        )
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.sortOrder == NexusSortOrder.UPDATED_AT,
                            onClick = { viewModel.setSortOrder(NexusSortOrder.UPDATED_AT) },
                            label = stringResource(R.string.mods_sort_updated)
                        )
                    }
                }
            }

            if (state.availableCategories.size > 1 && !state.isLoading) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.sdvsync.ui.components.StardewChip(
                            selected = state.selectedCategoryFilter == null,
                            onClick = { viewModel.setCategoryFilter(null) },
                            label = stringResource(R.string.mods_category_all)
                        )
                        state.availableCategories.forEach { cat ->
                            com.sdvsync.ui.components.StardewChip(
                                selected = state.selectedCategoryFilter == cat,
                                onClick = { viewModel.setCategoryFilter(cat) },
                                label = cat
                            )
                        }
                    }
                }
            }

            if (state.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PixelLoadingSpinner()
                    }
                }
            } else if (browseError != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            stringResource(browseError.messageRes),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        when (browseError.action) {
                            NexusErrorAction.RETRY -> {
                                Spacer(Modifier.height(16.dp))
                                StardewButton(onClick = viewModel::retry) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }

                            NexusErrorAction.REPLACE_API_KEY -> {
                                Spacer(Modifier.height(16.dp))
                                StardewButton(onClick = viewModel::removeApiKey) {
                                    Text(stringResource(R.string.mods_api_key_replace))
                                }
                            }

                            NexusErrorAction.NONE -> Unit
                        }
                    }
                }
            } else if (
                state.displayedMods.isEmpty() &&
                !state.searchNeedsMoreCharacters &&
                state.detectedNexusLinkModId == null
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (state.category == BrowseCategory.BOOKMARKS && state.searchQuery.isBlank()) {
                                stringResource(R.string.mods_bookmarks_empty)
                            } else {
                                stringResource(R.string.mods_no_results)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(state.displayedMods) { index, mod ->
                    val sourceIdentifier = remoteModSourceIdentifier(mod.sourceId, mod.modId)
                    StaggeredAnimatedItem(index = index) {
                        BrowseModCard(
                            mod = mod,
                            isInstalled = state.installedSourceIds.contains(sourceIdentifier),
                            isBookmarked = state.bookmarkedModIds.contains(sourceIdentifier),
                            onToggleBookmark = { viewModel.toggleBookmark(mod) },
                            onClick = { onModClick(mod.modId, mod.sourceId) }
                        )
                    }
                }
            }

            if (
                state.searchQuery.isNotBlank() &&
                !state.isLoading &&
                browseError == null &&
                (state.hasMore || state.isLoadingMore || loadMoreError != null)
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when {
                            state.isLoadingMore -> PixelLoadingSpinner(size = 24.dp)
                            loadMoreError != null -> {
                                Text(
                                    stringResource(loadMoreError.messageRes),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                when (loadMoreError.action) {
                                    NexusErrorAction.RETRY -> {
                                        Spacer(Modifier.height(8.dp))
                                        StardewButton(onClick = viewModel::loadMore) {
                                            Text(stringResource(R.string.action_retry))
                                        }
                                    }

                                    NexusErrorAction.REPLACE_API_KEY -> {
                                        Spacer(Modifier.height(8.dp))
                                        StardewButton(onClick = viewModel::removeApiKey) {
                                            Text(stringResource(R.string.mods_api_key_replace))
                                        }
                                    }

                                    NexusErrorAction.NONE -> Unit
                                }
                            }

                            else -> StardewButton(onClick = viewModel::loadMore) {
                                Text(stringResource(R.string.mods_load_more))
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { viewModel.removeApiKey() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(R.string.mods_api_key_remove),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
