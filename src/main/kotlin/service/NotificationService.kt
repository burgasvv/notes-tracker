package org.burgas.service

import org.burgas.dao.IdentityEntity
import org.burgas.dao.NotificationEntity
import org.burgas.database.DatabaseConnection
import org.burgas.database.NoteTable
import org.burgas.database.NotificationTable
import org.burgas.dto.NotificationRequest
import org.burgas.dto.NotificationResponse
import org.burgas.service.contract.*
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.dao.load
import org.jetbrains.exposed.v1.dao.with
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import java.sql.Connection
import kotlin.uuid.Uuid

class NotificationService : CollectOps<NotificationResponse>, EntityOps<NotificationEntity>,
    ReadOps<NotificationResponse>, CreateOps<NotificationRequest, NotificationResponse> {

    suspend fun isIdentityOwner(notificationId: Uuid, identityId: Uuid): Boolean = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        (NotificationTable innerJoin NoteTable)
            .select(NotificationTable.id)
            .where { (NotificationTable.id eq notificationId) and (NoteTable.identityId eq identityId) }
            .limit(1)
            .any()
    }

    override suspend fun findAll(): List<NotificationResponse> = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        NotificationEntity.all().with(NotificationEntity::note).map { it.toResponse() }
    }

    override suspend fun findEntity(id: Uuid): NotificationEntity =
        NotificationEntity[id].load(NotificationEntity::note)

    override suspend fun findById(id: Uuid): NotificationResponse = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        findEntity(id).toResponse()
    }

    override suspend fun create(request: NotificationRequest): NotificationResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        NotificationEntity.new { this.create(request) }.load(NotificationEntity::note).toResponse()
    }

    suspend fun markAsRead(notificationId: Uuid): NotificationResponse = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val entity = findEntity(notificationId)
        entity.isRead = true
        entity.toResponse()
    }

    suspend fun markAllAsRead(identityId: Uuid) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val identity = IdentityEntity.findById(identityId)
            ?: throw IllegalArgumentException("Identity not found")
        identity.notes.mapNotNull { note ->
            note.notification?.let { notification ->
                if (!notification.isRead) { notification.isRead = true }
            }
        }
    }
}
