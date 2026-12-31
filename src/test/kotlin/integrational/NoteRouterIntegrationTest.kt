package org.burgas.integrational

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.datetime.toKotlinLocalDateTime
import org.burgas.database.Authority
import org.burgas.dto.NoteRequest
import org.burgas.dto.NoteResponse
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class NoteRouterIntegrationTest : IntegrationTestBase() {

    @Test
    fun `note crud and ownership interceptor checks`() = runIntegrationTest {
        val ownerClient = buildTestClient()
        val strangerClient = buildTestClient()
        val adminClient = buildTestClient()

        val (owner, _) = ownerClient.registerAndLogin(Authority.USER)
        val (stranger, _) = strangerClient.registerAndLogin(Authority.USER)
        val (_, _) = adminClient.registerAndLogin(Authority.ADMIN)

        // 1. Создание заметки владельцем
        val noteTime = LocalDateTime.now().plusDays(1).toKotlinLocalDateTime()
        val createRes = ownerClient.post("/api/v1/notes/create") {
            contentType(ContentType.Application.Json)
            setBody(NoteRequest(null, "Первая заметка", "Описание заметки", noteTime, owner.id))
        }
        assertEquals(HttpStatusCode.OK, createRes.status)
        val note = createRes.body<NoteResponse>()

        // 2. Попытка создать заметку от имени другого пользователя -> 403
        val spoofCreateRes = strangerClient.post("/api/v1/notes/create") {
            contentType(ContentType.Application.Json)
            setBody(NoteRequest(null, "Чужая заметка", "Взлом", noteTime, owner.id))
        }
        assertEquals(HttpStatusCode.Forbidden, spoofCreateRes.status)

        // 3. Чужой пользователь не может прочитать или удалить заметку
        assertEquals(HttpStatusCode.Forbidden, strangerClient.get("/api/v1/notes/by-id?noteId=${note.id}").status)
        assertEquals(HttpStatusCode.Forbidden, strangerClient.delete("/api/v1/notes/delete?noteId=${note.id}").status)

        // 4. Обновление заметки владельцем
        val updateRes = ownerClient.put("/api/v1/notes/update") {
            contentType(ContentType.Application.Json)
            setBody(NoteRequest(note.id, "Обновлённый заголовок", "Новое описание", noteTime, owner.id))
        }
        assertEquals(HttpStatusCode.OK, updateRes.status)
        assertEquals("Обновлённый заголовок", updateRes.body<NoteResponse>().title)

        // 5. Админ видит все заметки
        assertEquals(HttpStatusCode.OK, adminClient.get("/api/v1/notes").status)

        // 6. Удаление заметки владельцем
        assertEquals(HttpStatusCode.OK, ownerClient.delete("/api/v1/notes/delete?noteId=${note.id}").status)
    }
}
