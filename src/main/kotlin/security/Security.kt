package org.burgas.security

import io.ktor.http.*
import io.ktor.http.auth.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.plugins.csrf.*
import io.ktor.server.plugins.doublereceive.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import io.ktor.server.sessions.*
import org.burgas.dao.IdentityEntity
import org.burgas.database.Authority
import org.burgas.database.DatabaseConnection
import org.burgas.dto.AuthToken
import org.burgas.dto.ExceptionResponse
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import kotlin.uuid.Uuid

fun Application.configureSecurity() {

    val config = environment.config

    authentication {
        jwt("jwt-all") {
            authHeader { call -> extractAuthHeader(call) }
            verifier(JwtConfig.verifier)
            validate { credentials -> validateIdentity(credentials) }
            challenge { defaultScheme, realm ->
                call.sessions.clear<AuthToken>()
                call.respond(
                    HttpStatusCode.Unauthorized,
                    "JWT Token unavailable by jwt-all: $realm :: $defaultScheme"
                )
            }
        }

        jwt("jwt-admin") {
            authHeader { call -> extractAuthHeader(call) }
            verifier(JwtConfig.verifier)
            validate { credentials -> validateIdentity(credentials, requireAdmin = true) }
            challenge { defaultScheme, realm ->
                call.sessions.clear<AuthToken>()
                call.respond(
                    HttpStatusCode.Unauthorized,
                    "JWT Token unavailable by jwt-admin: $realm :: $defaultScheme"
                )
            }
        }
    }

    install(DoubleReceive)

    install(StatusPages) {
        exception<IllegalArgumentException> { call, cause ->
            val exceptionResponse = ExceptionResponse(
                code = HttpStatusCode.BadRequest.value,
                status = HttpStatusCode.BadRequest.description,
                message = cause.message ?: "Invalid request parameters"
            )
            call.respond(HttpStatusCode.BadRequest, exceptionResponse)
        }
        exception<SecurityException> { call, cause ->
            call.respond(
                HttpStatusCode.Forbidden,
                ExceptionResponse(HttpStatusCode.Forbidden.value, HttpStatusCode.Forbidden.description, cause.message)
            )
        }
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled exception", cause)
            val exceptionResponse = ExceptionResponse(
                code = HttpStatusCode.InternalServerError.value,
                status = HttpStatusCode.InternalServerError.description,
                message = "Internal server error"
            )
            call.respond(HttpStatusCode.InternalServerError, exceptionResponse)
        }
    }

    install(Sessions) {
        cookie<AuthToken>("AUTH_TOKEN") {
            cookie.path = "/"
            cookie.maxAgeInSeconds = JwtConfig.validity.inWholeSeconds
            cookie.httpOnly = true
            cookie.secure = false
            cookie.extensions["SameSite"] = "Lax"

            val encryptKey = config.property("cookie.auth.encryption").getString().toByteArray()
            val signKey = config.property("cookie.auth.sign").getString().toByteArray()
            transform(SessionTransportTransformerEncrypt(encryptKey, signKey))
        }
    }

    install(CSRF) {
        originMatchesHost()
        allowOrigin("http://localhost:8000")
    }

    install(CORS) {
        allowHost("localhost:8000", schemes = listOf("http"))
        allowHost("localhost:4200", schemes = listOf("http"))
        allowCredentials = true

        allowMethod(HttpMethod.Options)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Patch)
        allowMethod(HttpMethod.Delete)

        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.Accept)
        allowHeader(HttpHeaders.Origin)
    }

}

private fun extractAuthHeader(call: ApplicationCall): HttpAuthHeader? {
    val authToken = call.sessions.get(AuthToken::class) ?: return null
    return parseAuthorizationHeader("Bearer ${authToken.token}")
}

private suspend fun validateIdentity(
    credentials: JWTCredential,
    requireAdmin: Boolean = false
): IdentityEntity? {
    val rawId = credentials["identityId"] ?: return null
    val uuid = runCatching { Uuid.parse(rawId) }.getOrNull() ?: return null

    val identity = suspendTransaction(db = DatabaseConnection.postgres, readOnly = true) {
        IdentityEntity.findById(uuid)
    } ?: return null

    if (!identity.status) return null
    if (requireAdmin && identity.authority != Authority.ADMIN) return null

    return identity
}
