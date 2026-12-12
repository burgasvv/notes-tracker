package org.burgas.service.contract

import io.ktor.http.content.MultiPartData
import kotlin.uuid.Uuid

interface ImageHandler {

    suspend fun uploadImage(entityId: Uuid, multiPartData: MultiPartData)

    suspend fun removeImage(entityId: Uuid)
}