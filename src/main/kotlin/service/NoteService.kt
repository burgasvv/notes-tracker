package org.burgas.service

import io.ktor.http.content.*
import org.burgas.dao.NoteEntity
import org.burgas.database.DatabaseConnection
import org.burgas.dto.NoteRequest
import org.burgas.dto.NoteResponse
import org.burgas.redis.CacheHandler
import org.burgas.redis.RedisKeys
import org.burgas.serialization.appJson
import org.burgas.service.contract.*
import org.jetbrains.exposed.v1.dao.load
import org.jetbrains.exposed.v1.dao.with
import org.jetbrains.exposed.v1.jdbc.SizedCollection
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import java.sql.Connection
import kotlin.uuid.Uuid

class NoteService(
    private val fileService: FileService
) : CacheHandler<NoteResponse>, CrudOps<NoteEntity, NoteRequest, NoteResponse>, FileOps {

    private val redis = DatabaseConnection.redis

    override suspend fun handleCache(response: NoteResponse) {
        val noteKey = RedisKeys.NOTE_KEY.format(response.id)
        redis.del(noteKey)
        val identityKey = RedisKeys.IDENTITY_KEY.format(response.identity.id)
        redis.del(identityKey)
    }

    override suspend fun findAll(): List<NoteResponse> = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        NoteEntity.all().with(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
            .map { it.toResponse() }
    }

    override suspend fun findEntity(id: Uuid): NoteEntity = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        NoteEntity[id].load(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
    }

    override suspend fun findById(id: Uuid): NoteResponse {
        val noteKey = RedisKeys.NOTE_KEY.format(id)
        if (redis.exists(noteKey)) {
            return appJson.decodeFromString<NoteResponse>(redis[noteKey])
        }
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, readOnly = true
        ) {
            NoteEntity[id].load(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
                .toResponse()
        }
        redis.set(noteKey, appJson.encodeToString(noteResponse))
        return noteResponse
    }

    override suspend fun create(request: NoteRequest): NoteResponse {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = NoteEntity.new { this.create(request) }
                .load(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
            entity.toResponse()
        }
        handleCache(noteResponse)
        return noteResponse
    }

    override suspend fun update(request: NoteRequest): NoteResponse {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = NoteEntity.findByIdAndUpdate(request.id!!) { it.update(request) }!!
                .load(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
            entity.toResponse()
        }
        handleCache(noteResponse)
        return noteResponse
    }

    override suspend fun delete(id: Uuid) {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = findEntity(id)
            val response = entity.toResponse()
            entity.files.forEach { it.delete() }
            entity.delete()
            response
        }
        handleCache(noteResponse)
    }

    override suspend fun uploadFile(entityId: Uuid, multiPartData: MultiPartData) {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = NoteEntity[entityId].load(NoteEntity::identity, NoteEntity::files)
            entity.files = SizedCollection(entity.files + fileService.upload(multiPartData))
            entity.toResponse()
        }
        handleCache(noteResponse)
    }

    override suspend fun removeFile(entityId: Uuid, fileId: Uuid) {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = NoteEntity[entityId].load(NoteEntity::identity, NoteEntity::files)
            val toRemove = entity.files.filter { it.id.value == fileId }
            entity.files = SizedCollection(entity.files.filterNot { it.id.value == fileId })
            toRemove.forEach { it.delete() }
            entity.toResponse()
        }
        handleCache(noteResponse)
    }
}
