package org.burgas.service.contract

import kotlin.uuid.Uuid

interface DeleteOps {

    suspend fun delete(id: Uuid)
}