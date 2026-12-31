package org.burgas.integrational

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import org.burgas.database.Authority
import org.burgas.dto.AuthData
import org.burgas.dto.IdentityRequest
import org.burgas.dto.IdentityResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class SecurityRouterIntegrationTest : IntegrationTestBase() {

    @Test
    fun `login, reject duplicate login, and logout invalidates session`() = runIntegrationTest { client ->
        val suffix = Uuid.random().toString().take(8)
        val email = "sec_$suffix@gmail.com"
        val password = "Password123"

        val createRes = client.post("/api/v1/identities/create") {
            contentType(ContentType.Application.Json)
            setBody(
                IdentityRequest(
                    null, Authority.USER, email, password,
                    "+7915${(1000000..9999999).random()}", true,
                    "Алексей", "Смирнов", "Олегович"
                )
            )
        }
        assertEquals(HttpStatusCode.OK, createRes.status)
        val identity = createRes.body<IdentityResponse>()
        trackIdentity(identity.id)

        // 1. Успешный вход
        val loginRes = client.post("/api/v1/security/login") {
            contentType(ContentType.Application.Json)
            setBody(AuthData(email, password))
        }
        assertEquals(HttpStatusCode.OK, loginRes.status)

        // 2. Повторный логин уже авторизованного пользователя должен отклоняться
        val duplicateLoginRes = client.post("/api/v1/security/login") {
            contentType(ContentType.Application.Json)
            setBody(AuthData(email, password))
        }
        assertEquals(HttpStatusCode.BadRequest, duplicateLoginRes.status)

        // 3. Выход из системы
        val logoutRes = client.post("/api/v1/security/logout")
        assertEquals(HttpStatusCode.OK, logoutRes.status)

        // 4. Запрос после logout отклоняется jwt-all challenge со статусом 403 Forbidden
        val afterLogoutRes = client.get("/api/v1/identities/by-id?identityId=${identity.id}")
        assertEquals(HttpStatusCode.Forbidden, afterLogoutRes.status)
    }
}
