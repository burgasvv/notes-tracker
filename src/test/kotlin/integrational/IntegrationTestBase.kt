package org.burgas.integrational

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.cookies.*
import io.ktor.client.plugins.websocket.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.config.*
import io.ktor.server.testing.*
import org.burgas.database.*
import org.burgas.dto.AuthData
import org.burgas.dto.IdentityRequest
import org.burgas.dto.IdentityResponse
import org.burgas.redis.RedisKeys
import org.burgas.serialization.appJson
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import kotlin.uuid.Uuid

abstract class IntegrationTestBase {

    protected class TestContext(
        val appBuilder: ApplicationTestBuilder
    ) {
        val identityIds = mutableSetOf<Uuid>()
        val extraImageIds = mutableSetOf<Uuid>()
        val extraFileIds = mutableSetOf<Uuid>()

        fun trackIdentity(id: Uuid) {
            identityIds.add(id)
        }

        fun trackImage(id: Uuid) {
            extraImageIds.add(id)
        }

        fun trackFile(id: Uuid) {
            extraFileIds.add(id)
        }

        fun buildTestClient(): HttpClient = appBuilder.createClient {
            install(HttpCookies)
            install(ContentNegotiation) {
                json(appJson)
            }
            install(WebSockets)
            defaultRequest {
                header(HttpHeaders.Host, "localhost:8000")
                header(HttpHeaders.Origin, "http://localhost:8000")
            }
        }

        suspend fun HttpClient.registerAndLogin(
            authority: Authority = Authority.USER,
            password: String = "TestPass123"
        ): Pair<IdentityResponse, String> {
            val suffix = Uuid.random().toString().take(8)
            val email = "test_$suffix@gmail.com"
            val phone = "+7913${(1000000..9999999).random()}"

            val createRes = post("/api/v1/identities/create") {
                contentType(ContentType.Application.Json)
                setBody(
                    IdentityRequest(
                        id = null,
                        authority = authority,
                        email = email,
                        password = password,
                        phone = phone,
                        status = true,
                        firstname = "Тест",
                        lastname = "Тестов",
                        patronymic = "Тестович"
                    )
                )
            }

            check(createRes.status == HttpStatusCode.OK) {
                "Ошибка создания пользователя (${createRes.status}): ${createRes.bodyAsText()}"
            }

            val created = createRes.body<IdentityResponse>()
            trackIdentity(created.id)

            val loginRes = post("/api/v1/security/login") {
                contentType(ContentType.Application.Json)
                setBody(AuthData(email = email, password = password))
            }

            check(loginRes.status == HttpStatusCode.OK) {
                "Ошибка логина (${loginRes.status}): ${loginRes.bodyAsText()}"
            }

            return created to password
        }
    }

    protected fun runIntegrationTest(block: suspend TestContext.(HttpClient) -> Unit) = testApplication {
        environment {
            config = ApplicationConfig("application.yaml")
        }
        val context = TestContext(this)
        try {
            context.block(context.buildTestClient())
        } finally {
            cleanTestEntities(context)
        }
    }

    private suspend fun cleanTestEntities(context: TestContext) {
        if (context.identityIds.isEmpty() && context.extraImageIds.isEmpty() && context.extraFileIds.isEmpty()) return

        val noteIdsToClean = suspendTransaction(db = DatabaseConnection.postgres) {
            val identityImageIds = IdentityTable
                .select(IdentityTable.imageId)
                .where { IdentityTable.id inList context.identityIds }
                .mapNotNull { it[IdentityTable.imageId]?.value }

            val noteIds = NoteTable
                .select(NoteTable.id)
                .where { NoteTable.identityId inList context.identityIds }
                .map { it[NoteTable.id].value }

            val noteImageIds = if (noteIds.isNotEmpty()) {
                NoteTable
                    .select(NoteTable.imageId)
                    .where { NoteTable.id inList noteIds }
                    .mapNotNull { it[NoteTable.imageId]?.value }
            } else emptyList()

            val noteFileIds = if (noteIds.isNotEmpty()) {
                NoteFileTable
                    .select(NoteFileTable.fileId)
                    .where { NoteFileTable.noteId inList noteIds }
                    .map { it[NoteFileTable.fileId].value }
            } else emptyList()

            val allImageIds = (context.extraImageIds + identityImageIds + noteImageIds).toList()
            val allFileIds = (context.extraFileIds + noteFileIds).toList()

            if (context.identityIds.isNotEmpty()) {
                IdentityTable.deleteWhere { IdentityTable.id inList context.identityIds }
            }
            if (allImageIds.isNotEmpty()) {
                ImageTable.deleteWhere { ImageTable.id inList allImageIds }
            }
            if (allFileIds.isNotEmpty()) {
                FileTable.deleteWhere { FileTable.id inList allFileIds }
            }

            noteIds
        }

        context.identityIds.forEach { id ->
            DatabaseConnection.redis.del(RedisKeys.IDENTITY_KEY.format(id))
        }
        noteIdsToClean.forEach { id ->
            DatabaseConnection.redis.del(RedisKeys.NOTE_KEY.format(id))
        }
    }
}
