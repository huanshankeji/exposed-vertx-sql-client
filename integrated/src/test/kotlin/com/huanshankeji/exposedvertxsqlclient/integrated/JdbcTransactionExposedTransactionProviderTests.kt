package com.huanshankeji.exposedvertxsqlclient.integrated

import com.huanshankeji.exposedvertxsqlclient.ExperimentalEvscApi
import com.huanshankeji.exposedvertxsqlclient.ReusingJdbcTransactionExposedTransactionProvider
import com.huanshankeji.exposedvertxsqlclient.testcontainers.connectionConfig
import com.huanshankeji.exposedvertxsqlclient.toUniversalEvscConfig
import com.huanshankeji.testcontainers.LatestPostgreSQLContainer
import io.kotest.core.extensions.install
import io.kotest.core.spec.style.FunSpec
import io.kotest.extensions.testcontainers.TestContainerSpecExtension
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.kotest.matchers.types.shouldNotBeSameInstanceAs
import io.vertx.core.Vertx
import kotlinx.coroutines.future.await
import org.jetbrains.exposed.v1.core.DatabaseConfig
import org.jetbrains.exposed.v1.core.Schema
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.sql.Connection
import java.sql.DriverManager

// This test file was completely created by Codex.
// This test file has not been reviewed in detail by a human developer.
@OptIn(ExperimentalEvscApi::class)
class JdbcTransactionExposedTransactionProviderTests : FunSpec({
    val container = install(TestContainerSpecExtension(LatestPostgreSQLContainer()))
    val connections = mutableListOf<Connection>()
    afterTest {
        connections.forEach { it.close() }
        connections.clear()
    }

    fun database(defaultSchema: Schema? = null) = Database.connect(
        getNewConnection = {
            DriverManager.getConnection(container.jdbcUrl, container.username, container.password).also {
                connections.add(it)
            }
        },
        databaseConfig = DatabaseConfig { this.defaultSchema = defaultSchema }
    )

    val table = object : Table("example") {
        val id = integer("id")
    }

    test("the PostgreSQL example creates the schema and executes CRUD with the closed provider") {
        val vertx = Vertx.vertx()
        try {
            examples(vertx, container.connectionConfig().toUniversalEvscConfig())
        } finally {
            vertx.close().toCompletionStage().await()
        }
    }

    test("closed factory caches metadata at initialization and shares it with providers on the same database") {
        val database = database()
        connections.size shouldBe 0
        transaction(database, Connection.TRANSACTION_READ_UNCOMMITTED, true) {}
        connections.size shouldBe 0
        val provider = ReusingJdbcTransactionExposedTransactionProvider.createWithClosedTransaction(database)
        connections.single().isClosed.shouldBeTrue()
        val secondProvider = ReusingJdbcTransactionExposedTransactionProvider.createWithClosedTransaction(database)
        connections.single().isClosed.shouldBeTrue()

        for (currentProvider in listOf(provider, secondProvider)) {
            repeat(2) {
                currentProvider.statementPreparationExposedTransaction {
                    this shouldBeSameInstanceAs currentProvider.jdbcTransaction
                    table.selectAll().prepareSQL(this) shouldBe "SELECT example.id FROM example"
                    table.selectAll().forUpdate().prepareSQL(this) shouldBe "SELECT example.id FROM example FOR UPDATE"
                }
            }
        }
        connections.single().isClosed.shouldBeTrue()
    }

    test("a configured default schema performs JDBC I/O during provider initialization and closes the connection") {
        val provider = ReusingJdbcTransactionExposedTransactionProvider.createWithClosedTransaction(database(Schema("public")))
        (connections.size > 0).shouldBeTrue()
        connections.forEach { it.isClosed.shouldBeTrue() }
        val connectionCount = connections.size

        repeat(2) {
            provider.statementPreparationExposedTransaction {
                this shouldBeSameInstanceAs provider.jdbcTransaction
                table.selectAll().prepareSQL(this) shouldBe "SELECT example.id FROM example"
            }
        }
        connections.size shouldBe connectionCount
    }

    test("the open variant reuses a live connection until the caller closes the transaction") {
        val provider = ReusingJdbcTransactionExposedTransactionProvider.createWithOpenTransaction(database())
        connections.size shouldBe 0
        TransactionManager.currentOrNull().shouldBeNull()
        try {
            repeat(2) {
                provider.statementPreparationExposedTransaction {
                    this shouldBeSameInstanceAs provider.jdbcTransaction
                    table.selectAll().prepareSQL(this) shouldBe "SELECT example.id FROM example"
                }
                connections.size shouldBe 1
                connections.single().isClosed.shouldBeFalse()
                TransactionManager.currentOrNull().shouldBeNull()
            }
        } finally {
            provider.jdbcTransaction.close()
        }
        connections.single().isClosed.shouldBeTrue()
    }

    test("both factories keep a caller's active transaction and pending writes intact") {
        val database = database()
        transaction(database) { SchemaUtils.create(table) }
        try {
            transaction(database) {
                table.insert { it[id] = 1 }
                for (provider in listOf(
                    ReusingJdbcTransactionExposedTransactionProvider.createWithClosedTransaction(database),
                    ReusingJdbcTransactionExposedTransactionProvider.createWithOpenTransaction(database)
                )) {
                    try {
                        provider.jdbcTransaction shouldNotBeSameInstanceAs this
                        provider.statementPreparationExposedTransaction {
                            table.selectAll().prepareSQL(this) shouldBe "SELECT example.id FROM example"
                        }
                        TransactionManager.currentOrNull() shouldBeSameInstanceAs this
                    } finally {
                        provider.jdbcTransaction.close()
                    }
                }
            }
            transaction(database) { table.selectAll().count() shouldBe 1L }
        } finally {
            transaction(database) { SchemaUtils.drop(table) }
        }
    }
})
