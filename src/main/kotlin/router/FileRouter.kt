package org.burgas.router

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.path
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.burgas.dao.IdentityEntity
import org.burgas.service.FileService
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

fun Application.configureFileRouter() {

    val fileService by inject<FileService>()

    val fileAuthorizationInterceptor = createRouteScopedPlugin("fileAuthorizationInterceptor") {
        on(AuthenticationChecked) { call ->

            val currentIdentity = call.principal<IdentityEntity>() ?: throw SecurityException("Not authenticated")
            val currentIdentityId = currentIdentity.id.value

            when (call.request.path()) {

                "/api/v1/files/by-id" -> {

                    val fileId = Uuid.parse(
                        call.parameters["fileId"] ?: throw IllegalArgumentException("fileId is null")
                    )

                    if (!fileService.isIdentityOwner(fileId, currentIdentityId)) {
                        throw SecurityException("Not authorized in fileAuthorizationInterceptor by fileId")
                    }
                    return@on
                }
            }
        }
    }

    routing {
        route("/api/v1/files") {

            authenticate("jwt-all") {

                install(fileAuthorizationInterceptor)

                get("/by-id") {
                    val fileId = Uuid.parse(call.parameters["fileId"]!!)
                    val fileEntity = fileService.findEntity(fileId)
                    call.respondBytes(
                        ContentType.parse(fileEntity.contentType),
                        HttpStatusCode.OK
                    ) { fileEntity.data.bytes }
                }
            }
        }
    }
}