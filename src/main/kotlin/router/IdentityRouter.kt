package org.burgas.router

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.burgas.dao.IdentityEntity
import org.burgas.database.Authority
import org.burgas.dto.IdentityRequest
import org.burgas.service.IdentityService
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

suspend fun ApplicationCall.receiveUuidParameter(name: String = "identityId"): Uuid? {
    val rawId = parameters[name]
    if (rawId == null) {
        respond(HttpStatusCode.BadRequest, "Missing $name parameter")
        return null
    }

    val targetId = runCatching { Uuid.parse(rawId) }.getOrNull()
    if (targetId == null) {
        respond(HttpStatusCode.BadRequest, "Invalid UUID format")
        return null
    }

    return targetId
}

fun Application.configureIdentityRouter() {

    val identityService by inject<IdentityService>()

    val identityAuthorizationInterceptor = createRouteScopedPlugin("IdentityAuthorizationInterceptor") {
        on(AuthenticationChecked) { call ->

            val currentIdentity = call.principal<IdentityEntity>()
            if (currentIdentity == null) {
                call.respond(HttpStatusCode.Unauthorized, "Not authenticated")
                return@on
            }

            when (call.request.path()) {

                "/api/v1/identities/by-id" -> {

                    val targetId = call.receiveUuidParameter() ?: return@on

                    if (currentIdentity.id.value != targetId && currentIdentity.authority != Authority.ADMIN) {
                        call.respond(HttpStatusCode.Forbidden, "Access denied")
                        return@on
                    }
                }

                "/api/v1/identities/delete", "/api/v1/identities/upload-image", "/api/v1/identities/remove-image" -> {

                    val targetId = call.receiveUuidParameter() ?: return@on

                    if (currentIdentity.id.value != targetId) {
                        call.respond(HttpStatusCode.Forbidden, "Access denied")
                        return@on
                    }
                }

                "/api/v1/identities/update", "/api/v1/identities/change-password" -> {

                    val identityRequest = runCatching { call.receive<IdentityRequest>() }.onFailure {
                        if (it is CancellationException) {
                            currentCoroutineContext().ensureActive()
                        }
                    }.getOrNull()

                    if (identityRequest == null) {
                        call.respond(HttpStatusCode.BadRequest, "Invalid request body")
                        return@on
                    }

                    val targetId = identityRequest.id
                    if (targetId == null) {
                        call.respond(HttpStatusCode.BadRequest, "Missing identity id in request")
                        return@on
                    }

                    if (currentIdentity.id.value != targetId) {
                        call.respond(HttpStatusCode.Forbidden, "Access denied")
                        return@on
                    }
                }
            }
        }
    }

    routing {
        route("/api/v1/identities") {

            post("/create") {
                val identityRequest = call.receive<IdentityRequest>()
                val identityResponse = identityService.create(identityRequest)
                call.respond(HttpStatusCode.OK, identityResponse)
            }

            authenticate("jwt-admin") {

                get {
                    call.respond(HttpStatusCode.OK, identityService.findAll())
                }

                put("/change-status") {
                    val identityRequest = call.receive<IdentityRequest>()
                    identityService.changeStatus(identityRequest)
                    call.respond(HttpStatusCode.OK)
                }
            }

            authenticate("jwt-all") {

                install(identityAuthorizationInterceptor)

                put("/update") {
                    val identityRequest = call.receive<IdentityRequest>()
                    val identityResponse = identityService.update(identityRequest)
                    call.respond(HttpStatusCode.OK, identityResponse)
                }

                get("/by-id") {
                    val identityId = Uuid.parse(call.parameters["identityId"]!!)
                    call.respond(HttpStatusCode.OK, identityService.findById(identityId))
                }

                delete("/delete") {
                    val identityId = Uuid.parse(call.parameters["identityId"]!!)
                    identityService.delete(identityId)
                    call.respond(HttpStatusCode.OK)
                }

                put("/change-password") {
                    val identityRequest = call.receive<IdentityRequest>()
                    identityService.changePassword(identityRequest)
                    call.respond(HttpStatusCode.OK)
                }

                post("/upload-image") {
                    val identityId = Uuid.parse(call.parameters["identityId"]!!)
                    identityService.uploadImage(identityId, call.receiveMultipart(Long.MAX_VALUE))
                    call.respond(HttpStatusCode.OK)
                }

                delete("/remove-image") {
                    val identityId = Uuid.parse(call.parameters["identityId"]!!)
                    identityService.removeImage(identityId)
                    call.respond(HttpStatusCode.OK)
                }
            }
        }
    }
}
