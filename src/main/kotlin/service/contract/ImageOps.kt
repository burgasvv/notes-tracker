package org.burgas.service.contract

import io.ktor.http.content.MultiPartData
import kotlin.uuid.Uuid

interface ImageOps {

    suspend fun uploadImage(entityId: Uuid, multiPartData: MultiPartData)

    suspend fun removeImage(entityId: Uuid)
}