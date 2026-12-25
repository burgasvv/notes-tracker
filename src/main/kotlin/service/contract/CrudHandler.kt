package org.burgas.service.contract

import org.burgas.dao.Dao
import org.burgas.dto.Request
import org.burgas.dto.Response

interface CrudHandler<E : Dao, Req : Request, Res : Response> : CollectHandler<Res>,
    EntityHandler<E>, ReadHandler<Res>, CreateHandler<Req, Res>, UpdateHandler<Req, Res>, DeleteHandler