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
import org.burgas.service.ImageService
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

fun Application.configureImageRouter() {

    val imageService by inject<ImageService>()

    val imageAuthorizationInterceptor = createRouteScopedPlugin("imageAuthorizationInterceptor") {
        on(AuthenticationChecked) { call ->

            val currentIdentity = call.principal<IdentityEntity>() ?: throw SecurityException("Not authenticated")
            val currentIdentityId = currentIdentity.id.value

            when (call.request.path()) {

                "/api/v1/images/by-id" -> {

                    val imageId = Uuid.parse(
                        call.parameters["imageId"] ?: throw IllegalArgumentException("imageId is null")
                    )

                    if (!imageService.isIdentityOwner(imageId, currentIdentityId)) {
                        throw SecurityException("Not authorized in imageAuthorizationInterceptor by imageId")
                    }
                    return@on
                }
            }
        }
    }

    routing {
        route("/api/v1/images") {

            authenticate("jwt-all") {

                install(imageAuthorizationInterceptor)

                get("/by-id") {
                    val imageId = Uuid.parse(call.parameters["imageId"]!!)
                    val imageEntity = imageService.findEntity(imageId)
                    call.respondBytes(
                        ContentType.parse(imageEntity.contentType),
                        HttpStatusCode.OK
                    ) { imageEntity.data.bytes }
                }
            }
        }
    }
}