package dev.dimension.flare.ui.presenter.login

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.paging.Pager
import androidx.paging.cachedIn
import androidx.paging.filter
import dev.dimension.flare.common.BasePagingSource
import dev.dimension.flare.common.PagingState
import dev.dimension.flare.common.collectAsPagingItems
import dev.dimension.flare.common.toPagingState
import dev.dimension.flare.data.datasource.microblog.pagingConfig
import dev.dimension.flare.data.repository.tryRun
import dev.dimension.flare.di.koinInject
import dev.dimension.flare.model.RecommendedInstance
import dev.dimension.flare.ui.model.UiInstance
import dev.dimension.flare.ui.model.UiState
import dev.dimension.flare.ui.model.isSuccess
import dev.dimension.flare.ui.presenter.PresenterBase
import dev.dimension.flare.web.shared.WebPresenter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlin.native.HiddenFromObjC

@HiddenFromObjC
@WebPresenter("loginServiceSelect")
public class NodeInfoPresenter : PresenterBase<NodeInfoState>() {
    private val loginPlatformRegistry: LoginPlatformRegistry by koinInject()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    @Composable
    override fun body(): NodeInfoState {
        val scope = rememberCoroutineScope()
        val platforms by loginPlatformRegistry.platforms.collectAsState()
        var filter by remember { mutableStateOf("") }
        var directoryFilter by remember { mutableStateOf("") }
        var sortByUsers by remember { mutableStateOf(false) }
        var category by remember { mutableStateOf("") }
        var directoryCategories by remember { mutableStateOf<ImmutableList<String>>(persistentListOf()) }
        val categoryFlow = remember { snapshotFlow { category } }
        val directoryFlow = remember {
            snapshotFlow { directoryFilter }.debounce(250L)
        }
        // A change of ordering must not download all provider catalogs again.
        val recommendations = remember(platforms) {
            scope.async(start = CoroutineStart.LAZY) { fetchRecommendedInstances(loginPlatformRegistry) }
        }
        LaunchedEffect(recommendations) {
            directoryCategories = recommendations.await().flatMap { it.instance.categories }.distinct().sorted().toImmutableList()
            if (category.isNotEmpty() && category !in directoryCategories) category = ""
        }
        val filterFlow =
            remember {
                snapshotFlow { filter }
                    .debounce(666L)
            }
        val instances =
            remember(platforms, sortByUsers) {
                combine(
                    Pager(
                        config = pagingConfig,
                    ) {
                        LoginRecommendInstancePagingSource({ recommendations.await() }, sortByUsers)
                    }.flow.cachedIn(scope),
                    filterFlow,
                    directoryFlow,
                    categoryFlow,
                ) { pagingData, hostFilter, search, selectedCategory ->
                    pagingData.filter {
                        matchesInstanceQuery(it, search.ifBlank { hostFilter }) &&
                            (selectedCategory.isEmpty() || selectedCategory in it.categories)
                    }
                }
            }.collectAsPagingItems()

        val detectedPlatformId by remember(filterFlow, platforms) {
            filterFlow.flatMapLatest {
                flow {
                    runCatching {
                        emit(UiState.Loading())
                        loginPlatformRegistry.detectPlatformId(it)
                    }.onSuccess {
                        emit(UiState.Success(it))
                    }.onFailure {
                        emit(UiState.Error(it))
                    }
                }
            }
        }.collectAsState(UiState.Loading())

        return object : NodeInfoState {
            override val instances = instances.toPagingState()
            override val detectedPlatformId = detectedPlatformId
            override val canNext = detectedPlatformId.isSuccess
            override val directorySortedByUsers: Boolean = sortByUsers
            override val directoryCategory: String = category
            override val directoryCategories: ImmutableList<String> = directoryCategories
            override fun setDirectoryCategory(value: String) { category = value }
            override fun setDirectoryFilter(value: String) { directoryFilter = value }
            override fun setDirectorySortedByUsers(value: Boolean) { sortByUsers = value }

            override fun setFilter(value: String) {
                if (filter != value) {
                    filter = value
                }
            }
        }
    }
}

@Immutable
public interface NodeInfoState {
    public val instances: PagingState<UiInstance>
    public val detectedPlatformId: UiState<NodeData>
    public val canNext: Boolean

    public fun setFilter(value: String)
    public val directorySortedByUsers: Boolean
    public val directoryCategories: ImmutableList<String>
    public val directoryCategory: String
    public fun setDirectoryCategory(value: String)
    public fun setDirectoryFilter(value: String)
    public fun setDirectorySortedByUsers(value: Boolean)
}

private class LoginRecommendInstancePagingSource(
    private val recommendations: suspend () -> List<RecommendedInstance>,
    private val sortByUsers: Boolean,
) : BasePagingSource<Int, UiInstance>() {
    override fun getRefreshKey(state: androidx.paging.PagingState<Int, UiInstance>): Int? = null

    override suspend fun doLoad(params: LoadParams<Int>): LoadResult<Int, UiInstance> =
        LoadResult.Page(
            data = orderRecommendedInstances(recommendations(), sortByUsers),
            prevKey = null,
            nextKey = null,
        )
}

private val instanceWhitespace = Regex("\\s+")

public fun matchesInstanceQuery(instance: UiInstance, query: String): Boolean =
    query.trim().split(instanceWhitespace).filter { it.isNotBlank() }.all { token ->
        instance.name.contains(token, ignoreCase = true) ||
            instance.domain.contains(token, ignoreCase = true) ||
            instance.description.orEmpty().contains(token, ignoreCase = true) ||
            instance.platformDisplayName.contains(token, ignoreCase = true) ||
            instance.categories.any { it.contains(token, ignoreCase = true) } ||
            instance.languages.any { it.equals(token, ignoreCase = true) }
    }

public fun orderRecommendedInstances(
    recommendations: List<RecommendedInstance>,
    sortByUsers: Boolean,
): List<UiInstance> {
    val comparator = if (sortByUsers) compareByDescending<RecommendedInstance> { it.instance.usersCount }
        .thenByDescending { it.priority }
    else compareByDescending<RecommendedInstance> { it.priority }.thenByDescending { it.instance.usersCount }
    return recommendations.sortedWith(comparator).distinctBy { it.instance.platformId to it.instance.domain }.map { it.instance }
}

private suspend fun fetchRecommendedInstances(loginPlatformRegistry: LoginPlatformRegistry): List<RecommendedInstance> =
    coroutineScope {
                loginPlatformRegistry.all
                    .map { provider ->
                        async {
                            tryRun {
                                provider.recommendInstances().map { recommendation ->
                                    recommendation.copy(
                                        instance =
                                            recommendation.instance.copy(
                                                platformDisplayName = provider.metadata.displayName,
                                                platformIcon = provider.metadata.icon,
                                            ),
                                    )
                                }
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll()
                    .flatten()
            }
