package org.burgas.service.contract

import io.ktor.http.content.MultiPartData
import kotlin.uuid.Uuid

interface FileOps {

    suspend fun uploadFile(entityId: Uuid, multiPartData: MultiPartData)

    suspend fun removeFile(entityId: Uuid, fileId: Uuid)
}