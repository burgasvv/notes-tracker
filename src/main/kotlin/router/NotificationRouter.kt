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
import kotlinx.coroutines.launch
import org.burgas.broadcaster.NotificationBroadcaster
import org.burgas.dao.IdentityEntity
import org.burgas.database.DatabaseConnection
import org.burgas.serialization.appJson
import org.burgas.service.NotificationService
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

fun Application.configureNotificationRouter() {

    val notificationService by inject<NotificationService>()
    val broadcaster by inject<NotificationBroadcaster>()

    val notificationAuthorizationInterceptor = createRouteScopedPlugin("notificationAuthorizationInterceptor") {
        on(AuthenticationChecked) { call ->

            val currentIdentity = call.principal<IdentityEntity>() ?: throw SecurityException("Not authenticated")
            val currentIdentityId = currentIdentity.id.value

            when (call.request.path()) {

                "/api/v1/notifications/by-id", "/api/v1/notifications/read" -> {

                    val notificationId = Uuid.parse(
                        call.parameters["notificationId"] ?: throw IllegalArgumentException("notificationId is null")
                    )

                    if(!notificationService.isIdentityOwner(notificationId, currentIdentityId)) {
                        throw SecurityException("Not authorized in notificationAuthorizationInterceptor by notificationId")
                    }
                    return@on
                }

                "/api/v1/notifications/ws/by-identity", "/api/v1/notifications/read-all" -> {

                    val identityId = Uuid.parse(
                        call.parameters["identityId"] ?: throw IllegalArgumentException("identityId is null")
                    )
                    if(currentIdentityId != identityId) {
                        throw SecurityException("Not authorized in notificationAuthorizationInterceptor by identityId")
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

                put("/read") {
                    val notificationId = Uuid.parse(call.parameters["notificationId"]!!)
                    call.respond(HttpStatusCode.OK, notificationService.markAsRead(notificationId))
                }

                put("/read-all") {
                    val identityId = Uuid.parse(call.parameters["identityId"]!!)
                    notificationService.markAllAsRead(identityId)
                    call.respond(HttpStatusCode.OK)
                }

                webSocket("/ws/by-identity") {
                    val identityId = Uuid.parse(call.parameters["identityId"]!!)

                    suspendTransaction(db = DatabaseConnection.postgres, readOnly = true) {
                        (IdentityEntity.findById(identityId)
                            ?: throw IllegalArgumentException("Identity not found in websocket"))
                            .notes
                            .mapNotNull { it.notification }
                            .filter { !it.isRead }
                            .map { it.toResponse() }
                            .forEach {
                                send(Frame.Text(appJson.encodeToString(it)))
                            }
                    }

                    val job = launch {
                        broadcaster.notificationsFor(identityId)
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
