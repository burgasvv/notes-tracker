package org.burgas.integrational

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.datetime.toKotlinLocalDateTime
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.burgas.database.Authority
import org.burgas.dto.IdentityResponse
import org.burgas.dto.NoteRequest
import org.burgas.dto.NoteResponse
import org.burgas.kafka.KafkaConfig
import org.burgas.kafka.KafkaTopics
import org.burgas.serialization.appJson
import java.time.Duration
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.uuid.Uuid

class KafkaIntegrationTest : IntegrationTestBase() {

    @Test
    fun `creating identity and note publishes events to kafka topics`() = runIntegrationTest {
        val client = buildTestClient()

        // Отдельный тестовый консьюмер с уникальной group.id, чтобы не мешать основному консьюмеру приложения
        val testProps = KafkaConfig.consumerProperties().apply {
            put(ConsumerConfig.GROUP_ID_CONFIG, "test-group-${Uuid.random()}")
            put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest")
        }

        KafkaConsumer<String, String>(testProps).use { consumer ->
            consumer.subscribe(listOf(KafkaTopics.identityTopic.name(), KafkaTopics.noteTopic.name()))
            // Первичный poll для назначения партиций до отправки сообщений
            consumer.poll(Duration.ofMillis(500))

            // 1. Создаём пользователя -> должно уйти событие в identity-topic
            val (user, _) = client.registerAndLogin(Authority.USER)

            // 2. Создаём заметку -> должно уйти событие в note-topic
            val noteTime = LocalDateTime.now().plusHours(2).toKotlinLocalDateTime()
            val note = client.post("/api/v1/notes/create") {
                contentType(ContentType.Application.Json)
                setBody(NoteRequest(null, "Kafka Test Note", "Проверка топиков", noteTime, user.id))
            }.body<NoteResponse>()

            // Вычитываем оба события из Kafka (таймаут до 5 секунд)
            var receivedIdentity: IdentityResponse? = null
            var receivedNote: NoteResponse? = null
            val deadline = System.currentTimeMillis() + 5000

            while (System.currentTimeMillis() < deadline && (receivedIdentity == null || receivedNote == null)) {
                val records = consumer.poll(Duration.ofMillis(200))
                for (record in records) {
                    when (record.topic()) {
                        KafkaTopics.identityTopic.name() -> {
                            val parsed = appJson.decodeFromString<IdentityResponse>(record.value())
                            if (parsed.id == user.id) {
                                assertEquals("create-identity", record.key())
                                receivedIdentity = parsed
                            }
                        }
                        KafkaTopics.noteTopic.name() -> {
                            val parsed = appJson.decodeFromString<NoteResponse>(record.value())
                            if (parsed.id == note.id) {
                                assertEquals("create-note", record.key())
                                receivedNote = parsed
                            }
                        }
                    }
                }
            }

            assertNotNull(receivedIdentity, "Событие create-identity не получено из Kafka")
            assertNotNull(receivedNote, "Событие create-note не получено из Kafka")
        }
    }
}
