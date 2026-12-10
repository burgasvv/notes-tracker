package org.burgas.service.contract

import org.burgas.dao.Dao
import org.burgas.dto.Response
import kotlin.uuid.Uuid

interface FindHandler<out E : Dao, out R : Response> {

    suspend fun findEntity(id: Uuid): E

    suspend fun findById(id: Uuid): R
}