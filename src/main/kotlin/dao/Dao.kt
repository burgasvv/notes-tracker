package org.burgas.dao

import io.ktor.http.content.*
import io.ktor.utils.io.*
import kotlinx.datetime.toKotlinLocalDateTime
import kotlinx.io.readByteArray
import org.burgas.database.*
import org.burgas.dto.*
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.core.statements.api.ExposedBlob
import org.jetbrains.exposed.v1.dao.UuidEntity
import org.jetbrains.exposed.v1.dao.UuidEntityClass
import org.mindrot.jbcrypt.BCrypt
import java.time.LocalDateTime
import kotlin.uuid.Uuid

interface Dao

interface Part

interface Uploader {
    fun upload(fileItem: PartData.FileItem)
}

interface Creator<R : Request> {
    fun create(request: R)
}

interface Modifier<R : Request> {
    fun update(request: R)
}

interface DependencyMapper<out D : Dependency> {
    suspend fun toDependency(): D
}

interface ResponseMapper<out R : Response> {
    suspend fun toResponse(): R
}

class ImageEntity(id: EntityID<Uuid>) : UuidEntity(id), Dao, Part, Uploader, DependencyMapper<ImageDependency> {
    companion object : UuidEntityClass<ImageEntity>(ImageTable)

    var name by ImageTable.name
    var contentType by ImageTable.contentType
    var data by ImageTable.data

    @OptIn(InternalAPI::class)
    override fun upload(fileItem: PartData.FileItem) {
        this.name = requireNotNull(fileItem.originalFileName) { "Original file name of image is null" }
        this.contentType = "${fileItem.contentType?.contentType}/${fileItem.contentType?.contentSubtype}"
        this.data = ExposedBlob(fileItem.provider().readBuffer.readByteArray())
    }

    override suspend fun toDependency(): ImageDependency = ImageDependency(id.value, name, contentType)
}

class FileEntity(id: EntityID<Uuid>) : UuidEntity(id), Dao, Part, Uploader, DependencyMapper<FileDependency> {
    companion object : UuidEntityClass<FileEntity>(FileTable)

    var name by FileTable.name
    var contentType by FileTable.contentType
    var data by FileTable.data
    var createdAt by FileTable.createdAt

    @OptIn(InternalAPI::class)
    override fun upload(fileItem: PartData.FileItem) {
        this.name = requireNotNull(fileItem.originalFileName) { "Original file name of file is null" }
        this.contentType = "${fileItem.contentType?.contentType}/${fileItem.contentType?.contentSubtype}"
        this.data = ExposedBlob(fileItem.provider().readBuffer.readByteArray())
        this.createdAt = LocalDateTime.now().toKotlinLocalDateTime()
    }

    override suspend fun toDependency(): FileDependency = FileDependency(id.value, name, contentType, createdAt)
}

class IdentityEntity(id: EntityID<Uuid>) : UuidEntity(id), Dao, Creator<IdentityRequest>, Modifier<IdentityRequest>,
    DependencyMapper<IdentityDependency>, ResponseMapper<IdentityResponse> {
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

    override fun create(request: IdentityRequest) {
        request.authority!!.let { this.authority = it }
        request.email.takeIf { !it.isNullOrBlank() }!!.let { this.email = it }
        request.password.takeIf { !it.isNullOrBlank() }!!.let { this.password = BCrypt.hashpw(it, BCrypt.gensalt()) }
        request.phone.takeIf { !it.isNullOrBlank() }!!.let { this.phone = it }
        request.status?.let { this.status = it }
        request.firstname.takeIf { !it.isNullOrBlank() }!!.let { this.firstname = it }
        request.lastname.takeIf { !it.isNullOrBlank() }!!.let { this.lastname = it }
        request.patronymic.takeIf { !it.isNullOrBlank() }!!.let { this.patronymic = it }
    }

    override fun update(request: IdentityRequest) {
        request.authority?.let { this.authority = it }
        request.email.takeIf { !it.isNullOrBlank() }?.let { this.email = it }
        request.phone.takeIf { !it.isNullOrBlank() }?.let { this.phone = it }
        request.firstname.takeIf { !it.isNullOrBlank() }?.let { this.firstname = it }
        request.lastname.takeIf { !it.isNullOrBlank() }?.let { this.lastname = it }
        request.patronymic.takeIf { !it.isNullOrBlank() }?.let { this.patronymic = it }
    }

    override suspend fun toDependency(): IdentityDependency {
        return IdentityDependency(
            id.value, authority, email, phone, status, firstname, lastname, patronymic, image?.toDependency()
        )
    }

    override suspend fun toResponse(): IdentityResponse {
        return IdentityResponse(
            id.value, authority, email, phone, status, firstname, lastname, patronymic,
            image?.toDependency(), notes.map { it.toDependency() }, notes.mapNotNull { it.notification?.toDependency() }
        )
    }
}

