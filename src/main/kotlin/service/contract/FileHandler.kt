package org.burgas.service.contract

import io.ktor.http.content.MultiPartData
import org.burgas.dao.File
import kotlin.uuid.Uuid

interface FileHandler<out T : File> {

    suspend fun findById(id: Uuid): T

    suspend fun upload(multiPartData: MultiPartData): T

    suspend fun remove(id: Uuid)
}