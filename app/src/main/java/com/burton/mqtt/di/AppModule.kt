package com.burton.mqtt.di

import com.burton.mqtt.data.api.MqttApi
import com.burton.mqtt.data.api.SessionInterceptor
import com.burton.mqtt.domain.EnrollPlug
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Singleton
class SignedOutBus @javax.inject.Inject constructor() {
    private val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val signedOut = events.asSharedFlow()
    fun emit() {
        events.tryEmit(Unit)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun okHttpClient(session: SessionInterceptor): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(session)
            .build()

    @Provides
    @Singleton
    fun enrollPlug(api: MqttApi): EnrollPlug = EnrollPlug(
        create = { name -> api.create(name) },
        delete = { id -> api.delete(id) },
        awaitOnline = { id -> api.awaitOnline(id) },
    )
}
