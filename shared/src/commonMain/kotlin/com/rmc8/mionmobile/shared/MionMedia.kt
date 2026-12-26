package com.rmc8.mionmobile.shared

fun buildMionMediaUrl(baseUrl: String, remoteEpisodeId: Long): String? {
    val normalized = baseUrl.trim().trimEnd('/')
    if (normalized.startsWith("http://").not() && normalized.startsWith("https://").not()) return null
    if (remoteEpisodeId <= 0L) return null
    return "$normalized/media/episodes/$remoteEpisodeId"
}
