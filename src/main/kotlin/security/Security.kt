package org.burgas.security

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.doublereceive.DoubleReceive
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import org.burgas.dto.ExceptionResponse

fun Application.configureSecurity() {

    install(DoubleReceive)

    install(StatusPages) {
        exception<Throwable> { call, cause ->
            val exceptionResponse = ExceptionResponse(
                code = HttpStatusCode.BadRequest.value,
                status = HttpStatusCode.BadRequest.description,
                message = cause.message
            )
            call.respond(HttpStatusCode.BadRequest, exceptionResponse)
        }
    }
}