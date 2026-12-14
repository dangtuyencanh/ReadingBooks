package io.github.dangtuyencanh.readingbooks.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.dangtuyencanh.readingbooks.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(CrossHostSafeRedirectInterceptor())

        if (BuildConfig.DEBUG) {
            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
                redactHeader("x-goog-api-key")
                redactHeader("api-key")
            }
            builder.addInterceptor(logger)
        }
        return builder.build()
    }
}

/**
 * Handles HTTP 3xx redirects safely while stripping sensitive auth headers and API key query params
 * whenever a redirect crosses to a different host.
 */
private class CrossHostSafeRedirectInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var currentRequest = chain.request()
        var response = chain.proceed(currentRequest)
        var redirectCount = 0

        while (response.code in setOf(301, 302, 303, 307, 308) && redirectCount < 5) {
            val location = response.header("Location") ?: break
            val resolvedUrl = currentRequest.url.resolve(location) ?: break
            val sameHost = resolvedUrl.host.equals(currentRequest.url.host, ignoreCase = true)

            response.close()
            redirectCount++

            val targetUrl = if (sameHost) {
                resolvedUrl
            } else {
                // Strip API key query parameter if redirected to a third-party host
                resolvedUrl.newBuilder().removeAllQueryParameters("key").build()
            }

            val nextBuilder = currentRequest.newBuilder().url(targetUrl)
            if (!sameHost) {
                nextBuilder.removeHeader("Authorization")
                nextBuilder.removeHeader("x-goog-api-key")
                nextBuilder.removeHeader("api-key")
            }
            if (response.code == 303 || (response.code in setOf(301, 302) && currentRequest.method != "GET")) {
                nextBuilder.method("GET", null)
            }
            currentRequest = nextBuilder.build()
            response = chain.proceed(currentRequest)
        }
        return response
    }
}
