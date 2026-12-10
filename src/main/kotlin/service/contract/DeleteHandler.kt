package org.burgas.service.contract

import kotlin.uuid.Uuid

interface DeleteHandler {

    suspend fun delete(id: Uuid)
}