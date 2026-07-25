package com.localbuzz.app.domain.usecase.buzz

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.BuzzMessagePage
import com.localbuzz.app.domain.repository.BlockRepository
import com.localbuzz.app.domain.repository.BuzzRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Merges the live message list with the current user's live block list and
 * filters out any message authored by a blocked uid (BUZZ.md §6) — always
 * client-side; blocks are private, Buzz channels are shared reads by
 * design, so there is no server-side filter to lean on instead.
 */
class ObserveVisibleBuzzMessagesUseCase @Inject constructor(
    private val buzzRepository: BuzzRepository,
    private val blockRepository: BlockRepository,
) {
    operator fun invoke(channelId: String, uid: String?, limit: Int = 50): Flow<DomainResult<BuzzMessagePage>> {
        val blockedUids = if (uid == null) {
            flowOf(DomainResult.Success(emptyList()))
        } else {
            blockRepository.observeBlockedUsers(uid)
        }

        return combine(buzzRepository.observeMessages(channelId, limit), blockedUids) { messagesResult, blocksResult ->
            when (messagesResult) {
                is DomainResult.Failure -> messagesResult
                is DomainResult.Success -> {
                    val blockedUidSet = (blocksResult as? DomainResult.Success)?.value?.map { it.blockedUid }?.toSet().orEmpty()
                    val page = messagesResult.value
                    DomainResult.Success(page.copy(messages = page.messages.filterNot { it.authorUid in blockedUidSet }))
                }
            }
        }
    }
}
