package org.burgas.kafka

import org.apache.kafka.clients.admin.NewTopic

object KafkaTopics {

    val identityTopic = NewTopic("identity-topic", 1, 1)
    val noteTopic = NewTopic("note-topic", 1, 1)
    val notificationTopic = NewTopic("notification-topic", 1, 1)
}