package dev.dimension.flare.tv

import android.os.SystemClock
import dev.dimension.flare.data.datasource.microblog.capabilities
import dev.dimension.flare.data.datasource.microblog.list.ListMetaData
import dev.dimension.flare.data.datasource.microblog.loader.RelationActionType
import dev.dimension.flare.data.datasource.microblog.paging.PagingRequest
import dev.dimension.flare.data.datasource.microblog.paging.PagingResult
import dev.dimension.flare.data.repository.AccountMicroblogDataSource
import dev.dimension.flare.data.repository.AccountService
import dev.dimension.flare.data.repository.DiagnosticAccountManagement
import dev.dimension.flare.di.koinInject
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.model.UiInstance
import dev.dimension.flare.ui.model.UiList
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.presenter.login.LoginPlatformRegistry
import dev.dimension.flare.ui.presenter.login.matchesInstanceQuery
import dev.dimension.flare.ui.presenter.login.orderRecommendedInstances
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.util.UUID

/** Session-local, allowlisted data interface. Nothing runs unless requested.
 *  No credentials, arbitrary HTTP/shell operations, background polling or disk exports.
 *  A mutation requires a fresh exact one-use preview ticket; the caller obtains owner consent before commit. */
internal class TvDiagnosticData(private val active: () -> Boolean) : Closeable {
    private val accounts by lazy { DiagnosticAccountManagement() }
    private val service: AccountService by koinInject()
    private val login: LoginPlatformRegistry by koinInject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private data class Preview(val request: String, val accountSession: String?)
    private data class Cursor(val signature: String, val next: String?, val buffered: List<JSONObject> = emptyList(), val partial: Boolean = false)
    private val previews = TvDiagnosticTicketStore<Preview>(clock = SystemClock::elapsedRealtime)
    private val cursors = LinkedHashMap<String, Cursor>()
    private var catalog: List<UiInstance>? = null
    private var catalogAt = 0L
    private var catalogFailures: List<String> = emptyList()

    private val mutableOps = setOf("activate_account", "reorder_accounts", "remove_account", "set_follow", "create_list", "rename_list", "delete_list", "set_member")

    fun handle(payload: String): JSONObject {
        if (!active()) return error("inactive_or_not_paired")
        return try {
            val input = JSONObject(payload)
            runBlocking {
                val task = scope.async { execute(input) }
                try { withTimeout(30_000L) { task.await() } } finally { if (!task.isCompleted) task.cancel() }
            }
        } catch (_: CancellationException) {
            error("operation_cancelled_or_uncertain")
        } catch (_: IllegalArgumentException) {
            error("invalid_request")
        } catch (_: Exception) {
            error("operation_failed_or_unavailable")
        }
    }

    private fun error(code: String) = JSONObject().put("error", code)
    private fun ok() = JSONObject().put("ok", true)

    private fun JSONObject.requiredString(key: String, max: Int = 500): String =
        getString(key).also { require(it.isNotBlank() && it.length <= max && it.none { c -> c.code < 32 }) }
    private fun JSONObject.accountKey(): MicroBlogKey = MicroBlogKey.valueOf(requiredString("account"))
    private fun JSONObject.profileKey(): MicroBlogKey = MicroBlogKey.valueOf(requiredString("profile"))
    private suspend fun account(input: JSONObject): AccountMicroblogDataSource =
        service.allAccountServicesFlow().first().firstOrNull { it.accountKey == input.accountKey() }
            ?: throw IllegalArgumentException("Unknown account")

