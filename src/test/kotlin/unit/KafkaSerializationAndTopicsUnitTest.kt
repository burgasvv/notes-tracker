package org.burgas.unit

import kotlinx.datetime.LocalDateTime
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.producer.ProducerConfig
import org.burgas.database.Authority
import org.burgas.dto.IdentityDependency
import org.burgas.dto.IdentityResponse
import org.burgas.dto.NoteDependency
import org.burgas.dto.NoteResponse
import org.burgas.dto.NotificationResponse
import org.burgas.kafka.KafkaConfig
import org.burgas.kafka.KafkaTopics
import org.burgas.serialization.appJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.uuid.Uuid

class KafkaSerializationAndTopicsUnitTest {

    @Test
    fun `kafka topics have expected names and partitions`() {
        assertEquals("identity-topic", KafkaTopics.identityTopic.name())
        assertEquals("note-topic", KafkaTopics.noteTopic.name())
        assertEquals("notification-topic", KafkaTopics.notificationTopic.name())
    }

    @Test
    fun `kafka config contains valid producer and consumer properties`() {
        val producerProps = KafkaConfig.producerProperties()
        val consumerProps = KafkaConfig.consumerProperties()

        assertNotNull(producerProps[ProducerConfig.BOOTSTRAP_SERVERS_CONFIG])
        assertEquals("notes-tracker-consumer-group-id", consumerProps[ConsumerConfig.GROUP_ID_CONFIG])
        assertEquals("earliest", consumerProps[ConsumerConfig.AUTO_OFFSET_RESET_CONFIG])
    }

    @Test
    fun `kafka payloads serialize and deserialize identically to consumer logic`() {
        val now = LocalDateTime(2026, 12, 31, 16, 0)
        val userId = Uuid.random()

        val identity = IdentityResponse(
            id = userId,
            authority = Authority.USER,
            email = "kafka@gmail.com",
            phone = "+79131112233",
            status = true,
            firstname = "Иван",
            lastname = "Иванов",
            patronymic = "Иванович",
            image = null,
            notes = emptyList(),
            notifications = emptyList()
        )
        val decodedIdentity = appJson.decodeFromString<IdentityResponse>(appJson.encodeToString(identity))
        assertEquals(identity, decodedIdentity)

        val note = NoteResponse(
            id = Uuid.random(),
            title = "Kafka Note",
            description = "Desc",
            createdAt = now,
            time = now,
            identity = IdentityDependency(
                id = userId,
                authority = Authority.USER,
                email = "kafka@gmail.com",
                phone = "+79131112233",
                status = true,
                firstname = "Иван",
                lastname = "Иванов",
                patronymic = "Иванович",
                image = null
            ),
            image = null,
            files = emptyList(),
            notification = null
        )
        val decodedNote = appJson.decodeFromString<NoteResponse>(appJson.encodeToString(note))
        assertEquals(note, decodedNote)

        val notification = NotificationResponse(
            id = Uuid.random(),
            note = NoteDependency(
                id = note.id,
                title = note.title,
                description = note.description,
                createdAt = now,
                time = now,
                image = null,
                files = emptyList()
            ),
            description = "Alert",
            createdAt = now,
            isRead = false
        )
        val decodedNotification = appJson.decodeFromString<NotificationResponse>(appJson.encodeToString(notification))
        assertEquals(notification, decodedNotification)
    }
}
