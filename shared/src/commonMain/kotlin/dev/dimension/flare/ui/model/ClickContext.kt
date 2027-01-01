package dev.dimension.flare.ui.model

import dev.dimension.flare.data.datasource.microblog.PostEvent
import dev.dimension.flare.model.MicroBlogKey
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.ui.route.DeeplinkRoute
import dev.dimension.flare.ui.route.toUri
import kotlinx.serialization.Serializable

public data class ClickContext(
    val launcher: UriLauncher,
)

public data class ClickPostEvent(
    val accountKey: MicroBlogKey,
    val postEvent: PostEvent,
)

@Serializable
public sealed interface ClickEvent {
    @Serializable
    public data object Noop : ClickEvent

    @Serializable
    public data class Deeplink public constructor(
        val url: String,
    ) : ClickEvent {
        public constructor(route: DeeplinkRoute) : this(route.toUri())
        internal constructor(route: DeeplinkEvent) : this(route.toUri())
    }

    public companion object {
        public fun event(
            accountKey: MicroBlogKey?,
            postEvent: PostEvent,
        ): ClickEvent =
            if (accountKey == null) {
                Noop
            } else {
                Deeplink(
                    DeeplinkEvent(
                        accountKey = accountKey,
                        postEvent = postEvent,
                    ),
                )
            }

        public fun event(
            accountKey: MicroBlogKey?,
            eventCreator: (accountKey: MicroBlogKey) -> PostEvent,
        ): ClickEvent =
            if (accountKey == null) {
                Noop
            } else {
                Deeplink(
                    DeeplinkEvent(
                        accountKey = accountKey,
                        postEvent = eventCreator.invoke(accountKey),
                    ),
                )
            }
    }
}

public fun ClickEvent.postEventOrNull(): ClickPostEvent? =
    when (this) {
        is ClickEvent.Deeplink -> {
            DeeplinkEvent
                .parse(url)
                ?.let { event ->
                    val accountKey = event.accountKey
                    val postEvent = event.postEvent
                    if (accountKey != null && postEvent != null) {
                        ClickPostEvent(
                            accountKey = accountKey,
                            postEvent = postEvent,
                        )
                    } else {
                        null
                    }
                }
        }

        ClickEvent.Noop -> {
            null
        }
    }

public val ClickEvent.onClicked: ClickContext.() -> Unit
    get() {
        when (this) {
            is ClickEvent.Deeplink -> {
                return {
                    launcher.launch(url)
                }
            }

            is ClickEvent.Noop -> {
                return {}
            }
        }
    }

/** Explicit status-only request; aggregation does not admit post or profile mutation events. */
@Serializable
public data class StatusTranslationRequest(
    val accountType: AccountType,
    val statusKey: MicroBlogKey,
    val action: StatusTranslationAction,
)

@Serializable
public enum class StatusTranslationAction { Translate, Retry, ShowOriginal }

public fun ClickEvent.statusTranslationRequests(): List<StatusTranslationRequest> {
    val event = (this as? ClickEvent.Deeplink)?.let { DeeplinkEvent.parse(it.url)?.translationEvent }
    return when (event) {
        is DeeplinkEvent.TranslationEvent.TranslateStatus -> listOf(StatusTranslationRequest(event.accountType, event.statusKey, StatusTranslationAction.Translate))
        is DeeplinkEvent.TranslationEvent.RetryStatus -> listOf(StatusTranslationRequest(event.accountType, event.statusKey, StatusTranslationAction.Retry))
        is DeeplinkEvent.TranslationEvent.ShowOriginalStatus -> listOf(StatusTranslationRequest(event.accountType, event.statusKey, StatusTranslationAction.ShowOriginal))
        is DeeplinkEvent.TranslationEvent.BatchStatus -> event.requests
        else -> emptyList()
    }
}

public fun statusTranslationClickEvent(request: StatusTranslationRequest): ClickEvent =
    ClickEvent.Deeplink(DeeplinkEvent(translationEvent = when (request.action) {
        StatusTranslationAction.Translate -> DeeplinkEvent.TranslationEvent.TranslateStatus(request.accountType, request.statusKey)
        StatusTranslationAction.Retry -> DeeplinkEvent.TranslationEvent.RetryStatus(request.accountType, request.statusKey)
        StatusTranslationAction.ShowOriginal -> DeeplinkEvent.TranslationEvent.ShowOriginalStatus(request.accountType, request.statusKey)
    }))

/** One deeplink avoids losing all but the last event in the presenter's pending-URL slot. */
public fun batchStatusTranslationEvents(events: List<ClickEvent>): ClickEvent? {
    if (events.isEmpty()) return null
    val requests = events.map { it.statusTranslationRequests() }
    if (requests.any { it.isEmpty() }) return null
    val distinct = requests.flatten().distinct()
    return if (distinct.size == 1) statusTranslationClickEvent(distinct.single())
    else ClickEvent.Deeplink(DeeplinkEvent(translationEvent = DeeplinkEvent.TranslationEvent.BatchStatus(distinct)))
}