    private suspend fun execute(input: JSONObject): JSONObject {
        if (!active()) return error("inactive_or_not_paired")
        val op = input.requiredString("op", 40)
        return when (op) {
            "capabilities" -> ok().put("schema", 1).put("reads", JSONArray(listOf("catalog", "accounts", "following", "search_profiles", "lists", "members", "relation")))
                .put("mutations", JSONArray(mutableOps.toList())).put("maxPageSize", 20)
            "catalog" -> readCatalog(input)
            "accounts" -> readAccounts()
            "following", "search_profiles", "lists", "members" -> readPage(op, input)
            "relation" -> {
                val handler = account(input).dataSource.capabilities.relation?.relationHandler ?: return error("unsupported")
                val relation = handler.dataSource.relation(input.profileKey())
                ok().put("following", relation.following).put("pending", relation.hasPendingFollowRequestFromYou)
            }
            "preview" -> prepare(input.getJSONObject("change"))
            "commit" -> commit(input.requiredString("ticket", 100))
            else -> error("unsupported_operation")
        }
    }

    private suspend fun readAccounts(): JSONObject {
        val activeAccount = accounts.active()
        val services = service.allAccountServicesFlow().first().associateBy { it.accountKey }
        val items = accounts.accounts().map { entry ->
            val c = services[entry.accountKey]?.dataSource?.capabilities
            JSONObject().put("key", entry.accountKey.toString()).put("platform", entry.platformId)
                .put("available", entry.platformAvailable).put("active", entry.accountKey == activeAccount)
                .put("profiles", c?.profile != null).put("lists", c?.list != null)
                .put("follow", c?.relation?.supportedRelationTypes?.contains(RelationActionType.Follow) == true)
        }
        return ok().put("items", JSONArray(items))
    }

    private suspend fun readCatalog(input: JSONObject): JSONObject {
        val now = SystemClock.elapsedRealtime()
        if (catalog == null || (input.optBoolean("refresh") && now - catalogAt > 10_000L) || now - catalogAt > 300_000L) {
            val providers = login.all
            val results = coroutineScope {
                providers.map { provider ->
                    async {
                        try {
                            provider.platformId to (withTimeoutOrNull(15_000L) {
                                provider.recommendInstances().map { it.copy(instance = it.instance.copy(platformDisplayName = provider.metadata.displayName, platformIcon = provider.metadata.icon)) }
                            } ?: emptyList())
                        } catch (error: CancellationException) { throw error }
                        catch (_: Exception) { provider.platformId to emptyList() }
                    }
                }.awaitAll()
            }
            catalogFailures = results.filter { it.second.isEmpty() }.map { it.first }
            catalog = orderRecommendedInstances(results.flatMap { it.second }, true)
            catalogAt = now
        }
        val all = catalog.orEmpty()
        val query = input.optString("query").take(200)
        val category = input.optString("category").take(100)
        val language = input.optString("language").take(24)
        val platform = input.optString("platform").take(50)
        val items = all.filter {
            matchesInstanceQuery(it, query) && (category.isEmpty() || category in it.categories) &&
                (language.isEmpty() || it.languages.any { lang -> lang.equals(language, true) }) &&
                (platform.isEmpty() || it.platformId == platform)
        }
        val offset = input.optInt("offset", 0).coerceIn(0, items.size)
        val limit = input.optInt("limit", 15).coerceIn(1, 20)
        return ok().put("total", items.size).put("offset", offset)
            .put("nextOffset", if (offset + limit < items.size) offset + limit else JSONObject.NULL)
            .put("unavailableOrEmptyProviders", JSONArray(catalogFailures))
            .put("categories", JSONArray(all.flatMap { it.categories }.distinct().sorted()))
            .put("languages", JSONArray(all.flatMap { it.languages }.distinct().sorted()))
            .put("items", JSONArray(items.drop(offset).take(limit).map(::instanceJson)))
    }

    private fun instanceJson(i: UiInstance) = JSONObject().put("domain", i.domain).put("name", i.name.take(200))
        .put("description", i.description?.take(1000) ?: JSONObject.NULL).put("platform", i.platformId)
        .put("users", i.usersCount.takeIf { it > 0 } ?: JSONObject.NULL)
        .put("activeUsersLastWeek", i.activeUsersLastWeek ?: JSONObject.NULL)
        .put("categories", JSONArray(i.categories)).put("languages", JSONArray(i.languages))

