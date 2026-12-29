package org.burgas.broadcaster

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import org.burgas.dto.NotificationResponse
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

class NotificationBroadcaster {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val userFlows = ConcurrentHashMap<Uuid, MutableSharedFlow<NotificationResponse>>()

    fun notificationsFor(identityId: Uuid): SharedFlow<NotificationResponse> {
        val flow = userFlows.computeIfAbsent(identityId) {
            MutableSharedFlow<NotificationResponse>(extraBufferCapacity = 64).also { createdFlow ->
                createdFlow.subscriptionCount
                    .dropWhile { it == 0 }
                    .filter { it == 0 }
                    .take(1)
                    .onEach { userFlows.remove(identityId, createdFlow) }
                    .launchIn(scope)
            }
        }
        return flow.asSharedFlow()
    }

    suspend fun emit(identityId: Uuid, notification: NotificationResponse) {
        userFlows[identityId]?.emit(notification)
    }
}
