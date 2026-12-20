package ru.coursework.onlinebank

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import ru.coursework.onlinebank.transfer.TransferService
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest
@ActiveProfiles("dev")
class ConcurrentTransferIntegrationTests(
    @Autowired private val service: TransferService,
    @Autowired private val jdbc: JdbcTemplate
) {
    @Test
    @Timeout(20)
    fun `credit overflow rolls back debit and transfer`() {
        val suffix = UUID.randomUUID().toString().replace("-", "").take(15)
        val login = "concurrent_$suffix"
        val userId = jdbc.queryForObject(
            "INSERT INTO bank_user (login, password_hash, full_name) VALUES (?, 'unused', 'Test') RETURNING id",
            Long::class.java, login
        )!!
        fun createAccount(number: String, balance: String): Long = jdbc.queryForObject(
            "INSERT INTO account (owner_id, account_number, balance) VALUES (?, ?, ?) RETURNING id",
            Long::class.java, userId, number, BigDecimal(balance)
        )!!

        try {
            val source = createAccount("S$suffix", "100.00")
            val target = createAccount("T$suffix", "99999999999999999.99")
            fun balances() = jdbc.queryForList(
                "SELECT balance FROM account WHERE owner_id = ? ORDER BY id", BigDecimal::class.java, userId
            )
            val before = balances()
            val error = org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.dao.DataIntegrityViolationException::class.java
            ) { service.create(login, source, target, BigDecimal.TEN, suffix) }
            assertEquals("22003", (error.mostSpecificCause as java.sql.SQLException).sqlState)
            val after = balances()
            println("Rollback SQLSTATE 22003: $before -> $after")
            assertEquals(before, after)
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM transfer WHERE client_id=?", Int::class.java, userId))
        } finally {
            jdbc.update("DELETE FROM transfer WHERE client_id = ?", userId)
            jdbc.update("DELETE FROM account WHERE owner_id = ?", userId)
            jdbc.update("DELETE FROM bank_user WHERE id = ?", userId)
        }
    }

    @Test
    @Timeout(20)
    fun `concurrent transfers cannot spend the same balance twice`() {
        val suffix = UUID.randomUUID().toString().replace("-", "").take(15)
        val login = "concurrent_$suffix"
        val userId = jdbc.queryForObject(
            "INSERT INTO bank_user (login, password_hash, full_name) VALUES (?, 'unused', 'Test') RETURNING id",
            Long::class.java, login
        )!!
        fun createAccount(number: String, balance: String): Long = jdbc.queryForObject(
            "INSERT INTO account (owner_id, account_number, balance) VALUES (?, ?, ?) RETURNING id",
            Long::class.java, userId, number, BigDecimal(balance)
        )!!

        val pool = Executors.newFixedThreadPool(2)
        try {
            val source = createAccount("S$suffix", "100.00")
            val target1 = createAccount("A$suffix", "0.00")
            val target2 = createAccount("B$suffix", "0.00")
            val ready = CountDownLatch(2)
            val start = CountDownLatch(1)
            val futures = listOf(target1, target2).map { target ->
                pool.submit<String> {
                    ready.countDown()
                    start.await()
                    service.create(login, source, target, BigDecimal("80.00"), UUID.randomUUID().toString()).status
                }
            }
            check(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            val statuses = futures.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(listOf("COMPLETED", "REJECTED"), statuses.sorted())
            val balances = listOf(source, target1, target2).map { id ->
                jdbc.queryForObject("SELECT balance FROM account WHERE id = ?", BigDecimal::class.java, id)!!
            }
            assertEquals(0, balances[0].compareTo(BigDecimal("20.00")))
            assertEquals(0, balances.reduce(BigDecimal::add).compareTo(BigDecimal("100.00")))
        } finally {
            pool.shutdownNow()
            jdbc.update("DELETE FROM transfer WHERE client_id = ?", userId)
            jdbc.update("DELETE FROM account WHERE owner_id = ?", userId)
            jdbc.update("DELETE FROM bank_user WHERE id = ?", userId)
        }
    }
}
