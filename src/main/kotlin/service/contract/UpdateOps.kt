package org.burgas.service.contract

import org.burgas.dto.Request
import org.burgas.dto.Response

interface UpdateOps<in Req : Request, out Res : Response> {

    suspend fun update(request: Req): Res
}