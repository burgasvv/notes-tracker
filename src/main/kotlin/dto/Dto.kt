package org.burgas.dto

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import org.burgas.database.Authority
import kotlin.uuid.Uuid

interface Request {
    val id: Uuid?
}

interface Dependency {
    val id: Uuid
}

interface Response {
    val id: Uuid
}

@Serializable
data class AuthToken(val token: String)

@Serializable
data class AuthData(val email: String, val password: String)

@Serializable
data class ExceptionResponse(
    val code: Int,
    val status: String,
    val message: String?
)

@Serializable
data class ImageDependency(
    override val id: Uuid,
    val name: String,
    val contentType: String
) : Dependency

@Serializable
data class FileDependency(
    override val id: Uuid,
    val name: String,
    val contentType: String,
    val createdAt: LocalDateTime
) : Dependency

@Serializable
data class IdentityRequest(
    override val id: Uuid?,
    val authority: Authority?,
    val email: String?,
    val password: String?,
    val phone: String?,
    val status: Boolean?,
    val firstname: String?,
    val lastname: String?,
    val patronymic: String?
) : Request

@Serializable
data class IdentityDependency(
    override val id: Uuid,
    val authority: Authority,
    val email: String,
    val phone: String,
    val status: Boolean,
    val firstname: String,
    val lastname: String,
    val patronymic: String,
    val image: ImageDependency?
) : Dependency

@Serializable
data class IdentityResponse(
    override val id: Uuid,
    val authority: Authority,
    val email: String,
    val phone: String,
    val status: Boolean,
    val firstname: String,
    val lastname: String,
    val patronymic: String,
    val image: ImageDependency?,
    val notes: List<NoteDependency>?,
    val notifications: List<NotificationDependency?>?
) : Response

@Serializable
data class NoteRequest(
    override val id: Uuid?,
    val title: String?,
    val description: String?,
    val time: LocalDateTime?,
    val identityId: Uuid?
) : Request

@Serializable
data class NoteDependency(
    override val id: Uuid,
    val title: String,
    val description: String,
    val createdAt: LocalDateTime,
    val time: LocalDateTime,
    val image: ImageDependency?,
    val files: List<FileDependency>?
) : Dependency

@Serializable
data class NoteResponse(
    override val id: Uuid,
    val title: String,
    val description: String,
    val createdAt: LocalDateTime,
    val time: LocalDateTime,
    val image: ImageDependency?,
    val files: List<FileDependency>?,
    val identity: IdentityDependency,
    val notification: NotificationDependency?
) : Response

@Serializable
data class NotificationRequest(
    override val id: Uuid?,
    val noteId: Uuid?,
    val description: String?,
    val isRead: Boolean? = false
) : Request

@Serializable
data class NotificationDependency(
    override val id: Uuid,
    val description: String,
    val createdAt: LocalDateTime,
    val isRead: Boolean
) : Dependency

@Serializable
data class NotificationResponse(
    override val id: Uuid,
    val note: NoteDependency,
    val description: String,
    val createdAt: LocalDateTime,
    val isRead: Boolean
) : Response
