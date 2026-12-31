package org.burgas.unit

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDateTime
import org.burgas.broadcaster.NotificationBroadcaster
import org.burgas.dto.NoteDependency
import org.burgas.dto.NotificationResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

class NotificationBroadcasterUnitTest {

    private fun sampleNotification(id: Uuid = Uuid.random()): NotificationResponse {
        val now = LocalDateTime(2026, 12, 31, 14, 0)
        return NotificationResponse(
            id = id,
            note = NoteDependency(
                id = Uuid.random(),
                title = "Тестовая заметка",
                description = "Описание",
                createdAt = now,
                time = now,
                image = null,
                files = emptyList()
            ),
            description = "Новое уведомление",
            createdAt = now,
            isRead = false
        )
    }

    @Test
    fun `emit delivers notification only to target identityId`() = runTest {
        val broadcaster = NotificationBroadcaster()
        val targetUserId = Uuid.random()
        val otherUserId = Uuid.random()
        val expected = sampleNotification()

        val targetDeferred = async { broadcaster.notificationsFor(targetUserId).first() }
        val otherDeferred = async {
            withTimeoutOrNull(100.milliseconds) { broadcaster.notificationsFor(otherUserId).first() }
        }

        testScheduler.advanceUntilIdle()
        broadcaster.emit(targetUserId, expected)

        assertEquals(expected, targetDeferred.await())
        assertNull(otherDeferred.await())
    }

    @Test
    fun `emit delivers notification to multiple active sessions of the same user`() = runTest {
        val broadcaster = NotificationBroadcaster()
        val userId = Uuid.random()
        val expected = sampleNotification()

        val session1 = async { broadcaster.notificationsFor(userId).first() }
        val session2 = async { broadcaster.notificationsFor(userId).first() }

        testScheduler.advanceUntilIdle()
        broadcaster.emit(userId, expected)

        assertEquals(expected, session1.await())
        assertEquals(expected, session2.await())
    }

    @Test
    fun `emit does not fail when user has no active subscribers`() = runTest {
        val broadcaster = NotificationBroadcaster()
        broadcaster.emit(Uuid.random(), sampleNotification())
    }
}
