package com.rmc8.mionmobile.shared

actual fun createPlatformStore(path: String): LibraryStore = AndroidLibraryStore(path)

actual fun createRssFetcher(): RssFetcher = AndroidRssFetcher()

actual fun createPodcastDirectory(): PodcastDirectory = AndroidPodcastDirectory()

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
