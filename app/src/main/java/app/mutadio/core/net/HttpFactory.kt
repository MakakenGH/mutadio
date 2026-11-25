package app.mutadio.core.net

import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * One shared HTTP client for the directory. The 5 MB disk cache keeps repeated
 * taxonomy and station requests cheap; no interceptor logs request bodies.
 */
object HttpFactory {

    const val CACHE_SIZE_BYTES: Long = 5L * 1024L * 1024L
    private const val TIMEOUT_SECONDS = 8L

    val client: OkHttpClient by lazy { create() }

    fun create(
        cacheDirectory: File = File(System.getProperty("java.io.tmpdir") ?: ".", "mutadio-http"),
        cacheSizeBytes: Long = CACHE_SIZE_BYTES,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .cache(Cache(cacheDirectory, cacheSizeBytes))
        .build()
}
