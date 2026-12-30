package org.burgas.service

import io.ktor.http.content.MultiPartData
import io.ktor.http.content.PartData
import io.ktor.http.content.asFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import org.burgas.dao.FileEntity
import org.burgas.database.DatabaseConnection
import org.burgas.database.NoteFileTable
import org.burgas.database.NoteTable
import org.burgas.service.contract.DeleteOps
import org.burgas.service.contract.EntityOps
import org.burgas.service.contract.PartOps
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import java.sql.Connection
import kotlin.uuid.Uuid

class FileService : EntityOps<FileEntity>,  PartOps<FileEntity>, DeleteOps {

    suspend fun isIdentityOwner(fileId: Uuid, identityId: Uuid): Boolean = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) {
        (NoteFileTable innerJoin NoteTable)
            .select(NoteFileTable.fileId)
            .where { (NoteFileTable.fileId eq fileId) and (NoteTable.identityId eq identityId) }
            .limit(1)
            .any()
    }

    override suspend fun findEntity(id: Uuid): FileEntity = suspendTransaction(
        db = DatabaseConnection.postgres, readOnly = true
    ) { FileEntity[id] }

    override suspend fun upload(multiPartData: MultiPartData): FileEntity = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) {
        val fileItem = multiPartData.asFlow().filterIsInstance<PartData.FileItem>().first()
        FileEntity.new { this.upload(fileItem) }
    }

    override suspend fun delete(id: Uuid) = suspendTransaction(
        db = DatabaseConnection.postgres, transactionIsolation = Connection.TRANSACTION_READ_COMMITTED
    ) { FileEntity[id].delete() }
}