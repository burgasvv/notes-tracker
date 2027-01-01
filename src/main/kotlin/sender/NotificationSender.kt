package org.burgas.sender

import io.ktor.server.application.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.toKotlinLocalDateTime
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.burgas.broadcaster.NotificationBroadcaster
import org.burgas.dto.NotificationRequest
import org.burgas.kafka.KafkaTopics
import org.burgas.serialization.appJson
import org.burgas.service.NoteService
import org.burgas.service.NotificationService
import org.koin.ktor.ext.inject
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

fun Application.configureNotificationSender() {

    val noteService by inject<NoteService>()
    val notificationService by inject<NotificationService>()
    val broadcaster by inject<NotificationBroadcaster>()
    val kafkaProducer by inject<KafkaProducer<String, String>>()

    launch {
        while (isActive) {

            delay(1.seconds)

            try {
                val now = LocalDateTime.now().toKotlinLocalDateTime()
                noteService.findDueNotesWithoutNotification(now)
                    .forEach { noteResponse ->
                        val notificationRequest = NotificationRequest(
                            id = null,
                            noteId = noteResponse.id,
                            description = """
                                ${noteResponse.identity.firstname} ${noteResponse.identity.lastname} ${noteResponse.identity.patronymic}, 
                                у вас новое оповещение о заметке ${noteResponse.title}, в ${noteResponse.time}
                            """.trimIndent(),
                            isRead = false
                        )
                        val notificationResponse = notificationService.create(notificationRequest)
                        val producerRecord = ProducerRecord(
                            KafkaTopics.notificationTopic.name(), "create-notification", appJson.encodeToString(notificationResponse)
                        )
                        kafkaProducer.send(producerRecord)
                        broadcaster.emit(noteResponse.identity.id, notificationResponse)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Ошибка в цикле отправки оповещений", e)
            }
        }

        monitor.subscribe(ApplicationStopping) { kafkaProducer.close() }
    }
}
