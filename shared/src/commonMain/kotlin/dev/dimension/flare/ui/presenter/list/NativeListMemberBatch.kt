package dev.dimension.flare.ui.presenter.list

import dev.dimension.flare.data.datasource.microblog.capabilities
import dev.dimension.flare.data.repository.AccountRepository
import dev.dimension.flare.data.repository.accountServiceFlow
import dev.dimension.flare.di.koinInject
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.model.MicroBlogKey
import kotlinx.coroutines.flow.first
import kotlin.native.HiddenFromObjC

/** Read current membership once; writes are called only after the user's confirmation. */
@HiddenFromObjC
public class NativeListMemberBatch(private val accountType: AccountType, private val listId: String) {
    private val accountRepository: AccountRepository by koinInject()

    private suspend fun handler() =
        requireNotNull(accountServiceFlow(accountType, accountRepository).first().capabilities.list).listMemberHandler

    public suspend fun members(): Set<MicroBlogKey> = handler().readMemberKeys(listId)

    public suspend fun setMember(key: MicroBlogKey, member: Boolean) {
        handler().setMemberChecked(listId, key, member)
    }
}
