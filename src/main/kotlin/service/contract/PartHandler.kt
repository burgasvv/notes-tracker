package org.burgas.service.contract

import io.ktor.http.content.MultiPartData
import org.burgas.dao.Part
import kotlin.uuid.Uuid

interface PartHandler<out T : Part> {

    suspend fun findById(id: Uuid): T

    suspend fun upload(multiPartData: MultiPartData): T

    suspend fun remove(id: Uuid)
}