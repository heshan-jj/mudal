package com.mudal.tracker.di

import com.mudal.tracker.data.service.GeminiLlmServiceImpl
import com.mudal.tracker.domain.service.LlmService
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LlmModule {
    
    @Binds
    @Singleton
    abstract fun bindLlmService(
        geminiLlmServiceImpl: GeminiLlmServiceImpl
    ): LlmService
}