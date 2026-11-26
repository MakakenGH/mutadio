package app.mutadio.core.net

import com.google.common.truth.Truth.assertThat
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HttpFactoryTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `injected event listener receives the host and path`() {
        val server = MockWebServer().apply { start() }
        val client = HttpFactory.create(
            cacheDirectory = temporaryFolder.newFolder("http-cache"),
            eventListener = object : EventListener() {
                override fun callStart(call: Call) {
                    observed += "${call.request().url.host}${call.request().url.encodedPath}"
                }
            },
        )

        try {
            server.enqueue(MockResponse().setBody("ok"))
            client.newCall(
                Request.Builder().url(server.url("/json/stats")).build(),
            ).execute().use { response ->
                assertThat(response.body?.string()).isEqualTo("ok")
            }

            assertThat(observed)
                .containsExactly("${server.url("/").host}${"/json/stats"}")
        } finally {
            server.shutdown()
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    private val observed = mutableListOf<String>()
}
