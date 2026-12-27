package org.burgas.router

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.burgas.broadcaster.NotificationBroadcaster
import org.burgas.dao.IdentityEntity
import org.burgas.serialization.appJson
import org.burgas.service.IdentityService
import org.burgas.service.NotificationService
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

fun Application.configureNotificationRouter() {

    val notificationService by inject<NotificationService>()
    val identityService by inject<IdentityService>()
    val broadcaster by inject<NotificationBroadcaster>()

    val notificationAuthorizationInterceptor = createRouteScopedPlugin("notificationAuthorizationInterceptor") {
        on(AuthenticationChecked) { call ->

            val currentIdentity = call.principal<IdentityEntity>() ?: throw SecurityException("Not authenticated")
            val currentIdentityId = currentIdentity.id.value

            when (call.request.path()) {

                "/api/v1/notifications/by-id", "/api/v1/notifications/delete" -> {

                    val notificationId = Uuid.parse(
                        call.parameters["notificationId"] ?: throw IllegalArgumentException("notificationId is null")
                    )

                    require(notificationService.isIdentityOwner(notificationId, currentIdentityId)) {
                        "Not authorized in notificationAuthorizationInterceptor by notificationId"
                    }
                    return@on
                }

                "/api/v1/notifications/ws/by-identity" -> {

                    val identityId = Uuid.parse(
                        call.parameters["identityId"] ?: throw IllegalArgumentException("identityId is null")
                    )
                    require(currentIdentityId == identityId) {
                        "Not authorized in notificationAuthorizationInterceptor by identityId"
                    }
                    return@on
                }
            }
        }
    }

    routing {
        route("/api/v1/notifications") {

            authenticate("jwt-admin") {

                get {
                    call.respond(HttpStatusCode.OK, notificationService.findAll())
                }
            }

            authenticate("jwt-all") {

                install(notificationAuthorizationInterceptor)

                get("/by-id") {
                    val notificationId = Uuid.parse(call.parameters["notificationId"]!!)
                    call.respond(HttpStatusCode.OK, notificationService.findById(notificationId))
                }

                delete("/delete") {
                    val notificationId = Uuid.parse(call.parameters["notificationId"]!!)
                    notificationService.delete(notificationId)
                    call.respond(HttpStatusCode.OK)
                }

                webSocket("/ws/by-identity") {
                    val identityId = Uuid.parse(call.parameters["identityId"]!!)

                    identityService.findById(identityId).notifications?.forEach {
                        send(Frame.Text(appJson.encodeToString(it)))
                    }

                    val job = launch {
                        broadcaster.notifications
                            .filter { it.note.identity.id == identityId }
                            .collect { notification ->
                                send(Frame.Text(appJson.encodeToString(notification)))
                            }
                    }

                    try {
                        incoming.consumeEach { }
                    } finally {
                        job.cancel()
                    }
                }
            }
        }
    }
}
