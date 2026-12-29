package app.cliptiffin.fakes

import java.util.concurrent.CopyOnWriteArrayList
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/** Sends every request to the test server, after production code has checked its address. [asked] holds the real addresses. */
class RouteToMockServer(private val server: MockWebServer) : Interceptor {
    val asked = CopyOnWriteArrayList<HttpUrl>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        asked += request.url
        val here = server.url("/")
        val url = request.url.newBuilder().scheme(here.scheme).host(here.host).port(here.port).build()
        return chain.proceed(request.newBuilder().url(url).header("X-Asked", request.url.toString()).build())
    }
}
