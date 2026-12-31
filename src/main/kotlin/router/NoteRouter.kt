package org.burgas.router

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.burgas.dao.IdentityEntity
import org.burgas.dto.NoteRequest
import org.burgas.kafka.KafkaConfig
import org.burgas.kafka.KafkaTopics
import org.burgas.serialization.appJson
import org.burgas.service.NoteService
import org.koin.ktor.ext.inject
import kotlin.uuid.Uuid

fun Application.configureNoteRouter() {

    val noteService by inject<NoteService>()
    val kafkaProducer = KafkaProducer<String, String>(KafkaConfig.producerProperties())

    val noteAuthorizationInterceptor = createRouteScopedPlugin("NoteAuthorizationInterceptor") {
        on(AuthenticationChecked) { call ->

            val currentIdentity = call.principal<IdentityEntity>() ?: throw SecurityException("Not authenticated")
            val currentIdentityId = currentIdentity.id.value

            when (call.request.path()) {

                "/api/v1/notes/by-id", "/api/v1/notes/delete",
                "/api/v1/notes/upload-image", "/api/v1/notes/remove-image",
                "/api/v1/notes/upload-file", "/api/v1/notes/remove-file" -> {

                    val noteId =
                        Uuid.parse(call.parameters["noteId"] ?: throw IllegalArgumentException("noteId is null"))

                    if(!noteService.isIdentityOwner(noteId, currentIdentityId)) {
                        throw SecurityException("Not authorized in noteAuthorizationInterceptor by noteId parameter")
                    }
                    return@on
                }

                "/api/v1/notes/create" -> {

                    val noteRequest = call.receive<NoteRequest>()
                    val identityId = noteRequest.identityId
                        ?: throw IllegalArgumentException("NoteRequest identityId is null")

                    if(currentIdentityId != identityId) {
                        throw SecurityException("Not authorized in noteAuthorizationInterceptor by create NoteRequest")
                    }
                    return@on
                }

                "/api/v1/notes/update" -> {

                    val noteRequest = call.receive<NoteRequest>()
                    val noteId = noteRequest.id ?: throw IllegalArgumentException("NoteRequest id is null")

                    if(!noteService.isIdentityOwner(noteId, currentIdentityId)) {
                        throw SecurityException("Not authorized in noteAuthorizationInterceptor by update NoteRequest")
                    }
                    return@on
                }
            }
        }
    }

    routing {
        route("/api/v1/notes") {

            authenticate("jwt-admin") {

                get {
                    call.respond(HttpStatusCode.OK, noteService.findAll())
                }
            }

            authenticate("jwt-all") {

                install(noteAuthorizationInterceptor)

                get("/by-id") {
                    val noteId = Uuid.parse(call.parameters["noteId"]!!)
                    call.respond(HttpStatusCode.OK, noteService.findById(noteId))
                }

                post("/create") {
                    val noteRequest = call.receive(NoteRequest::class)
                    val noteResponse = noteService.create(noteRequest)
                    val producerRecord = ProducerRecord(
                        KafkaTopics.noteTopic.name(), "create-note", appJson.encodeToString(noteResponse)
                    )
                    kafkaProducer.send(producerRecord)
                    call.respond(HttpStatusCode.OK, noteResponse)
                }

                put("/update") {
                    val noteRequest = call.receive(NoteRequest::class)
                    val noteResponse = noteService.update(noteRequest)
                    call.respond(HttpStatusCode.OK, noteResponse)
                }

                delete("/delete") {
                    val noteId = Uuid.parse(call.parameters["noteId"]!!)
                    noteService.delete(noteId)
                    call.respond(HttpStatusCode.OK)
                }

                post("/upload-image") {
                    val noteId = Uuid.parse(call.parameters["noteId"]!!)
                    noteService.uploadImage(noteId, call.receiveMultipart(Long.MAX_VALUE))
                    call.respond(HttpStatusCode.OK)
                }

                delete("/remove-image") {
                    val noteId = Uuid.parse(call.parameters["noteId"]!!)
                    noteService.removeImage(noteId)
                    call.respond(HttpStatusCode.OK)
                }

                post("/upload-file") {
                    val noteId = Uuid.parse(call.parameters["noteId"]!!)
                    noteService.uploadFile(noteId, call.receiveMultipart(Long.MAX_VALUE))
                    call.respond(HttpStatusCode.OK)
                }

                delete("/remove-file") {
                    val noteId = Uuid.parse(call.parameters["noteId"]!!)
                    val fileId = Uuid.parse(call.parameters["fileId"]!!)
                    noteService.removeFile(noteId, fileId)
                    call.respond(HttpStatusCode.OK)
                }
            }
        }
    }
}