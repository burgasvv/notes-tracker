package org.burgas.service.contract

import org.burgas.dao.Dao
import kotlin.uuid.Uuid

interface EntityHandler<out E : Dao> {

    suspend fun findEntity(id: Uuid): E
}