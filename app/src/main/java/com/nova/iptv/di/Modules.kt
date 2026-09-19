package com.nova.iptv.di

import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import com.nova.iptv.BuildConfig
import com.nova.iptv.core.perf.CoilConfig
import com.nova.iptv.data.epg.EpgRepository
import com.nova.iptv.data.epg.EpgRepositoryImpl
import com.nova.iptv.data.billing.BillingGateway
import com.nova.iptv.data.billing.DisabledBillingGateway
import com.nova.iptv.data.billing.MonetizationConfig
import com.nova.iptv.data.billing.RevenueCatBillingGateway
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.playlist.PlaylistRepositoryImpl
import com.nova.iptv.data.remote.ItunesApi
import com.nova.iptv.data.remote.OmdbApi
import com.nova.iptv.data.remote.OpenSubtitlesApi
import com.nova.iptv.data.remote.TmdbApi
import com.nova.iptv.data.remote.TvMazeApi
import com.nova.iptv.data.remote.WikipediaApi
import com.nova.iptv.data.remote.XtreamApi
import com.nova.iptv.data.remote.XtreamCompatibilityInterceptor
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import com.nova.iptv.domain.monetization.FeatureAccessPolicy

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
        passwordVault: PasswordVault,
    ): NovaDatabase =
        Room.databaseBuilder(context, NovaDatabase::class.java, "nova.db")
            .addMigrations(
                NovaDatabase.MIGRATION_1_2,
                NovaDatabase.MIGRATION_2_3,
                NovaDatabase.MIGRATION_3_4,
                NovaDatabase.MIGRATION_4_5,
                NovaDatabase.MIGRATION_5_6,
                NovaDatabase.migration6To7 { playlistId, password ->
                    check(
                        passwordVault.preserveLegacyPasswordForMigration(playlistId, password),
                    ) { "Credential migration storage is unavailable" }
                },
                NovaDatabase.MIGRATION_7_8,
                NovaDatabase.MIGRATION_8_9,
                NovaDatabase.MIGRATION_9_10,
                NovaDatabase.MIGRATION_10_11,
                NovaDatabase.MIGRATION_11_12,
                NovaDatabase.MIGRATION_12_13,
                NovaDatabase.MIGRATION_13_14,
                NovaDatabase.MIGRATION_14_15,
                NovaDatabase.MIGRATION_15_16,
                NovaDatabase.MIGRATION_16_17,
            )
            .build()
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun moshi(): Moshi = Moshi.Builder()
        .add(com.nova.iptv.data.remote.XtreamFlexibleStringAdapter())
        .add(com.nova.iptv.data.remote.XtreamLooseMapAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun okHttp(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request()
                val b = req.newBuilder()
                if (req.header("User-Agent") == null) {
                    b.header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 12; SHIELD Android TV) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36",
                    )
                }
                chain.proceed(b.build())
            }
            .addInterceptor(XtreamCompatibilityInterceptor())
            .build()
    }

    @Provides
    @Singleton
    fun xtreamApi(client: OkHttpClient, moshi: Moshi): XtreamApi =
        Retrofit.Builder()
            .baseUrl("https://invalid.invalid/") // overridden by @Url
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
            .create(XtreamApi::class.java)

    @Provides
    @Singleton
    fun tmdbApi(client: OkHttpClient, moshi: Moshi): TmdbApi =
        Retrofit.Builder()
            .baseUrl("https://api.themoviedb.org/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TmdbApi::class.java)

    @Provides
    @Singleton
    fun itunesApi(client: OkHttpClient, moshi: Moshi): ItunesApi =
        Retrofit.Builder()
            .baseUrl("https://itunes.apple.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
            .create(ItunesApi::class.java)

    @Provides
    @Singleton
    fun tvMazeApi(client: OkHttpClient, moshi: Moshi): TvMazeApi =
        Retrofit.Builder()
            .baseUrl("https://api.tvmaze.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
            .create(TvMazeApi::class.java)

    @Provides
    @Singleton
    fun omdbApi(client: OkHttpClient, moshi: Moshi): OmdbApi =
        Retrofit.Builder()
            .baseUrl("https://www.omdbapi.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
            .create(OmdbApi::class.java)

    @Provides
    @Singleton
    fun openSubtitlesApi(client: OkHttpClient, moshi: Moshi): OpenSubtitlesApi =
        Retrofit.Builder()
            .baseUrl("https://api.opensubtitles.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
            .create(OpenSubtitlesApi::class.java)

    @Provides
    @Singleton
    fun wikipediaApi(client: OkHttpClient, moshi: Moshi): WikipediaApi =
        Retrofit.Builder()
            .baseUrl("https://en.wikipedia.org/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
            .create(WikipediaApi::class.java)

    @Provides
    @Singleton
    fun imageLoader(@ApplicationContext context: Context, client: OkHttpClient): ImageLoader =
        CoilConfig.create(context, client)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun playlists(impl: PlaylistRepositoryImpl): PlaylistRepository

    @Binds
    @Singleton
    abstract fun playlistCatalog(impl: PlaylistRepositoryImpl): com.nova.iptv.domain.contract.PlaylistCatalog

    @Binds
    @Singleton
    abstract fun epg(impl: EpgRepositoryImpl): EpgRepository

    @Binds
    @Singleton
    abstract fun epgCatalog(impl: EpgRepositoryImpl): com.nova.iptv.domain.contract.EpgCatalog

    @Binds
    @Singleton
    abstract fun settingsAccess(impl: com.nova.iptv.data.local.SettingsRepository): com.nova.iptv.domain.contract.SettingsAccess

    @Binds
    @Singleton
    abstract fun credentialStore(impl: com.nova.iptv.data.local.PasswordVault): com.nova.iptv.domain.contract.CredentialStore

    @Binds
    @Singleton
    abstract fun recordingScheduler(impl: com.nova.iptv.data.recordings.RecordingRepository): com.nova.iptv.domain.contract.RecordingScheduler

    @Binds
    @Singleton
    abstract fun playbackSession(impl: com.nova.iptv.data.player.Media3PlaybackAdapter): com.nova.iptv.domain.contract.PlaybackSession

    @Binds
    @Singleton
    abstract fun playbackController(impl: com.nova.iptv.data.player.Media3PlaybackAdapter): com.nova.iptv.domain.contract.PlaybackController

    @Binds
    @Singleton
    abstract fun catalogSearch(impl: PlaylistRepositoryImpl): com.nova.iptv.domain.contract.CatalogSearch

    @Binds
    @Singleton
    abstract fun providerSourceAccess(impl: com.nova.iptv.data.remote.ProviderSourceAdapter): com.nova.iptv.domain.contract.ProviderSourceAccess
}

@Module
@InstallIn(SingletonComponent::class)
object MonetizationModule {
    @Provides
    @Singleton
    fun monetizationConfig(): MonetizationConfig = MonetizationConfig(
        enforcementEnabled = BuildConfig.MONETIZATION_ENFORCEMENT_ENABLED,
        revenueCatGoogleApiKey = BuildConfig.REVENUECAT_GOOGLE_API_KEY,
        premiumEntitlementId = BuildConfig.PREMIUM_ENTITLEMENT_ID,
    )

    @Provides
    @Singleton
    fun featureAccessPolicy(config: MonetizationConfig): FeatureAccessPolicy =
        FeatureAccessPolicy(config.enforcementEnabled)

    @Provides
    @Singleton
    fun billingGateway(
        @ApplicationContext context: Context,
        config: MonetizationConfig,
    ): BillingGateway = if (config.revenueCatConfigured) {
        RevenueCatBillingGateway(context, config)
    } else {
        DisabledBillingGateway()
    }

    @Provides
    @Singleton
    fun entitlementAccess(gateway: BillingGateway): com.nova.iptv.domain.contract.EntitlementAccess = gateway
}
