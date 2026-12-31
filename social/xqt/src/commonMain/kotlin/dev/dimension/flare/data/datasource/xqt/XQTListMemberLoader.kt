package dev.dimension.flare.data.datasource.xqt

import dev.dimension.flare.data.database.cache.mapper.nextPageCursor
import dev.dimension.flare.data.database.cache.mapper.users
import dev.dimension.flare.data.datasource.microblog.loader.ListMemberLoader
import dev.dimension.flare.data.datasource.microblog.paging.PagingRequest
import dev.dimension.flare.data.datasource.microblog.paging.PagingResult
import dev.dimension.flare.data.network.xqt.XQTService
import dev.dimension.flare.data.network.xqt.model.AddMemberRequest
import dev.dimension.flare.data.network.xqt.model.RemoveMemberRequest
import dev.dimension.flare.data.network.xqt.model.User
import dev.dimension.flare.data.network.xqt.model.UserUnavailable
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.model.UiList
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.mapper.render

internal class XQTListMemberLoader(
    private val service: XQTService,
    private val accountKey: MicroBlogKey,
) : ListMemberLoader {
    override suspend fun loadMembers(
        pageSize: Int,
        request: PagingRequest,
        listId: String,
    ): PagingResult<UiProfile> {
        var cursor = when (request) {
            PagingRequest.Refresh -> null
            is PagingRequest.Append -> request.nextKey
            is PagingRequest.Prepend -> return PagingResult()
        }
        val visited = mutableSetOf<String?>()
        // Pages with only a continuation cursor have no on-screen item to
        // trigger Paging's next request. Resolve them within a bounded load.
        repeat(4) {
            check(visited.add(cursor)) { "X list member pagination repeated a cursor" }
            val response =
                service.getListMembers(
                    variables =
                        buildString {
                            append("{\"listId\":\"$listId\",\"count\":$pageSize")
                            if (cursor != null) append(",\"cursor\":\"$cursor\"")
                            append("}")
                        },
                )
            check(response.isSuccessful) { "Could not load X list members (HTTP ${response.code})" }
            val instructions = requireNotNull(response.body()?.data?.list?.membersTimeline?.timeline?.instructions) {
                "X list member response did not contain a timeline"
            }
            val result = instructions.users().mapNotNull { it.render(accountKey = accountKey) }
            val next = instructions.nextPageCursor(cursor)
            if (result.isNotEmpty() || next == null) return PagingResult(data = result, nextKey = next)
            cursor = next
        }
        error("X returned several empty list member pages without reaching the end; please retry")
    }

    override suspend fun addMember(
        listId: String,
        userKey: MicroBlogKey,
    ): UiProfile {
        val response = service.addMember(
            request =
                AddMemberRequest(
                    variables =
                        AddMemberRequest.Variables(
                            listID = listId,
                            userID = userKey.id,
                        ),
                ),
        )
        check(response.isSuccessful && response.body()?.data?.list != null) {
            "X did not confirm adding the member (HTTP ${response.code})"
        }
        return service
            .userById(userKey.id)
            .body()
            ?.data
            ?.user
            ?.result
            ?.let {
                when (it) {
                    is User -> it
                    is UserUnavailable -> null
                }
            }?.render(accountKey)
            ?: throw Exception("User not found")
    }

    override suspend fun removeMember(
        listId: String,
        userKey: MicroBlogKey,
    ) {
        val response = service.removeMember(
            request =
                RemoveMemberRequest(
                    variables =
                        RemoveMemberRequest.Variables(
                            listID = listId,
                            userID = userKey.id,
                        ),
                ),
        )
        check(response.isSuccessful && response.body()?.data?.list != null) {
            "X did not confirm removing the member (HTTP ${response.code})"
        }
    }

    override suspend fun loadUserLists(
        pageSize: Int,
        request: PagingRequest,
        userKey: MicroBlogKey,
    ): PagingResult<UiList> {
        // XQT getListsMemberships seems to return all lists or doesn't support pagination in the used endpoint/method signature easily?
        // The original implementation didn't use pagination.
        val result =
            service
                .getListsMemberships(
                    userId = userKey.id,
                ).body()
                ?.lists
                ?.map {
                    it.render(accountKey = accountKey)
                }.orEmpty()

        return PagingResult(
            data = result,
        )
    }
}
