package com.rmc8.mionmobile.shared

data class NetworkOptions(
    val allowSelfSignedCerts: Boolean = false,
    val userAgent: String = "MionMobile",
    val customHeaders: Map<String, String> = emptyMap(),
    val proxyUrl: String = "",
)
