package org.burgas.broadcaster

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.burgas.dto.NotificationResponse

class NotificationBroadcaster {

    private val _notifications = MutableSharedFlow<NotificationResponse>(extraBufferCapacity = 64)
    val notifications = _notifications.asSharedFlow()

    suspend fun emit(notification: NotificationResponse) {
        _notifications.emit(notification)
    }
}