    private fun profileJson(p: UiProfile) = JSONObject().put("key", p.key.toString()).put("handle", p.handle.display.take(200))
        .put("name", p.name.innerText.take(200)).put("description", p.description?.innerText?.take(700) ?: JSONObject.NULL)
        .put("followers", p.matrices.fansCount).put("following", p.matrices.followsCount)
        .put("posts", p.matrices.statusesCount).put("languages", JSONArray(p.sourceLanguages))

    private fun listJson(l: UiList.List) = JSONObject().put("id", l.id).put("title", l.title.take(200))
        .put("description", l.description?.take(500) ?: JSONObject.NULL).put("readonly", l.readonly)
    private fun writePage(items: List<JSONObject>, signature: String, remoteNext: String?, partial: Boolean): JSONObject {
        // Bounded responses, even when a platform ignores the requested page size.
        val output = items.take(15)
        val remaining = items.drop(output.size)
        val next = if (remaining.isNotEmpty() || remoteNext != null) {
            val id = UUID.randomUUID().toString()
            cursors[id] = Cursor(signature, remoteNext, remaining, partial)
            if (cursors.size > 64) cursors.remove(cursors.keys.first())
            id
        } else null
        return ok().put("items", JSONArray(output)).put("next", next ?: JSONObject.NULL).put("partial", partial)
    }
    private fun <T : Any> page(page: PagingResult<T>, signature: String, mapper: (T) -> JSONObject): JSONObject {
        require(page.data.size <= 200)
        val partial = page.continuationFailure != null || page.sourceFailures.isNotEmpty()
        return writePage(page.data.map(mapper), signature, page.nextKey.takeUnless { page.continuationFailure != null }, partial)
    }

    private suspend fun readPage(op: String, input: JSONObject): JSONObject {
        val a = account(input)
        val capability = a.dataSource.capabilities
        val signature = JSONArray(listOf(op, a.accountKey.toString(), a.sessionId, input.optString("list"), input.optString("query"), input.optInt("limit", 15).coerceIn(1,20))).toString()
        val cursorId = input.optString("cursor")
        val cursor = if (cursorId.isEmpty()) null else cursors.remove(cursorId) ?: throw IllegalArgumentException("Unknown cursor")
        if (cursor != null) {
            require(cursor.signature == signature)
            if (cursor.buffered.isNotEmpty()) return writePage(cursor.buffered, signature, cursor.next, cursor.partial)
        }
        val paging = cursor?.next?.let { PagingRequest.Append(it) } ?: PagingRequest.Refresh
        val size = input.optInt("limit", 15).coerceIn(1, 20)
        return when (op) {
            "following" -> {
                val profile = capability.profile ?: return error("unsupported")
                page(profile.following(a.accountKey).load(size, paging), signature, ::profileJson)
            }
            "search_profiles" -> {
                val search = capability.search ?: return error("unsupported")
                page(search.searchUser(input.requiredString("query", 200)).load(size, paging), signature, ::profileJson)
            }
            "lists" -> {
                val lists = capability.list ?: return error("unsupported")
                page(lists.listHandler.readPage(size, paging), signature, ::listJson)
            }
            "members" -> {
                val lists = capability.list ?: return error("unsupported")
                page(lists.listMemberHandler.readMembersPage(input.requiredString("list"), size, paging), signature, ::profileJson)
            }
            else -> error("unsupported")
        }
    }

