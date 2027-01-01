package dev.dimension.flare.data.repository

import dev.dimension.flare.di.koinInject
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.ui.model.UiAccount
import dev.dimension.flare.ui.model.takeSuccess
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.native.HiddenFromObjC

/** The diagnostic facade exposes account metadata, never login credentials. */
@HiddenFromObjC
public class DiagnosticAccountManagement {
    private val repository: AccountRepository by koinInject()
    public suspend fun accounts(): List<UiAccount> = repository.allAccounts.first()
    public suspend fun active(): MicroBlogKey? = repository.activeAccount.first().takeSuccess()?.accountKey
    public suspend fun activate(key: MicroBlogKey) {
        require(accounts().any { it.accountKey == key && it.platformAvailable })
        repository.setActiveAccount(key)
        withTimeout(5_000L) { repository.activeAccount.first { it.takeSuccess()?.accountKey == key } }
    }
    public suspend fun reorder(order: List<MicroBlogKey>) {
        val current = accounts().map { it.accountKey }
        require(order.size == current.size && order.toSet() == current.toSet())
        repository.updateAccountOrder(order).join()
        withTimeout(5_000L) { repository.allAccounts.first { it.map { entry -> entry.accountKey } == order } }
    }
    public suspend fun remove(key: MicroBlogKey) {
        require(accounts().any { it.accountKey == key })
        repository.delete(key)
        withTimeout(5_000L) { repository.allAccounts.first { entries -> entries.none { it.accountKey == key } } }
    }
}
