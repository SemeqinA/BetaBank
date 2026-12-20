package ru.coursework.onlinebank.transfer

import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.security.core.Authentication
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.util.UUID
import java.time.LocalDate
import org.springframework.web.bind.annotation.RequestParam

enum class Category { OTHER, FOOD, TRANSPORT, HOME, LEISURE }
enum class Direction { INCOMING, OUTGOING }
enum class TransferStatus { COMPLETED, REJECTED, CREATED }

data class HistoryFilter(
    val status: TransferStatus? = null,
    val direction: Direction? = null,
    val category: Category? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null
)

data class CreateTransferRequest(
    @field:Positive val sourceAccountId: Long,
    @field:Positive val targetAccountId: Long? = null,
    @field:Pattern(regexp = "[0-9]{20}") val targetAccountNumber: String? = null,
    @field:DecimalMin("0.01") @field:Digits(integer = 17, fraction = 2) val amount: BigDecimal,
    @field:NotBlank @field:Size(max = 100) val idempotencyKey: String,
    val category: Category = Category.OTHER
)

@RestController
@RequestMapping("/api/transfers")
class TransferController(private val service: TransferService, private val repository: TransferRepository) {
    @PostMapping
    fun create(@Valid @RequestBody request: CreateTransferRequest, authentication: Authentication): TransferView {
        if ((request.targetAccountId == null) == (request.targetAccountNumber == null)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Specify one recipient account")
        }
        val targetId = request.targetAccountId ?: repository.accountIdByNumber(request.targetAccountNumber!!)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient account not found")
        return service.create(
            authentication.name, request.sourceAccountId, targetId,
            request.amount, request.idempotencyKey, request.category
        )
    }

    @GetMapping
    fun history(
        authentication: Authentication,
        @RequestParam status: TransferStatus?,
        @RequestParam direction: Direction?,
        @RequestParam category: Category?,
        @RequestParam from: LocalDate?,
        @RequestParam to: LocalDate?
    ): List<TransferView> = service.history(authentication.name, HistoryFilter(status, direction, category, from, to))

    @GetMapping("/{id}")
    fun one(@PathVariable id: UUID, authentication: Authentication): TransferView =
        service.one(authentication.name, id)
}
