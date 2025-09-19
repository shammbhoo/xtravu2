package com.mob.xtravu2.di

import com.mob.xtravu2.data.manager.UpdateManager
import com.mob.xtravu2.data.service.UpdateCheckerService
import com.mob.xtravu2.data.service.UpdateDownloadService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UpdateModule {
    
    @Provides
    @Singleton
    fun provideUpdateCheckerService(): UpdateCheckerService {
        return UpdateCheckerService()
    }
    
    @Provides
    @Singleton
    fun provideUpdateDownloadService(): UpdateDownloadService {
        return UpdateDownloadService()
    }
    
    @Provides
    @Singleton
    fun provideUpdateManager(
        updateCheckerService: UpdateCheckerService,
        updateDownloadService: UpdateDownloadService
    ): UpdateManager {
        return UpdateManager(updateCheckerService, updateDownloadService)
    }
}

