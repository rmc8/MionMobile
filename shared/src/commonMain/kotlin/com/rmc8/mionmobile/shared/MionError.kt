package com.rmc8.mionmobile.shared

enum class MionErrorCode {
    INVALID_FEED_URL,
    EMPTY_SEARCH_QUERY,
    CLEARTEXT_HTTP_BLOCKED,
    NETWORK_ERROR,
    TIMEOUT,
    TLS_ERROR,
    HTTP_ERROR,
    PARSE_ERROR,
    UNKNOWN,
}

class MionException(
    val code: MionErrorCode,
    val httpStatus: Int? = null,
    cause: Throwable? = null,
) : Exception(
    if (httpStatus != null) "${code.name}:$httpStatus" else code.name,
    cause,
)
