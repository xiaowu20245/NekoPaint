package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.network.InvalidServerConfigException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 服务器连接失败的领域分类。
 *
 * 网络/序列化异常属于 data 层细节，由本模块统一归类；
 * feature 只依赖该枚举，避免直接 import Retrofit/OkHttp。
 */
enum class ServerConnectionFailure {
    INVALID_CONFIG,
    UNREACHABLE,
    TIMEOUT,
    HTTP,
    PARSE,
    INVALID_RESPONSE,
    UNKNOWN,
}

fun Throwable.toServerConnectionFailure(): ServerConnectionFailure = when (this) {
    is InvalidServerConfigException -> ServerConnectionFailure.INVALID_CONFIG
    is UnknownHostException,
    is ConnectException,
    is NoRouteToHostException,
    -> ServerConnectionFailure.UNREACHABLE

    is SocketTimeoutException -> ServerConnectionFailure.TIMEOUT
    is HttpException -> ServerConnectionFailure.HTTP
    is SerializationException -> ServerConnectionFailure.PARSE
    is InvalidComfyResponseException -> ServerConnectionFailure.INVALID_RESPONSE
    else -> ServerConnectionFailure.UNKNOWN
}
