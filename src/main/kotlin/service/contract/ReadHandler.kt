package org.burgas.service.contract

import org.burgas.dto.Response
import kotlin.uuid.Uuid

interface ReadHandler<out R : Response> {

    suspend fun findById(id: Uuid): R
}