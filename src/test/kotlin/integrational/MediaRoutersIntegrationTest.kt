package org.burgas.integrational

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.http.*
import kotlinx.datetime.toKotlinLocalDateTime
import org.burgas.database.Authority
import org.burgas.dto.IdentityResponse
import org.burgas.dto.NoteRequest
import org.burgas.dto.NoteResponse
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MediaRoutersIntegrationTest : IntegrationTestBase() {

    @Test
    fun `image and file upload, retrieval by-id, ownership check and removal`() = runIntegrationTest {
        val ownerClient = buildTestClient()
        val strangerClient = buildTestClient()

        val (owner, _) = ownerClient.registerAndLogin(Authority.USER)
        val (_, _) = strangerClient.registerAndLogin(Authority.USER)

        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val docBytes = "Содержимое тестового документа".toByteArray()

        // 1. Загрузка аватара профиля пользователя
        val uploadAvatarRes = ownerClient.post("/api/v1/identities/upload-image?identityId=${owner.id}") {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("image", pngBytes, Headers.build {
                            append(HttpHeaders.ContentType, ContentType.Image.PNG.toString())
                            append(HttpHeaders.ContentDisposition, "filename=\"avatar.png\"")
                        })
                    }
                )
            )
        }
        assertEquals(HttpStatusCode.OK, uploadAvatarRes.status)

        val updatedOwner = ownerClient.get("/api/v1/identities/by-id?identityId=${owner.id}").body<IdentityResponse>()
        val avatarId = updatedOwner.image?.id
        assertNotNull(avatarId)
        trackImage(avatarId)

        // 2. Проверка доступа к аватару через /by-id
        val getAvatarRes = ownerClient.get("/api/v1/images/by-id?imageId=$avatarId")
        assertEquals(HttpStatusCode.OK, getAvatarRes.status)
        assertContentEquals(pngBytes, getAvatarRes.body<ByteArray>())

        assertEquals(HttpStatusCode.Forbidden, strangerClient.get("/api/v1/images/by-id?imageId=$avatarId").status)

        // 3. Создаём заметку и прикрепляем к ней файл
        val note = ownerClient.post("/api/v1/notes/create") {
            contentType(ContentType.Application.Json)
            setBody(
                NoteRequest(
                    null, "Заметка с файлом", "Тест медиа",
                    LocalDateTime.now().plusHours(2).toKotlinLocalDateTime(), owner.id
                )
            )
        }.body<NoteResponse>()

        val uploadFileRes = ownerClient.post("/api/v1/notes/upload-file?noteId=${note.id}") {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("file", docBytes, Headers.build {
                            append(HttpHeaders.ContentType, ContentType.Text.Plain.toString())
                            append(HttpHeaders.ContentDisposition, "filename=\"document.txt\"")
                        })
                    }
                )
            )
        }
        assertEquals(HttpStatusCode.OK, uploadFileRes.status)

        val updatedNote = ownerClient.get("/api/v1/notes/by-id?noteId=${note.id}").body<NoteResponse>()
        val fileId = updatedNote.files?.firstOrNull()?.id
        assertNotNull(fileId)
        trackFile(fileId)

        // 4. Получение файла владельцем через /by-id и запрет для чужого
        val getFileRes = ownerClient.get("/api/v1/files/by-id?fileId=$fileId")
        assertEquals(HttpStatusCode.OK, getFileRes.status)
        assertContentEquals(docBytes, getFileRes.body<ByteArray>())

        assertEquals(HttpStatusCode.Forbidden, strangerClient.get("/api/v1/files/by-id?fileId=$fileId").status)

        // 5. Удаление аватара и файла
        assertEquals(HttpStatusCode.OK, ownerClient.delete("/api/v1/identities/remove-image?identityId=${owner.id}").status)
        assertEquals(
            HttpStatusCode.OK,
            ownerClient.delete("/api/v1/notes/remove-file?noteId=${note.id}&fileId=$fileId").status
        )

        val cleanedOwner = ownerClient.get("/api/v1/identities/by-id?identityId=${owner.id}").body<IdentityResponse>()
        assertNull(cleanedOwner.image)
    }
}
