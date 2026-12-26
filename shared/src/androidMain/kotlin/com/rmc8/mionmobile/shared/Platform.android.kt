package com.rmc8.mionmobile.shared

actual fun createPlatformStore(path: String): LibraryStore = AndroidLibraryStore(path)

actual fun createRssFetcher(userAgent: String): RssFetcher = AndroidRssFetcher(userAgent)

actual fun createPodcastDirectory(userAgent: String): PodcastDirectory = AndroidPodcastDirectory(userAgent)

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
