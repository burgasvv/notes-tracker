package org.burgas.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.*
import io.ktor.server.config.*
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.core.DatabaseConfig
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.dao.id.UuidTable
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.vendors.PostgreSQLDialect
import org.jetbrains.exposed.v1.datetime.CurrentDateTime
import org.jetbrains.exposed.v1.datetime.datetime
import org.jetbrains.exposed.v1.jdbc.Database
import redis.clients.jedis.Jedis

object DatabaseConnection {

    private val config = ApplicationConfig("application.yaml")

    private val hikariConfig = HikariConfig()

    init {
        hikariConfig.driverClassName = "org.postgresql.Driver"
        hikariConfig.jdbcUrl = config.property("ktor.postgres.url").getString()
        hikariConfig.username = config.property("ktor.postgres.user").getString()
        hikariConfig.password = config.property("ktor.postgres.password").getString()
        hikariConfig.minimumIdle = 5
        hikariConfig.maximumPoolSize = 50
        hikariConfig.isAutoCommit = false
        hikariConfig.validate()
    }

    val dataSource: HikariDataSource = HikariDataSource(hikariConfig)

    val postgres = Database.connect(
        datasource = dataSource, databaseConfig = DatabaseConfig { this.explicitDialect = PostgreSQLDialect() }
    )

    val redis = Jedis(
        config.property("ktor.redis.host").getString(),
        config.property("ktor.redis.port").getString().toInt()
    )
}

fun runMigration(dataSource: HikariDataSource) {
    val flyway = Flyway.configure()
        .dataSource(dataSource)
        .baselineOnMigrate(true)
        .locations("classpath:db/migration")
        .load()
    flyway.repair()
    flyway.migrate()
}

fun Application.configureDatabase() {
    val runMigrationPlugin = createApplicationPlugin("RunMigrationPlugin") {
        runMigration(DatabaseConnection.dataSource)
    }
    install(runMigrationPlugin)
}

object ImageTable : UuidTable("image") {
    val name = varchar("name", 250)
    val contentType = varchar("content_type", 250)
    val data = blob("data")
}

object FileTable : UuidTable("file") {
    val name = varchar("name", 250)
    val contentType = varchar("content_type", 250)
    val data = blob("data")
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
}

enum class Authority {
    ADMIN, USER
}

object IdentityTable : UuidTable("identity") {
    val authority = enumerationByName<Authority>("authority", 250)
    val email = varchar("email", 250).uniqueIndex()
    val password = varchar("password", 250)
    val phone = varchar("phone", 250).uniqueIndex()
    val status = bool("status").default(true)
    val firstname = varchar("firstname", 250)
    val lastname = varchar("lastname", 250)
    val patronymic = varchar("patronymic", 250)
    val imageId = optReference(
        name = "image_id", refColumn = ImageTable.id,
        onDelete = ReferenceOption.SET_NULL, onUpdate = ReferenceOption.CASCADE
    )
}

object NoteTable : UuidTable("note") {
    val title = varchar("title", 250)
    val description = text("description")
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val time = datetime("time").check { it greater createdAt }
    val identityId = reference(
        name = "identity_id", refColumn = IdentityTable.id,
        onDelete = ReferenceOption.CASCADE, onUpdate = ReferenceOption.CASCADE
    )
    val imageId = optReference(
        name = "image_id", refColumn = ImageTable.id,
        onDelete = ReferenceOption.SET_NULL, onUpdate = ReferenceOption.CASCADE
    )
}

object NoteFileTable : Table("note_file") {
    val noteId = reference(
        name = "note_id", refColumn = NoteTable.id,
        onDelete = ReferenceOption.CASCADE, onUpdate = ReferenceOption.CASCADE
    )
    val fileId = reference(
        name = "file_id", refColumn = FileTable.id,
        onDelete = ReferenceOption.CASCADE, onUpdate = ReferenceOption.CASCADE
    )
    override val primaryKey: PrimaryKey
        get() = PrimaryKey(arrayOf(noteId, fileId))
}

object NotificationTable : UuidTable("notification") {
    val noteId = reference(
        name = "note_id", refColumn = NoteTable.id,
        onDelete = ReferenceOption.CASCADE, onUpdate = ReferenceOption.CASCADE
    )
    val description = text("description")
    val createdAt = datetime("created_at").defaultExpression(CurrentDateTime)
    val isRead = bool("is_read").default(false)
}
