package org.burgas.redis

import org.burgas.dao.Dao

interface CacheHandler<in D : Dao> {

    suspend fun handleCache(dao: D)
}