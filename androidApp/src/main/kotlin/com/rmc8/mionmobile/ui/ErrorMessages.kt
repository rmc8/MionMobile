package com.rmc8.mionmobile.ui

import android.content.Context
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import org.json.JSONException
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import javax.net.ssl.SSLException

fun formatErrorMessage(context: Context, error: Throwable, fallbackRes: Int = R.string.error_unknown): String {
    if (error is MionException) {
        return when (error.code) {
            MionErrorCode.INVALID_FEED_URL -> context.getString(R.string.error_invalid_feed_url)
            MionErrorCode.EMPTY_SEARCH_QUERY -> context.getString(R.string.error_empty_search_query)
            MionErrorCode.CLEARTEXT_HTTP_BLOCKED -> context.getString(R.string.error_cleartext_http)
            MionErrorCode.NETWORK_ERROR -> context.getString(R.string.error_network)
            MionErrorCode.TIMEOUT -> context.getString(R.string.error_timeout)
            MionErrorCode.TLS_ERROR -> context.getString(R.string.error_tls)
            MionErrorCode.HTTP_ERROR -> {
                val status = error.httpStatus
                if (status != null) context.getString(R.string.error_http, status) else context.getString(fallbackRes)
            }

            MionErrorCode.PARSE_ERROR -> context.getString(R.string.error_parse)
            MionErrorCode.UNKNOWN -> context.getString(fallbackRes)
        }
    }

    val rawMessage = error.message.orEmpty()
    if (error is UnknownServiceException || rawMessage.contains("CLEARTEXT", ignoreCase = true)) {
        return context.getString(R.string.error_cleartext_http)
    }
    if (error is SocketTimeoutException) {
        return context.getString(R.string.error_timeout)
    }
    if (error is SSLException) {
        return context.getString(R.string.error_tls)
    }
    if (error is UnknownHostException || error is IOException) {
        return context.getString(R.string.error_network)
    }
    if (error is XmlPullParserException || error is JSONException) {
        return context.getString(R.string.error_parse)
    }
    return context.getString(fallbackRes)
}
