package org.burgas.koin

import io.ktor.server.application.*
import org.burgas.broadcaster.NotificationBroadcaster
import org.burgas.service.FileService
import org.burgas.service.IdentityService
import org.burgas.service.ImageService
import org.burgas.service.NoteService
import org.burgas.service.NotificationService
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin

fun Application.configureKoin() {

    val module = module {
        singleOf(::ImageService)
        singleOf(::FileService)
        single { IdentityService(imageService = get<ImageService>()) }
        single { NoteService(imageService = get<ImageService>(), fileService = get<FileService>()) }
        singleOf(::NotificationService)
        singleOf(::NotificationBroadcaster)
    }

    install(Koin) {
        modules(module)
    }
}