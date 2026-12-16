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

class NoteService : CacheHandler<NoteEntity>, CollectHandler<NoteResponse>, FindHandler<NoteEntity, NoteResponse>,
    CreateHandler<NoteRequest, NoteResponse>, UpdateHandler<NoteRequest, NoteResponse>, DeleteHandler, FileHandler {

    private val redis = DatabaseConnection.redis
    private val fileService: FileService

    constructor(fileService: FileService) {
        this.fileService = fileService
    }

    override suspend fun handleCache(dao: NoteEntity) {
        val noteKey = RedisKeys.NOTE_KEY.format(dao.id.value)
        redis.del(noteKey)
        val identityKey = RedisKeys.IDENTITY_KEY.format(dao.identity.id.value)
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

    override suspend fun findById(id: Uuid): NoteResponse = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        val noteKey = RedisKeys.NOTE_KEY.format(id)
        if (redis.exists(noteKey)) {
            appJson.decodeFromString<NoteResponse>(redis[noteKey])
        } else {
            val noteResponse = findEntity(id).toResponse()
            redis.set(noteKey, appJson.encodeToString(noteResponse))
            noteResponse
        }
    }

    private suspend fun handleNote(noteEntity: NoteEntity): NoteResponse {
        val noteKey = RedisKeys.NOTE_KEY.format(noteEntity.id.value)
        val noteResponse = noteEntity.toResponse()
        redis.set(noteKey, appJson.encodeToString(noteResponse))
        return noteResponse
    }

    override suspend fun create(request: NoteRequest): NoteResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val noteEntity = NoteEntity.new { this.create(request) }
            .load(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
        handleCache(noteEntity)
        handleNote(noteEntity)
    }

    override suspend fun update(request: NoteRequest): NoteResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val noteEntity = NoteEntity.findByIdAndUpdate(request.id!!) { it.update(request) }!!
            .load(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
        handleCache(noteEntity)
        handleNote(noteEntity)
    }

    override suspend fun delete(id: Uuid) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val noteEntity = findEntity(id)
        noteEntity.files.forEach { it.delete() }
        noteEntity.delete()
        handleCache(noteEntity)
    }

    override suspend fun uploadFile(entityId: Uuid, multiPartData: MultiPartData) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val noteEntity = findEntity(entityId)
        handleCache(noteEntity)
        noteEntity.files = SizedCollection(noteEntity.files + fileService.upload(multiPartData))
        handleNote(noteEntity)
        return@suspendTransaction
    }

    override suspend fun removeFile(entityId: Uuid, fileId: Uuid) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val noteEntity = findEntity(entityId)
        handleCache(noteEntity)
        noteEntity.files.filter { it.id.value == fileId }.forEach { it.delete() }
        handleNote(noteEntity)
        return@suspendTransaction
    }
}