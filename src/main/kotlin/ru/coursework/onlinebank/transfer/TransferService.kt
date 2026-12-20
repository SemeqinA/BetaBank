package ru.coursework.onlinebank.transfer

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class TransferView(
    val id: UUID,
    val sourceAccountId: Long,
    val targetAccountId: Long,
    val amount: BigDecimal,
    val status: String,
    val direction: String,
    val rejectionReason: String?,
    val createdAt: Instant,
    val completedAt: Instant?,
    val category: Category?
)

@Service
class TransferService(private val repository: TransferRepository) {
    @Transactional
    fun create(login: String, sourceId: Long, targetId: Long, amount: BigDecimal, key: String,
               category: Category = Category.OTHER): TransferView {
        if (sourceId == targetId) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Accounts must differ")
        val clientId = repository.clientId(login)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found")
        val id = UUID.randomUUID()
        if (!repository.insertCreated(id, clientId, sourceId, targetId, amount, key, category)) {
            val previous = repository.byClientAndKey(clientId, key)
                ?: error("Idempotency record disappeared")
            if (previous.sourceAccountId != sourceId || previous.targetAccountId != targetId ||
                previous.category != category || previous.amount.compareTo(amount) != 0) {
                throw ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key used for another request")
            }
            return toView(previous, clientId)
        }

        val accounts = repository.lockAccounts(sourceId, targetId).associateBy { it.id }
        val source = accounts[sourceId]
        if (source == null || source.ownerId != clientId) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found")
        }
        val target = accounts[targetId]
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found")

        if (source.status != "ACTIVE" || target.status != "ACTIVE") {
            return rejected(id, clientId, "Account is unavailable")
        }
        if (source.balance < amount) {
            return rejected(id, clientId, "Insufficient funds")
        }

        check(repository.debit(sourceId, amount) == 1) { "Debit failed" }
        check(repository.credit(targetId, amount) == 1) { "Credit failed" }
        check(repository.complete(id) == 1) { "Transfer completion failed" }
        return toView(repository.byId(id) ?: error("Transfer disappeared"), clientId)
    }

    @Transactional(readOnly = true)
    fun history(login: String, filter: HistoryFilter = HistoryFilter()): List<TransferView> {
        if (filter.from != null && filter.to != null && filter.from > filter.to) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid date range")
        }
        val clientId = repository.clientId(login)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found")
        return repository.historyForClient(clientId, filter).map { toView(it, clientId) }
    }

    @Transactional(readOnly = true)
    fun one(login: String, id: UUID): TransferView {
        val clientId = repository.clientId(login)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found")
        val record = repository.byId(id)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Transfer not found")
        if (!repository.canView(record, clientId)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Transfer not found")
        }
        return toView(record, clientId)
    }

    private fun rejected(id: UUID, clientId: Long, reason: String): TransferView {
        check(repository.reject(id, reason) == 1) { "Transfer rejection failed" }
        return toView(repository.byId(id) ?: error("Transfer disappeared"), clientId)
    }

    private fun toView(record: TransferRecord, clientId: Long): TransferView {
        val direction = when {
            record.clientId == clientId -> "OUTGOING"
            else -> "INCOMING"
        }
        return TransferView(
            record.id, record.sourceAccountId, record.targetAccountId,
            record.amount, record.status, direction, record.rejectionReason,
            record.createdAt, record.completedAt, record.category.takeIf { record.clientId == clientId }
        )
    }
}