class NoteEntity(id: EntityID<Uuid>) : UuidEntity(id), Dao, Creator<NoteRequest>, Modifier<NoteRequest>,
    DependencyMapper<NoteDependency>, ResponseMapper<NoteResponse> {
    companion object : UuidEntityClass<NoteEntity>(NoteTable)

    var title by NoteTable.title
    var description by NoteTable.description
    var createdAt by NoteTable.createdAt
    var time by NoteTable.time
    var identity by IdentityEntity.referencedOn(NoteTable.identityId)
    var image by ImageEntity.optionalReferencedOn(NoteTable.imageId)
    var files by FileEntity.via(NoteFileTable.noteId, NoteFileTable.fileId)
    val notification by NotificationEntity.optionalBackReferencedOn(NotificationTable.noteId)

    override fun create(request: NoteRequest) {
        request.title.takeIf { !it.isNullOrBlank() }!!.let { this.title = it }
        request.description.takeIf { !it.isNullOrBlank() }!!.let { this.description = it }
        this.createdAt = LocalDateTime.now().toKotlinLocalDateTime()
        request.time!!.let { this.time = it }
        request.identityId!!.let {
            this.identity = requireNotNull(IdentityEntity.findById(it)) { "Identity not found in note creation" }
        }
    }

    override fun update(request: NoteRequest) {
        require(this.notification == null) { "Note is already finished can't be updated and notification was sent" }
        request.title.takeIf { !it.isNullOrBlank() }?.let { this.title = it }
        request.description.takeIf { !it.isNullOrBlank() }?.let { this.description = it }
        request.time?.let { this.time = it }
    }

    override suspend fun toDependency(): NoteDependency {
        return NoteDependency(
            id.value,
            title,
            description,
            createdAt,
            time,
            image?.toDependency(),
            files.map { it.toDependency() }
        )
    }

    override suspend fun toResponse(): NoteResponse {
        return NoteResponse(
            id.value,
            title,
            description,
            createdAt,
            time,
            image?.toDependency(),
            files.map { it.toDependency() },
            identity.toDependency(),
            notification?.toDependency()
        )
    }
}

class NotificationEntity(id: EntityID<Uuid>) : UuidEntity(id), Dao, Creator<NotificationRequest>,
    DependencyMapper<NotificationDependency>, ResponseMapper<NotificationResponse> {
    companion object : UuidEntityClass<NotificationEntity>(NotificationTable)

    var note by NoteEntity.referencedOn(NotificationTable.noteId)
    var description by NotificationTable.description
    var createdAt by NotificationTable.createdAt
    var isRead by NotificationTable.isRead

    override fun create(request: NotificationRequest) {
        request.noteId!!.let {
            this.note = requireNotNull(NoteEntity.findById(it)) { "Note not found in notification creation" }
        }
        request.description.takeIf { !it.isNullOrBlank() }!!.let { this.description = it }
        this.createdAt = LocalDateTime.now().toKotlinLocalDateTime()
        this.isRead = request.isRead ?: false
    }

    override suspend fun toDependency(): NotificationDependency {
        return NotificationDependency(id.value, description, createdAt, isRead)
    }

    override suspend fun toResponse(): NotificationResponse {
        return NotificationResponse(id.value, note.toDependency(), description, createdAt, isRead)
    }
}
