package org.burgas.router

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.burgas.service.FileService
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

fun Application.configureFileRouter() {

    val fileService by inject<FileService>()

    routing {
        route("/api/v1/files") {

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