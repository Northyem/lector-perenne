package eu.kanade.tachiyomi.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Catches any uncaught non-IO exception from later in the OkHttp interceptor chain
 * and rethrows it as a non-fatal [IOException], matching Mihon/Tachiyomi's default client.
 *
 * Keiyoushi extensions require this class to be present as the first interceptor in `NetworkHelper.client`.
 */
class UncaughtExceptionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        return try {
            chain.proceed(chain.request())
        } catch (e: Exception) {
            if (e is IOException) {
                throw e
            } else {
                throw IOException(e)
            }
        }
    }
}
