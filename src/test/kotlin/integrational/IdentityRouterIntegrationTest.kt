package org.burgas.integrational

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import org.burgas.database.Authority
import org.burgas.dto.AuthData
import org.burgas.dto.IdentityRequest
import org.burgas.dto.IdentityResponse
import kotlin.test.Test
import kotlin.test.assertEquals

class IdentityRouterIntegrationTest : IntegrationTestBase() {

    @Test
    fun `identity crud, password change, admin endpoints and ownership isolation`() = runIntegrationTest {
        val adminClient = buildTestClient()
        val userClient = buildTestClient()

        val (admin, _) = adminClient.registerAndLogin(Authority.ADMIN)
        val (user, _) = userClient.registerAndLogin(Authority.USER)

        // 1. Обычный пользователь не может читать чужой профиль -> 400 Bad Request
        assertEquals(HttpStatusCode.BadRequest, userClient.get("/api/v1/identities/by-id?identityId=${admin.id}").status)

        // 2. Обновление своего телефона
        val newPhone = "+7916${(1000000..9999999).random()}"
        val updateRes = userClient.put("/api/v1/identities/update") {
            contentType(ContentType.Application.Json)
            setBody(
                IdentityRequest(
                    id = user.id, authority = null, email = null, password = null,
                    phone = newPhone, status = null, firstname = null, lastname = null, patronymic = null
                )
            )
        }
        assertEquals(HttpStatusCode.OK, updateRes.status, "Update failed: ${updateRes.bodyAsText()}")
        assertEquals(newPhone, updateRes.body<IdentityResponse>().phone)

        // 3. Смена пароля и проверка входа с новым паролем
        val newPassword = "NewStrongPassword999"
        val changePassRes = userClient.put("/api/v1/identities/change-password") {
            contentType(ContentType.Application.Json)
            setBody(
                IdentityRequest(
                    id = user.id, authority = null, email = null, password = newPassword,
                    phone = null, status = null, firstname = null, lastname = null, patronymic = null
                )
            )
        }
        assertEquals(HttpStatusCode.OK, changePassRes.status, "Change password failed: ${changePassRes.bodyAsText()}")

        userClient.post("/api/v1/security/logout")
        val reloginRes = userClient.post("/api/v1/security/login") {
            contentType(ContentType.Application.Json)
            setBody(AuthData(user.email, newPassword))
        }
        assertEquals(HttpStatusCode.OK, reloginRes.status)

        // 4. Проверка админского эндпоинта
        assertEquals(HttpStatusCode.OK, adminClient.get("/api/v1/identities").status)
        assertEquals(HttpStatusCode.Unauthorized, userClient.get("/api/v1/identities").status)

        // Заново логиним userClient после очистки cookie при jwt-admin challenge
        userClient.post("/api/v1/security/login") {
            contentType(ContentType.Application.Json)
            setBody(AuthData(user.email, newPassword))
        }

        // 5. Админ блокирует пользователя (status = false)
        val statusRes = adminClient.put("/api/v1/identities/change-status") {
            contentType(ContentType.Application.Json)
            setBody(
                IdentityRequest(
                    id = user.id, authority = null, email = null, password = null,
                    phone = null, status = false, firstname = null, lastname = null, patronymic = null
                )
            )
        }
        assertEquals(HttpStatusCode.OK, statusRes.status, "Change status failed: ${statusRes.bodyAsText()}")

        // Заблокированный пользователь получает 403 Forbidden
        assertEquals(HttpStatusCode.Forbidden, userClient.get("/api/v1/identities/by-id?identityId=${user.id}").status)
    }
}
