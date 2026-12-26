package org.burgas.service.contract

import io.ktor.http.content.MultiPartData
import org.burgas.dao.Part

interface PartOps<out T : Part> {

    suspend fun upload(multiPartData: MultiPartData): T
}