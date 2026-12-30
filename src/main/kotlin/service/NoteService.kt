package org.burgas.service

import io.ktor.http.content.*
import kotlinx.datetime.LocalDateTime
import org.burgas.dao.NoteEntity
import org.burgas.database.DatabaseConnection
import org.burgas.database.NoteTable
import org.burgas.database.NotificationTable
import org.burgas.dto.NoteRequest
import org.burgas.dto.NoteResponse
import org.burgas.redis.CacheHandler
import org.burgas.redis.RedisKeys
import org.burgas.serialization.appJson
import org.burgas.service.contract.CrudOps
import org.burgas.service.contract.FileOps
import org.burgas.service.contract.ImageOps
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.leftJoin
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.dao.load
import org.jetbrains.exposed.v1.dao.with
import org.jetbrains.exposed.v1.jdbc.SizedCollection
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import java.sql.Connection
import kotlin.uuid.Uuid

class NoteService(
    private val imageService: ImageService,
    private val fileService: FileService
) : CacheHandler<NoteResponse>, CrudOps<NoteEntity, NoteRequest, NoteResponse>, FileOps, ImageOps {

    private val redis = DatabaseConnection.redis

    override suspend fun handleCache(response: NoteResponse) {
        val noteKey = RedisKeys.NOTE_KEY.format(response.id)
        redis.del(noteKey)
        val identityKey = RedisKeys.IDENTITY_KEY.format(response.identity.id)
        redis.del(identityKey)
    }

    suspend fun findDueNotesWithoutNotification(now: LocalDateTime): List<NoteResponse> = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        NoteTable
            .leftJoin(NotificationTable, { NoteTable.id }, { NotificationTable.noteId })
            .selectAll()
            .where { (NoteTable.time lessEq now) and (NotificationTable.noteId.isNull()) }
            .map { NoteEntity.wrapRow(it).toResponse() }
    }

    suspend fun isIdentityOwner(noteId: Uuid, identityId: Uuid): Boolean = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        NoteTable
            .select(NoteTable.id)
            .where { (NoteTable.id eq noteId) and (NoteTable.identityId eq identityId) }
            .limit(1)
            .any()
    }

    override suspend fun findEntity(id: Uuid): NoteEntity =
        NoteEntity[id].load(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)

    override suspend fun findAll(): List<NoteResponse> = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        NoteEntity.all().with(NoteEntity::image, NoteEntity::identity, NoteEntity::notification, NoteEntity::files)
            .map { it.toResponse() }
    }

    override suspend fun findById(id: Uuid): NoteResponse {
        val noteKey = RedisKeys.NOTE_KEY.format(id)
        if (redis.exists(noteKey)) {
            return appJson.decodeFromString<NoteResponse>(redis[noteKey])
        }
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, readOnly = true
        ) {
            findEntity(id).toResponse()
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

    override suspend fun uploadImage(entityId: Uuid, multiPartData: MultiPartData) {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val noteEntity = findEntity(entityId)
            require(noteEntity.image == null) { "Note image is already set" }
            noteEntity.image = imageService.upload(multiPartData)
            noteEntity.toResponse()
        }
        handleCache(noteResponse)
    }

    override suspend fun removeImage(entityId: Uuid) {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val noteEntity = findEntity(entityId)
            noteEntity.image?.delete()
            noteEntity.toResponse()
        }
        handleCache(noteResponse)
    }

    override suspend fun uploadFile(entityId: Uuid, multiPartData: MultiPartData) {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = findEntity(entityId)
            require(entity.notification == null) { "Note is already finished can't be updated and notification was sent" }

            entity.files = SizedCollection(entity.files + fileService.upload(multiPartData))
            entity.toResponse()
        }
        handleCache(noteResponse)
    }

    override suspend fun removeFile(entityId: Uuid, fileId: Uuid) {
        val noteResponse = suspendTransaction(
            db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
        ) {
            val entity = findEntity(entityId)
            require(entity.notification == null) { "Note is already finished can't be updated and notification was sent" }
            val toRemove = entity.files.filter { it.id.value == fileId }

            entity.files = SizedCollection(entity.files.filterNot { it.id.value == fileId })
            toRemove.forEach { it.delete() }
            entity.toResponse()
        }
        handleCache(noteResponse)
    }
}
