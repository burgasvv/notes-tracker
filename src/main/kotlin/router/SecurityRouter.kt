package org.burgas.router

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.sessions.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.burgas.dao.IdentityEntity
import org.burgas.database.DatabaseConnection
import org.burgas.database.IdentityTable
import org.burgas.dto.AuthData
import org.burgas.dto.AuthToken
import org.burgas.security.JwtConfig
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import org.mindrot.jbcrypt.BCrypt

fun Application.configureSecurityRouter() {

    routing {
        route("/api/v1/security") {

            post("/login") {
                val currentSession = call.sessions.get<AuthToken>()
                if (currentSession != null) {
                    call.respond(HttpStatusCode.BadRequest, "You already logged in")
                    return@post
                }

                val authData = call.receive(AuthData::class)

                val identity = suspendTransaction(db = DatabaseConnection.postgres, readOnly = true) {
                    IdentityEntity.find { IdentityTable.email eq authData.email }.singleOrNull()
                }

                val isPasswordValid = if (identity != null && identity.status) {
                    withContext(Dispatchers.Default) {
                        BCrypt.checkpw(authData.password, identity.password)
                    }
                } else {
                    false
                }

                if (identity != null && isPasswordValid) {
                    val newToken = AuthToken(token = JwtConfig.generateToken(identity.id.value))
                    call.sessions.set(newToken, AuthToken::class)
                    call.respond(HttpStatusCode.OK, "You successfully logged in")
                } else {
                    call.respond(HttpStatusCode.Unauthorized, "Invalid email or password")
                }
            }

            authenticate("jwt-all") {

                post("/logout") {
                    call.sessions.clear(AuthToken::class)
                    call.respond(HttpStatusCode.OK, "You successfully logged out")
                }
            }
        }
    }
}
