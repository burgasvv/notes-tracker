package org.burgas.unit

import com.auth0.jwt.exceptions.JWTVerificationException
import kotlinx.datetime.LocalDateTime
import org.burgas.database.Authority
import org.burgas.dto.IdentityRequest
import org.burgas.dto.NoteDependency
import org.burgas.dto.NotificationResponse
import org.burgas.security.JwtConfig
import org.burgas.serialization.appJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class JwtAndSerializationUnitTest {

    @Test
    fun `generateToken embeds valid identityId claim and verifies successfully`() {
        val identityId = Uuid.random()
        val token = JwtConfig.generateToken(identityId)

        val decoded = JwtConfig.verifier.verify(token)
        assertEquals(identityId.toString(), decoded.getClaim("identityId").asString())
    }

    @Test
    fun `verifier rejects tampered jwt token`() {
        val token = JwtConfig.generateToken(Uuid.random())
        val tamperedToken = token.dropLast(4) + "abcd"

        assertFailsWith<JWTVerificationException> {
            JwtConfig.verifier.verify(tamperedToken)
        }
    }

    @Test
    fun `appJson serializes and deserializes NotificationResponse with isRead field`() {
        val now = LocalDateTime(2026, 12, 31, 15, 30)
        val original = NotificationResponse(
            id = Uuid.random(),
            note = NoteDependency(
                id = Uuid.random(),
                title = "Купить билеты",
                description = "На поезд",
                createdAt = now,
                time = now,
                image = null,
                files = emptyList()
            ),
            description = "Напоминание о заметке",
            createdAt = now,
            isRead = true
        )

        val jsonString = appJson.encodeToString(original)
        assertTrue(jsonString.contains("\"isRead\": true"))

        val decoded = appJson.decodeFromString<NotificationResponse>(jsonString)
        assertEquals(original, decoded)
        assertTrue(decoded.isRead)
    }

    @Test
    fun `appJson ignores unknown fields and supports partial IdentityRequest`() {
        val id = Uuid.random()
        val rawJson = """{"id":"$id","authority":"USER","phone":"+79131234567","unknownField":"ignored"}"""

        val request = appJson.decodeFromString<IdentityRequest>(rawJson)
        assertEquals(id, request.id)
        assertEquals(Authority.USER, request.authority)
        assertEquals("+79131234567", request.phone)
        assertFalse(request.status ?: false)
    }
}
