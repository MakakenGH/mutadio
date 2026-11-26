package app.mutadio.core.net

import okhttp3.Cache
import okhttp3.EventListener
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * One shared HTTP client for the directory. The 5 MB disk cache is retained
 * per plan, but directory calls send `CacheControl.FORCE_NETWORK` so it cannot
 * serve a stale body and hide the offline badge; the client's own TTL cache is
 * the only stale source. No interceptor logs request bodies or headers.
 *
 * [eventListener] is injectable for the debug-only host/path trace wired in
 * `AppGraph`; the default is OkHttp's no-op listener.
 */
object HttpFactory {

    const val CACHE_SIZE_BYTES: Long = 5L * 1024L * 1024L
    private const val TIMEOUT_SECONDS = 8L

    val client: OkHttpClient by lazy { create() }

    fun create(
        cacheDirectory: File = File(System.getProperty("java.io.tmpdir") ?: ".", "mutadio-http"),
        cacheSizeBytes: Long = CACHE_SIZE_BYTES,
        eventListener: EventListener = EventListener.NONE,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .cache(Cache(cacheDirectory, cacheSizeBytes))
        .eventListener(eventListener)
        .build()
}
