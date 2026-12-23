package com.antonchuraev.homesearchchecklist.feature.user.data.remote

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException

sealed interface DeskWidgetHttpReply {
    data class Answer(val status: Int, val body: String) : DeskWidgetHttpReply

    /** Offline, DNS, TLS, a timeout, or a connection that broke before the whole answer arrived. */
    data object NoAnswer : DeskWidgetHttpReply
}

/**
 * The network end of the `desk_widget` function: it posts a ready body and hands back what came, unread. What the
 * answers mean belongs to `feature/home`; this module holds the calls to Cloud Functions and has ktor.
 */
fun interface DeskWidgetTransport {
    /** Never throws except for `CancellationException`. */
    suspend fun post(body: String): DeskWidgetHttpReply
}

class DeskWidgetTransportImpl(
    private val logger: AppLogger,
    private val endpointUrl: String = DEFAULT_ENDPOINT_URL,
) : DeskWidgetTransport {

    private val httpClient = HttpClient {
        install(HttpTimeout) {
            // Longer than the function's own 60 s limit: giving up first would leave a paid answer unread.
            requestTimeoutMillis = 75_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 75_000
        }
    }

    override suspend fun post(body: String): DeskWidgetHttpReply = try {
        val response = httpClient.post(endpointUrl) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        DeskWidgetHttpReply.Answer(response.status.value, response.bodyAsText())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        // The type only: a message of the HTTP client may quote the request, which holds the user's words.
        logger.warning(TAG, "desk_widget: no answer (${e::class.simpleName})")
        DeskWidgetHttpReply.NoAnswer
    }

    private companion object {
        const val TAG = "DeskWidgetApi"
        const val DEFAULT_ENDPOINT_URL = "https://us-central1-aichecklists-40230.cloudfunctions.net/desk_widget"
    }
}
