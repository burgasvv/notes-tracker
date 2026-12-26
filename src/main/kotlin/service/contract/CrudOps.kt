package org.burgas.service.contract

import org.burgas.dao.Dao
import org.burgas.dto.Request
import org.burgas.dto.Response

interface CrudOps<E : Dao, Req : Request, Res : Response> : CollectOps<Res>,
    ReadOps<Res>, CreateOps<Req, Res>, UpdateOps<Req, Res>, DeleteOps