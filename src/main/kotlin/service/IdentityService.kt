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

class IdentityService : CacheHandler<IdentityEntity>, CollectHandler<IdentityResponse>,
    FindHandler<IdentityEntity, IdentityResponse>, CreateHandler<IdentityRequest, IdentityResponse>,
    UpdateHandler<IdentityRequest, IdentityResponse>, DeleteHandler, ImageHandler {

    private val redis = DatabaseConnection.redis
    private val imageService: ImageService

    constructor(imageService: ImageService) {
        this.imageService = imageService
    }

    override suspend fun handleCache(dao: IdentityEntity) {
        val identityKey = RedisKeys.IDENTITY_KEY.format(dao.id.value)
        redis.del(identityKey)
        dao.notes.forEach {
            val noteKey = RedisKeys.NOTE_KEY.format(it.id.value)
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

    override suspend fun findById(id: Uuid): IdentityResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityKey = RedisKeys.IDENTITY_KEY.format(id)
        if (redis.exists(identityKey)) {
            appJson.decodeFromString<IdentityResponse>(redis[identityKey])
        } else {
            val identityResponse = findEntity(id).toResponse()
            redis.set(identityKey, appJson.encodeToString(identityResponse))
            identityResponse
        }
    }

    override suspend fun create(request: IdentityRequest): IdentityResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityEntity = IdentityEntity.new { this.create(request) }
            .load(IdentityEntity::image, IdentityEntity::notes)
        handleCache(identityEntity)
        handleIdentity(identityEntity)
    }

    override suspend fun update(request: IdentityRequest): IdentityResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityEntity = IdentityEntity.findByIdAndUpdate(request.id!!) { it.update(request) }!!
            .load(IdentityEntity::image, IdentityEntity::notes)
        handleCache(identityEntity)
        handleIdentity(identityEntity)
    }

    private suspend fun handleIdentity(identityEntity: IdentityEntity): IdentityResponse {
        val identityKey = RedisKeys.IDENTITY_KEY.format(identityEntity.id.value)
        val identityResponse = identityEntity.toResponse()
        redis.set(identityKey, appJson.encodeToString(identityResponse))
        return identityResponse
    }

    override suspend fun delete(id: Uuid) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityEntity = findEntity(id)
        identityEntity.image?.delete()
        identityEntity.delete()
        handleCache(identityEntity)
    }

    suspend fun changePassword(identityRequest: IdentityRequest) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityEntity = findEntity(identityRequest.id!!)
        handleCache(identityEntity)
        require(!BCrypt.checkpw(identityRequest.password!!, identityEntity.password)) { "Passwords are matched" }

        identityEntity.apply { this.password = BCrypt.hashpw(identityRequest.password, BCrypt.gensalt()) }
        handleIdentity(identityEntity)
        return@suspendTransaction
    }

    suspend fun changeStatus(identityRequest: IdentityRequest) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityEntity = findEntity(identityRequest.id!!)
        handleCache(identityEntity)
        require(identityEntity.status != identityRequest.status!!) { "Statuses are matched" }

        identityEntity.apply { this.status = identityRequest.status }
        handleIdentity(identityEntity)
        return@suspendTransaction
    }

    override suspend fun uploadImage(entityId: Uuid, multiPartData: MultiPartData) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityEntity = findEntity(entityId)
        handleCache(identityEntity)

        require(identityEntity.image == null) { "Identity image already exists" }
        identityEntity.apply { this.image = imageService.upload(multiPartData) }
        handleIdentity(identityEntity)
        return@suspendTransaction
    }

    override suspend fun removeImage(entityId: Uuid) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identityEntity = findEntity(entityId)
        handleCache(identityEntity)

        identityEntity.image?.delete()
        handleIdentity(identityEntity)
        return@suspendTransaction
    }
}