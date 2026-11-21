package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.network.InvalidServerConfigException
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ServerConnectionFailureTest {

    @Test
    fun mapsConfigurationAndNetworkFailures() {
        assertEquals(
            ServerConnectionFailure.INVALID_CONFIG,
            InvalidServerConfigException("bad").toServerConnectionFailure(),
        )
        assertEquals(
            ServerConnectionFailure.UNREACHABLE,
            UnknownHostException("host").toServerConnectionFailure(),
        )
        assertEquals(
            ServerConnectionFailure.UNREACHABLE,
            ConnectException("refused").toServerConnectionFailure(),
        )
        assertEquals(
            ServerConnectionFailure.TIMEOUT,
            SocketTimeoutException("timeout").toServerConnectionFailure(),
        )
    }

    @Test
    fun mapsHttpParseAndUnknownFailures() {
        assertEquals(
            ServerConnectionFailure.HTTP,
            HttpException(Response.error<Any>(500, "".toResponseBody())).toServerConnectionFailure(),
        )
        assertEquals(
            ServerConnectionFailure.PARSE,
            SerializationException("bad json").toServerConnectionFailure(),
        )
        assertEquals(
            ServerConnectionFailure.INVALID_RESPONSE,
            InvalidComfyResponseException().toServerConnectionFailure(),
        )
        assertEquals(
            ServerConnectionFailure.UNKNOWN,
            IllegalStateException("other").toServerConnectionFailure(),
        )
    }
}
