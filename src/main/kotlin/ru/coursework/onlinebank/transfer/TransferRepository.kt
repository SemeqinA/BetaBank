package ru.coursework.onlinebank.transfer

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class TransferRecord(
    val id: UUID,
    val clientId: Long,
    val sourceAccountId: Long,
    val targetAccountId: Long,
    val amount: BigDecimal,
    val idempotencyKey: String,
    val status: String,
    val rejectionReason: String?,
    val createdAt: Instant,
    val completedAt: Instant?
)

data class LockedAccount(val id: Long, val ownerId: Long, val balance: BigDecimal, val status: String)

@Repository
class TransferRepository(private val jdbc: JdbcTemplate) {
    private val transferColumns = """
        id, client_id, source_account_id, target_account_id, amount,
        idempotency_key, status, rejection_reason, created_at, completed_at
    """.trimIndent()

    private val transferMapper = { rs: java.sql.ResultSet, _: Int ->
        TransferRecord(
            rs.getObject("id", UUID::class.java),
            rs.getLong("client_id"),
            rs.getLong("source_account_id"),
            rs.getLong("target_account_id"),
            rs.getBigDecimal("amount"),
            rs.getString("idempotency_key"),
            rs.getString("status"),
            rs.getString("rejection_reason"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("completed_at")?.toInstant()
        )
    }

    fun clientId(login: String): Long? = jdbc.query(
        "SELECT id FROM bank_user WHERE login = ? AND enabled = TRUE",
        { rs, _ -> rs.getLong("id") }, login
    ).firstOrNull()

    fun accountIdByNumber(number: String): Long? = jdbc.query(
        "SELECT id FROM account WHERE account_number = ?",
        { rs, _ -> rs.getLong("id") }, number
    ).firstOrNull()

    fun insertCreated(id: UUID, clientId: Long, sourceId: Long, targetId: Long,
                      amount: BigDecimal, key: String): Boolean = jdbc.update(
        """
        INSERT INTO transfer (id, client_id, source_account_id, target_account_id, amount, idempotency_key)
        VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (client_id, idempotency_key) DO NOTHING
        """.trimIndent(),
        id, clientId, sourceId, targetId, amount, key
    ) == 1

    fun byClientAndKey(clientId: Long, key: String): TransferRecord? = jdbc.query(
        "SELECT $transferColumns FROM transfer WHERE client_id = ? AND idempotency_key = ?",
        transferMapper, clientId, key
    ).firstOrNull()

    fun byId(id: UUID): TransferRecord? = jdbc.query(
        "SELECT $transferColumns FROM transfer WHERE id = ?",
        transferMapper, id
    ).firstOrNull()

    fun historyForClient(clientId: Long): List<TransferRecord> = jdbc.query(
        """
        SELECT $transferColumns FROM transfer t
        WHERE t.client_id = ? OR (
            t.status = 'COMPLETED' AND EXISTS (
                SELECT 1 FROM account a WHERE a.id = t.target_account_id AND a.owner_id = ?
            )
        )
        ORDER BY created_at DESC, id DESC
        """.trimIndent(),
        transferMapper, clientId, clientId
    )

    fun canView(record: TransferRecord, clientId: Long): Boolean =
        record.clientId == clientId || (record.status == "COMPLETED" && jdbc.query(
            "SELECT 1 FROM account WHERE id = ? AND owner_id = ?",
            { rs, _ -> rs.getInt(1) }, record.targetAccountId, clientId
        ).isNotEmpty())

    fun lockAccounts(firstId: Long, secondId: Long): List<LockedAccount> = jdbc.query(
        """
        SELECT id, owner_id, balance, status FROM account
        WHERE id IN (?, ?) ORDER BY id FOR NO KEY UPDATE
        """.trimIndent(),
        { rs, _ -> LockedAccount(
            rs.getLong("id"), rs.getLong("owner_id"),
            rs.getBigDecimal("balance"), rs.getString("status")
        ) },
        firstId, secondId
    )

    fun debit(accountId: Long, amount: BigDecimal): Int = jdbc.update(
        "UPDATE account SET balance = balance - ? WHERE id = ? AND balance >= ?",
        amount, accountId, amount
    )

    fun credit(accountId: Long, amount: BigDecimal): Int = jdbc.update(
        "UPDATE account SET balance = balance + ? WHERE id = ?",
        amount, accountId
    )

    fun complete(id: UUID): Int = jdbc.update(
        "UPDATE transfer SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP WHERE id = ? AND status = 'CREATED'",
        id
    )

    fun reject(id: UUID, reason: String): Int = jdbc.update(
        """
        UPDATE transfer SET status = 'REJECTED', rejection_reason = ?, completed_at = CURRENT_TIMESTAMP
        WHERE id = ? AND status = 'CREATED'
        """.trimIndent(),
        reason, id
    )
}
