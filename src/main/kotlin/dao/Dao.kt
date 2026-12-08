package org.burgas.dao

import org.burgas.database.FileTable
import org.burgas.database.IdentityTable
import org.burgas.database.ImageTable
import org.burgas.database.NoteFileTable
import org.burgas.database.NoteTable
import org.burgas.database.NotificationTable
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.dao.UuidEntity
import org.jetbrains.exposed.v1.dao.UuidEntityClass
import kotlin.uuid.Uuid

class ImageEntity(id: EntityID<Uuid>) : UuidEntity(id) {
    companion object : UuidEntityClass<ImageEntity>(ImageTable)

    var name by ImageTable.name
    var contentType by ImageTable.contentType
    var data by ImageTable.data
}

class FileEntity(id: EntityID<Uuid>) : UuidEntity(id) {
    companion object : UuidEntityClass<FileEntity>(FileTable)

    var name by FileTable.name
    var contentType by FileTable.contentType
    var data by FileTable.data
    var createdAt by FileTable.createdAt
}

class IdentityEntity(id: EntityID<Uuid>) : UuidEntity(id) {
    companion object : UuidEntityClass<IdentityEntity>(IdentityTable)

    var authority by IdentityTable.authority
    var email by IdentityTable.email
    var password by IdentityTable.password
    var phone by IdentityTable.phone
    var status by IdentityTable.status
    var firstname by IdentityTable.firstname
    var lastname by IdentityTable.lastname
    var patronymic by IdentityTable.patronymic
    var image by ImageEntity.optionalReferencedOn(IdentityTable.imageId)
    val notes by NoteEntity.referrersOn(NoteTable.identityId)
}

class NoteEntity(id: EntityID<Uuid>) : UuidEntity(id) {
    companion object : UuidEntityClass<NoteEntity>(NoteTable)

    var title by NoteTable.title
    var description by NoteTable.description
    var createdAt by NoteTable.createdAt
    var time by NoteTable.time
    var identity by IdentityEntity.referencedOn(NoteTable.identityId)
    var image by ImageEntity.optionalReferencedOn(NoteTable.imageId)
    var files by FileEntity.via(NoteFileTable.noteId, NoteFileTable.fileId)
    val notification by NotificationEntity.optionalBackReferencedOn(NotificationTable.noteId)
}

class NotificationEntity(id: EntityID<Uuid>) : UuidEntity(id) {
    companion object : UuidEntityClass<NotificationEntity>(NotificationTable)

    var note by NoteEntity.referencedOn(NotificationTable.noteId)
    var description by NotificationTable.description
    var createdAt by NotificationTable.createdAt
}