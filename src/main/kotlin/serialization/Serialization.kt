package org.burgas.serialization

import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import kotlinx.serialization.json.Json

val appJson = Json {
    allowComments = true
    allowSpecialFloatingPointValues = true
    allowStructuredMapKeys = true
    allowTrailingComma = true
    coerceInputValues = true
    decodeEnumsCaseInsensitive = true
    encodeDefaults = true
    explicitNulls = false
    prettyPrint = true
    useArrayPolymorphism = true
    useAlternativeNames = true
    ignoreUnknownKeys = true
}

fun Application.configureSerialization() {
    install(ContentNegotiation) { json(appJson) }
}