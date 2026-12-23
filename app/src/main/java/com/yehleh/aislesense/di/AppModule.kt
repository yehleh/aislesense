package com.yehleh.aislesense.di

import android.content.Context
import androidx.room.Room
import com.yehleh.aislesense.BuildConfig
import com.yehleh.aislesense.data.db.AppDatabase
import com.yehleh.aislesense.data.db.Migrations
import com.yehleh.aislesense.data.db.SeedCallback
import com.yehleh.aislesense.feature.scan.GeminiConfig
import com.yehleh.aislesense.feature.scan.GeminiListImageParser
import com.yehleh.aislesense.feature.scan.ListImageParser
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addCallback(SeedCallback)
            .addMigrations(*Migrations.ALL)
            .build()

    @Provides
    fun provideGeminiConfig(): GeminiConfig =
        GeminiConfig(
            models = BuildConfig.GEMINI_MODELS.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    abstract fun bindListImageParser(impl: GeminiListImageParser): ListImageParser
}
