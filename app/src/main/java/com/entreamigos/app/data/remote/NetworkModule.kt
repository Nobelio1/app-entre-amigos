package com.entreamigos.app.data.remote

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

object NetworkModule {

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    fun crearApi(
        baseUrl: String,
        registrarTrafico: Boolean,
        token: () -> String? = { null },
        onNoAutorizado: () -> Unit = {},
        segundosEspera: Long = 10
    ): EntreAmigosApi =
        crearRetrofit(baseUrl, crearOkHttp(registrarTrafico, token, onNoAutorizado, segundosEspera))
            .create(EntreAmigosApi::class.java)

    fun crearOkHttp(
        registrarTrafico: Boolean,
        token: () -> String? = { null },
        onNoAutorizado: () -> Unit = {},
        segundosEspera: Long = 10
    ): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(segundosEspera, TimeUnit.SECONDS)
            .writeTimeout(segundosEspera, TimeUnit.SECONDS)
            .addInterceptor(interceptorAutenticacion(token, onNoAutorizado))
            .apply {
                if (registrarTrafico) {
                    addInterceptor(
                        HttpLoggingInterceptor()
                            .setLevel(HttpLoggingInterceptor.Level.BODY)
                            .apply { redactHeader("Authorization") }
                    )
                }
            }
            .build()

    fun interceptorAutenticacion(token: () -> String?, onNoAutorizado: () -> Unit) = Interceptor { chain ->
        val actual = token()
        val peticion = if (actual != null) {
            chain.request().newBuilder().header("Authorization", "Bearer $actual").build()
        } else {
            chain.request()
        }
        val respuesta = chain.proceed(peticion)
        if (respuesta.code == 401 && actual != null) onNoAutorizado()
        respuesta
    }

    fun crearRetrofit(baseUrl: String, cliente: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(cliente)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
}
