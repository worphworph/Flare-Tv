package dev.dimension.flare.data.datasource.microblog.handler

import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.map
import dev.dimension.flare.common.CacheData
import dev.dimension.flare.common.Cacheable
import dev.dimension.flare.data.database.cache.CacheDatabase
import dev.dimension.flare.data.database.cache.connect
import dev.dimension.flare.data.database.cache.mapper.toDbUser
import dev.dimension.flare.data.database.cache.mapper.upsertUsers
import dev.dimension.flare.data.database.cache.model.DbList
import dev.dimension.flare.data.database.cache.model.DbListMember
import dev.dimension.flare.data.database.observeReaderFirst
import dev.dimension.flare.data.database.readerFirstFlow
import dev.dimension.flare.data.datasource.microblog.loader.ListMemberLoader
import dev.dimension.flare.data.datasource.microblog.paging.PagingRequest
import dev.dimension.flare.data.datasource.microblog.paging.createPagingRemoteMediator
import dev.dimension.flare.data.datasource.microblog.pagingConfig
import dev.dimension.flare.data.model.ProxyRef
import dev.dimension.flare.data.repository.tryRun
import dev.dimension.flare.di.koinInject
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.model.DbAccountType
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.model.UiList
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.withProxy
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.native.HiddenFromObjC

