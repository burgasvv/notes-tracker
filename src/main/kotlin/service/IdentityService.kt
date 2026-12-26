package org.burgas.service

import io.ktor.http.content.*
import org.burgas.dao.IdentityEntity
import org.burgas.database.DatabaseConnection
import org.burgas.dto.IdentityRequest
import org.burgas.dto.IdentityResponse
import org.burgas.redis.CacheHandler
import org.burgas.redis.RedisKeys
import org.burgas.serialization.appJson
import org.burgas.service.contract.*
import org.jetbrains.exposed.v1.dao.load
import org.jetbrains.exposed.v1.dao.with
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import org.mindrot.jbcrypt.BCrypt
import java.sql.Connection
import kotlin.uuid.Uuid

class IdentityService(
    private val imageService: ImageService
) : CacheHandler<IdentityResponse>, CrudOps<IdentityEntity, IdentityRequest, IdentityResponse>, ImageOps {

    private val redis = DatabaseConnection.redis

    override suspend fun handleCache(response: IdentityResponse) {
        val identityKey = RedisKeys.IDENTITY_KEY.format(response.id)
        redis.del(identityKey)
        response.notes?.forEach {
            val noteKey = RedisKeys.NOTE_KEY.format(it.id)
            redis.del(noteKey)
        }
    }

    override suspend fun findAll(): List<IdentityResponse> = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        IdentityEntity.all().with(IdentityEntity::image, IdentityEntity::notes).map { it.toResponse() }
    }

    override suspend fun findEntity(id: Uuid): IdentityEntity = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        IdentityEntity[id].load(IdentityEntity::image, IdentityEntity::notes)
    }

    override suspend fun findById(id: Uuid): IdentityResponse {
        val identityKey = RedisKeys.IDENTITY_KEY.format(id)
        if (redis.exists(identityKey)) {
            return appJson.decodeFromString<IdentityResponse>(redis[identityKey])
        }
        val identityResponse = suspendTransaction(
            db = DatabaseConnection.postgres, readOnly = true
        ) {
            IdentityEntity[id].load(IdentityEntity::image, IdentityEntity::notes).toResponse()
        }
        redis.set(identityKey, appJson.encodeToString(identityResponse))
        return identityResponse
    }

    override suspend fun create(request: IdentityRequest): IdentityResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        IdentityEntity.new { this.create(request) }
            .load(IdentityEntity::image, IdentityEntity::notes)
            .toResponse()
    }

    override suspend fun update(request: IdentityRequest): IdentityResponse {
        val identityResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = IdentityEntity.findByIdAndUpdate(request.id!!) { it.update(request) }!!
                .load(IdentityEntity::image, IdentityEntity::notes)
            entity.toResponse()
        }
        handleCache(identityResponse)
        return identityResponse
    }

    override suspend fun delete(id: Uuid) {
        val identityResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = findEntity(id)
            val response = entity.toResponse()
            entity.image?.delete()
            entity.delete()
            response
        }
        handleCache(identityResponse)
    }

    suspend fun changePassword(identityRequest: IdentityRequest) {
        val identityResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = IdentityEntity[identityRequest.id!!].load(IdentityEntity::notes)
            require(!BCrypt.checkpw(identityRequest.password!!, entity.password)) { "Passwords are matched" }
            entity.apply { this.password = BCrypt.hashpw(identityRequest.password, BCrypt.gensalt()) }
            entity.toResponse()
        }
        handleCache(identityResponse)
    }

    suspend fun changeStatus(identityRequest: IdentityRequest) {
        val identityResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = IdentityEntity[identityRequest.id!!].load(IdentityEntity::notes)
            require(entity.status != identityRequest.status!!) { "Statuses are matched" }
            entity.apply { this.status = identityRequest.status }
            entity.toResponse()
        }
        handleCache(identityResponse)
    }

    override suspend fun uploadImage(entityId: Uuid, multiPartData: MultiPartData) {
        val identityResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = IdentityEntity[entityId].load(IdentityEntity::image, IdentityEntity::notes)
            require(entity.image == null) { "Identity image already exists" }
            entity.apply { this.image = imageService.upload(multiPartData) }
            entity.toResponse()
        }
        handleCache(identityResponse)
    }

    override suspend fun removeImage(entityId: Uuid) {
        val identityResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = IdentityEntity[entityId].load(IdentityEntity::image, IdentityEntity::notes)
            val oldImage = entity.image
            entity.image = null
            oldImage?.delete()
            entity.toResponse()
        }
        handleCache(identityResponse)
    }
}
