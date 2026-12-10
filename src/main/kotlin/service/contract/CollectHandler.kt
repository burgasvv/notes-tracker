package org.burgas.service.contract

import org.burgas.dto.Response

interface CollectHandler<out R : Response> {

    suspend fun findAll(): List<R>
}