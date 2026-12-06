package org.burgas.dto

import kotlinx.serialization.Serializable

@Serializable
data class ExceptionResponse(
    val code: Int,
    val status: String,
    val message: String?
)