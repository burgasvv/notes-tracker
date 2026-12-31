package org.burgas.kafka

import io.ktor.server.application.Application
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

    launch(Dispatchers.Default) {
        val kafkaConsumer = KafkaConsumer<String, String>(KafkaConfig.consumerProperties())
        kafkaConsumer.subscribe(
            listOf(KafkaTopics.identityTopic.name(), KafkaTopics.noteTopic.name(), KafkaTopics.notificationTopic.name())
        )
        while (isActive) {
            kafkaConsumer.poll(Duration.ofMillis(10)).forEach { consumerRecord ->

                when(consumerRecord.topic()) {
                    KafkaTopics.identityTopic.name() -> {
                        val identityResponse = appJson.decodeFromString<IdentityResponse>(consumerRecord.value())
                        println("${consumerRecord.topic()} :: ${consumerRecord.key()} :: $identityResponse")
                    }
                    KafkaTopics.noteTopic.name() -> {
                        val noteResponse = appJson.decodeFromString<NoteResponse>(consumerRecord.value())
                        println("${consumerRecord.topic()} :: ${consumerRecord.key()} :: $noteResponse")
                    }
                    KafkaTopics.notificationTopic.name() -> {
                        val notificationResponse = appJson.decodeFromString<NotificationResponse>(consumerRecord.value())
                        println("${consumerRecord.topic()} :: ${consumerRecord.key()} :: $notificationResponse")
                    }
                }
            }
        }
    }
}