@OptIn(ExperimentalPagingApi::class)
@HiddenFromObjC
public class ListMemberHandler(
    private val pagingKey: String,
    private val accountKey: MicroBlogKey,
    private val loader: ListMemberLoader,
) {
    private val accountType: DbAccountType = AccountType.Specific(accountKey)
    private val database: CacheDatabase by koinInject()
    private val pendingAdds = MutableStateFlow(emptySet<Pair<String, MicroBlogKey>>())
    private val memberPagingKey: String
        get() = "${pagingKey}_members"

    public fun listMembers(listId: String): Flow<PagingData<UiProfile>> {
        val listKey = MicroBlogKey(listId, accountKey.host)
        return Pager(
            config = pagingConfig,
            remoteMediator =
                createPagingRemoteMediator(
                    pagingKey = "${memberPagingKey}_$listId",
                    completeEmptyRefresh = true,
                    database = database,
                    onLoad = { pageSize, request ->
                        loader.loadMembers(
                            pageSize = pageSize,
                            request = request,
                            listId = listId,
                        )
                    },
                    onSaveInTransaction = { request, data ->
                        if (request == PagingRequest.Refresh) {
                            database.listDao().deleteMembersByListKey(listKey)
                        }
                        database.listDao().insertAllMember(
                            data.map { item ->
                                DbListMember(
                                    listKey = listKey,
                                    memberKey = item.key,
                                )
                            },
                        )
                        database.upsertUsers(data.map { it.toDbUser() })
                    },
                ),
            pagingSourceFactory = {
                database.listDao().getListMembers(
                    listKey = listKey,
                )
            },
        ).flow.map {
            it.map {
                it.user.content.withProxy(ProxyRef.forAccount(accountKey))
            }
        }
    }

    public fun listMembersListFlow(listId: String): Flow<List<UiProfile>> {
        val listKey = MicroBlogKey(listId, accountKey.host)
        return readerFirstFlow(
            initialRead = { database.listDao().getListMembersSync(listKey = listKey) },
            observe = { database.listDao().getListMembersFlow(listKey = listKey) },
        ).map { members ->
            members.map { member ->
                member.user.content.withProxy(ProxyRef.forAccount(accountKey))
            }
        }
    }

    public fun listMemberKeysFlow(listId: String): Flow<Set<MicroBlogKey>> {
        val listKey = MicroBlogKey(listId, accountKey.host)
        return database
            .observeReaderFirst("DbListMember") {
                database.listDao().getListMemberKeysSync(listKey)
            }.map { it.toSet() }
    }

    public suspend fun readMembersPage(listId: String, pageSize: Int, request: PagingRequest): dev.dimension.flare.data.datasource.microblog.paging.PagingResult<UiProfile> =
        loader.loadMembers(pageSize, request, listId)

    /** Full membership is needed before an existing member can be deselected.
     * Only member keys are retained; this never loads individual timelines. */
    public suspend fun readMemberKeys(listId: String): Set<MicroBlogKey> {
        val keys = mutableSetOf<MicroBlogKey>()
        val seen = mutableSetOf<String>()
        var request: PagingRequest = PagingRequest.Refresh
        while (true) {
            val page = loader.loadMembers(pageSize = 100, request = request, listId = listId)
            keys += page.data.map { it.key }
            val next = page.nextKey ?: return keys
            check(seen.add(next)) { "Repeated list member cursor" }
            delay(250)
            request = PagingRequest.Append(next)
        }
    }

    /** Explicit, checked native mutation. No speculative cache change or silent failure. */
    public suspend fun setMemberChecked(listId: String, userKey: MicroBlogKey, member: Boolean) {
        val listKey = MicroBlogKey(listId, accountKey.host)
        if (member) {
            val user = loader.addMember(listId, userKey)
            database.connect {
                database.upsertUsers(listOf(user.toDbUser()))
                database.listDao().insertAllMember(listOf(DbListMember(listKey, user.key)))
            }
        } else {
            loader.removeMember(listId, userKey)
            database.connect { database.listDao().deleteMemberFromList(memberKey = userKey, listKey = listKey) }
        }
    }

    public suspend fun addMember(
        listId: String,
        userKey: MicroBlogKey,
    ) {
        val requestKey = listId to userKey
        if (requestKey in pendingAdds.getAndUpdate { it + requestKey }) return
        try {
            if (userKey in database.listDao().getListMemberKeysSync(MicroBlogKey(listId, accountKey.host))) return
            val listKey = MicroBlogKey(listId, accountKey.host)
            tryRun {
                loader.addMember(listId, userKey)
            }.onSuccess { user ->
                database.connect {
                    database.upsertUsers(
                        listOf(user.toDbUser()),
                    )
                    database.listDao().insertAllMember(
                        listOf(
                            DbListMember(
                                listKey = listKey,
                                memberKey = user.key,
                            ),
                        ),
                    )
                }
            }
        } finally {
            pendingAdds.update { it - requestKey }
        }
    }

    public suspend fun removeMember(
        listId: String,
        userKey: MicroBlogKey,
    ) {
        val listKey = MicroBlogKey(listId, accountKey.host)
        database.connect {
            database.listDao().deleteMemberFromList(
                listKey = listKey,
                memberKey = userKey,
            )
        }
        tryRun {
            loader.removeMember(listId, userKey)
        }.onFailure {
            database.connect {
                database.listDao().insertAllMember(
                    listOf(
                        DbListMember(
                            listKey = listKey,
                            memberKey = userKey,
                        ),
                    ),
                )
            }
        }
    }

    private val userListsPagingKey: String
        get() = "${pagingKey}_user_lists"

    public fun userLists(userKey: MicroBlogKey): CacheData<List<UiList>> =
        Cacheable(
            fetchSource = {
                tryRun {
                    val result =
                        loader.loadUserLists(
                            pageSize = 100,
                            request = PagingRequest.Refresh,
                            userKey = userKey,
                        )
                    val data = result.data
                    database.connect {
                        database.listDao().insertAllList(
                            data.map { item ->
                                DbList(
                                    listKey = MicroBlogKey(item.id, accountKey.host),
                                    accountType = accountType,
                                    content = DbList.ListContent(item),
                                )
                            },
                        )
                        database.listDao().insertAllMember(
                            data.map { item ->
                                DbListMember(
                                    listKey = MicroBlogKey(item.id, accountKey.host),
                                    memberKey = userKey,
                                )
                            },
                        )
                    }
                }
            },
            cacheSource = {
                readerFirstFlow(
                    initialRead = { database.listDao().getUserByKeySync(userKey) },
                    observe = { database.listDao().getUserByKeyFlow(userKey) },
                ).filterNotNull()
                    .map {
                        it.listMemberships.map {
                            it.list.content.data.withProxy(ProxyRef.forAccount(accountKey))
                        }
                    }
            },
        )
}
