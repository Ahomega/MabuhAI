package com.example.thesis

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

data class ECGUploadRequest(
    @SerializedName("user_id") val userId: String,
    @SerializedName("session_id") val sessionId: String,
    @SerializedName("fs") val fs: Int,
    @SerializedName("values") val values: List<Int>
)

data class ECGUploadResponse(
    val status: String,
    val message: String?
)

interface ECGService {
    @POST("predict")
    suspend fun uploadECG(@Body request: ECGUploadRequest): ECGUploadResponse
}

object NetworkModule {
    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(logging)
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private var _ecgService: ECGService? = null
    val ecgService: ECGService
        get() {
            if (_ecgService == null) {
                _ecgService = createService()
            }
            return _ecgService!!
        }

    fun refreshService() {
        _ecgService = createService()
    }

    private fun createService(): ECGService {
        return Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ECGService::class.java)
    }
}