    private suspend fun prepare(change: JSONObject): JSONObject {
        val op = change.requiredString("op", 40)
        require(op in mutableOps)
        val normalized = JSONObject().put("op", op)
        val a = if (op in setOf("activate_account", "remove_account", "reorder_accounts")) null else account(change)
        if (op == "reorder_accounts") {
            val supplied = change.getJSONArray("order")
            val order = List(supplied.length()) { supplied.getString(it) }
            val actual = accounts.accounts().map { it.accountKey.toString() }
            require(order.size == actual.size && order.toSet() == actual.toSet())
            normalized.put("order", JSONArray(order))
        } else {
            val key = change.accountKey()
            require(accounts.accounts().any { it.accountKey == key })
            normalized.put("account", key.toString())
        }
        when (op) {
            "set_follow" -> {
                val relation = a?.dataSource?.capabilities?.relation ?: return error("unsupported")
                if (RelationActionType.Follow !in relation.supportedRelationTypes) return error("unsupported")
                normalized.put("profile", change.profileKey().toString()).put("following", change.getBoolean("following"))
            }
            "create_list", "rename_list", "delete_list", "set_member" -> {
                val lists = a?.dataSource?.capabilities?.list ?: return error("unsupported")
                if (op != "create_list") {
                    val id = change.requiredString("list")
                    require(!lists.listHandler.readInfo(id).readonly)
                    normalized.put("list", id)
                }
                if (op == "create_list" || op == "rename_list") {
                    normalized.put("title", change.requiredString("title", 100))
                    if (change.has("description")) normalized.put("description", change.getString("description").take(500))
                }
                if (op == "set_member") normalized.put("profile", change.profileKey().toString()).put("member", change.getBoolean("member"))
            }
        }
        val ticket = previews.issue(Preview(normalized.toString(), a?.sessionId))
        return ok().put("ticket", ticket).put("expiresSeconds", 180).put("change", normalized)
            .put("requiresOwnerApproval", true)
    }

    private suspend fun commit(ticket: String): JSONObject {
        val preview = previews.consume(ticket) ?: return error("unknown_or_consumed_ticket")
        if (!active()) return error("inactive_or_not_paired")
        val input = JSONObject(preview.request)
        val op = input.getString("op")
        val a = if (preview.accountSession != null) account(input) else null
        if (a != null && (preview.accountSession != a.sessionId ||
                !service.isSessionActive(a.accountKey, a.sessionId))) return error("account_session_changed")
        if (!active()) return error("inactive_or_not_paired")
        return when (op) {
            "activate_account" -> { accounts.activate(input.accountKey()); ok() }
            "remove_account" -> { accounts.remove(input.accountKey()); ok() }
            "reorder_accounts" -> {
                val order = input.getJSONArray("order")
                accounts.reorder(List(order.length()) { MicroBlogKey.valueOf(order.getString(it)) }); ok()
            }
            "set_follow" -> {
                val handler = a?.dataSource?.capabilities?.relation?.relationHandler ?: return error("unsupported")
                val result = handler.setFollowingChecked(input.profileKey(), input.getBoolean("following"))
                val desired = input.getBoolean("following")
                val confirmed = if (desired) result.following || result.hasPendingFollowRequestFromYou else !result.following && !result.hasPendingFollowRequestFromYou
                JSONObject().put("ok", confirmed).put("following", result.following).put("pending", result.hasPendingFollowRequestFromYou)
            }
            "create_list", "rename_list", "delete_list", "set_member" -> {
                val lists = a?.dataSource?.capabilities?.list ?: return error("unsupported")
                if (op != "create_list" && lists.listHandler.readInfo(input.getString("list")).readonly) return error("readonly")
                if (!active()) return error("inactive_or_not_paired")
                when (op) {
                    "create_list" -> ok().put("list", listJson(lists.listHandler.createChecked(ListMetaData(input.getString("title"), input.optString("description").takeIf { input.has("description") }))))
                    "rename_list" -> {
                        val id = input.getString("list")
                        val existing = lists.listHandler.readInfo(id)
                        ok().put("list", listJson(lists.listHandler.updateChecked(id, ListMetaData(input.getString("title"), if (input.has("description")) input.getString("description") else existing.description))))
                    }
                    "delete_list" -> { lists.listHandler.deleteChecked(input.getString("list")); ok() }
                    else -> { lists.listMemberHandler.setMemberChecked(input.getString("list"), input.profileKey(), input.getBoolean("member")); ok() }
                }
            }
            else -> error("unsupported_operation")
        }
    }

    override fun close() { scope.cancel() }
}
