package org.burgas.service.contract

import org.burgas.dto.Response

interface CollectOps<out R : Response> {

    suspend fun findAll(): List<R>
}