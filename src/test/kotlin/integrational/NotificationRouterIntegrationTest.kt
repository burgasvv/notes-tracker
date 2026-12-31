package org.burgas.integrational

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.datetime.toKotlinLocalDateTime
import org.burgas.database.Authority
import org.burgas.dto.NoteRequest
import org.burgas.dto.NoteResponse
import org.burgas.dto.NotificationRequest
import org.burgas.dto.NotificationResponse
import org.burgas.service.NotificationService
import org.koin.java.KoinJavaComponent.get
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationRouterIntegrationTest : IntegrationTestBase() {

    @Test
    fun `notification endpoints - admin list, by-id, read, read-all and ownership checks`() = runIntegrationTest {
        val adminClient = buildTestClient()
        val userClient = buildTestClient()
        val strangerClient = buildTestClient()

        val (_, _) = adminClient.registerAndLogin(Authority.ADMIN)
        val (user, _) = userClient.registerAndLogin(Authority.USER)
        val (_, _) = strangerClient.registerAndLogin(Authority.USER)

        val dueTime = LocalDateTime.now().plusHours(1).toKotlinLocalDateTime()
        val note1 = userClient.post("/api/v1/notes/create") {
            contentType(ContentType.Application.Json)
            setBody(NoteRequest(null, "Заметка 1", "Текст 1", dueTime, user.id))
        }.body<NoteResponse>()

        val note2 = userClient.post("/api/v1/notes/create") {
            contentType(ContentType.Application.Json)
            setBody(NoteRequest(null, "Заметка 2", "Текст 2", dueTime, user.id))
        }.body<NoteResponse>()

        val notificationService = get<NotificationService>(NotificationService::class.java)
        val notification1 = notificationService.create(
            NotificationRequest(id = null, noteId = note1.id, description = "Оповещение 1", isRead = false)
        )
        val notification2 = notificationService.create(
            NotificationRequest(id = null, noteId = note2.id, description = "Оповещение 2", isRead = false)
        )

        assertFalse(notification1.isRead)
        assertFalse(notification2.isRead)

        // 1. Получение уведомления по ID владельцем -> 200 OK
        val byIdRes = userClient.get("/api/v1/notifications/by-id?notificationId=${notification1.id}")
        assertEquals(HttpStatusCode.OK, byIdRes.status)
        assertEquals(notification1.id, byIdRes.body<NotificationResponse>().id)

        // 2. Чужой пользователь не может читать или помечать чужие уведомления -> 403 Forbidden
        assertEquals(
            HttpStatusCode.Forbidden,
            strangerClient.get("/api/v1/notifications/by-id?notificationId=${notification1.id}").status
        )
        assertEquals(
            HttpStatusCode.Forbidden,
            strangerClient.put("/api/v1/notifications/read?notificationId=${notification1.id}").status
        )
        assertEquals(
            HttpStatusCode.Forbidden,
            strangerClient.put("/api/v1/notifications/read-all?identityId=${user.id}").status
        )

        // 3. Пометка одного уведомления как прочитанного (PUT /read)
        val singleReadRes = userClient.put("/api/v1/notifications/read?notificationId=${notification1.id}")
        assertEquals(HttpStatusCode.OK, singleReadRes.status)
        assertTrue(singleReadRes.body<NotificationResponse>().isRead)

        val secondCheck = userClient.get("/api/v1/notifications/by-id?notificationId=${notification2.id}")
            .body<NotificationResponse>()
        assertFalse(secondCheck.isRead)

        // 4. Пометка всех уведомлений пользователя как прочитанных (PUT /read-all)
        val readAllRes = userClient.put("/api/v1/notifications/read-all?identityId=${user.id}")
        assertEquals(HttpStatusCode.OK, readAllRes.status)

        val secondAfterReadAll = userClient.get("/api/v1/notifications/by-id?notificationId=${notification2.id}")
            .body<NotificationResponse>()
        assertTrue(secondAfterReadAll.isRead)

        // 5. Админский эндпоинт получения всех уведомлений (jwt-admin)
        assertEquals(HttpStatusCode.OK, adminClient.get("/api/v1/notifications").status)
        assertEquals(HttpStatusCode.Unauthorized, userClient.get("/api/v1/notifications").status)
    }
}
