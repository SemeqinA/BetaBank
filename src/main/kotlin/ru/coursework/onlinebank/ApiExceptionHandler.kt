package ru.coursework.onlinebank

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ResponseStatusException

data class ApiError(val status: Int, val error: String, val message: String)

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(ResponseStatusException::class)
    fun status(error: ResponseStatusException): ResponseEntity<ApiError> = ResponseEntity.status(error.statusCode)
        .body(ApiError(error.statusCode.value(),
            HttpStatus.resolve(error.statusCode.value())?.reasonPhrase ?: "Request failed",
            error.reason ?: "Request failed"))

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun validation(error: MethodArgumentNotValidException): ResponseEntity<ApiError> {
        val message = error.bindingResult.fieldErrors.firstOrNull()?.let {
            "${it.field}: ${it.defaultMessage}"
        } ?: "Invalid request"
        return ResponseEntity.badRequest().body(ApiError(400, "Bad Request", message))
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadable(): ResponseEntity<ApiError> = ResponseEntity.badRequest()
        .body(ApiError(400, "Bad Request", "Invalid JSON request"))

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun conflict(): ResponseEntity<ApiError> = ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError(409, "Conflict", "Data conflicts with an existing record or constraint"))
}
