package org.burgas.kafka

import io.ktor.server.application.Application
import io.ktor.server.application.log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.burgas.dto.IdentityResponse
import org.burgas.dto.NoteResponse
import org.burgas.dto.NotificationResponse
import org.burgas.serialization.appJson
import java.time.Duration

fun Application.configureKafkaConsumer() {

    launch(Dispatchers.IO.limitedParallelism(1)) {
        val kafkaConsumer = KafkaConsumer<String, String>(KafkaConfig.consumerProperties())
        kafkaConsumer.use { consumer ->
            consumer.subscribe(
                listOf(KafkaTopics.identityTopic.name(), KafkaTopics.noteTopic.name(), KafkaTopics.notificationTopic.name())
            )
            while (isActive) {
                consumer.poll(Duration.ofMillis(200)).forEach { consumerRecord ->
                    runCatching {
                        when (consumerRecord.topic()) {
                            KafkaTopics.identityTopic.name() -> {
                                val identityResponse = appJson.decodeFromString<IdentityResponse>(consumerRecord.value())
                                log.info("${consumerRecord.topic()} :: ${consumerRecord.key()} :: $identityResponse")
                            }

                            KafkaTopics.noteTopic.name() -> {
                                val noteResponse = appJson.decodeFromString<NoteResponse>(consumerRecord.value())
                                log.info("${consumerRecord.topic()} :: ${consumerRecord.key()} :: $noteResponse")
                            }

                            KafkaTopics.notificationTopic.name() -> {
                                val notificationResponse = appJson.decodeFromString<NotificationResponse>(consumerRecord.value())
                                log.info("${consumerRecord.topic()} :: ${consumerRecord.key()} :: $notificationResponse")
                            }
                        }
                    }.onFailure { ex ->
                        log.error("Ошибка обработки сообщения из топика ${consumerRecord.topic()}", ex)
                    }
                }
            }
        }
    }
}
