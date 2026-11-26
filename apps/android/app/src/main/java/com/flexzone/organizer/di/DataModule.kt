package com.flexzone.organizer.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.flexzone.organizer.data.connectivity.AndroidNetworkMonitor
import com.flexzone.organizer.data.local.FzoDatabase
import com.flexzone.organizer.data.local.FzoMigrations
import com.flexzone.organizer.data.local.OutboxDao
import com.flexzone.organizer.data.preferences.DataStoreSettingsRepository
import com.flexzone.organizer.data.sync.RoomSyncStatusRepository
import com.flexzone.organizer.domain.repository.NetworkMonitor
import com.flexzone.organizer.domain.repository.SettingsRepository
import com.flexzone.organizer.domain.repository.SyncStatusRepository
import com.flexzone.organizer.data.local.ChecklistDao
import com.flexzone.organizer.data.local.SharedImageDao
import com.flexzone.organizer.data.local.WorkScheduleDao
import com.flexzone.organizer.data.repository.FileSharedImageRepository
import com.flexzone.organizer.data.repository.RoomChecklistRepository
import com.flexzone.organizer.data.repository.RoomScheduleRepository
import com.flexzone.organizer.data.ocr.MlKitTextRecognizer
import com.flexzone.organizer.domain.ocr.TextRecognizer
import com.flexzone.organizer.domain.repository.ChecklistRepository
import com.flexzone.organizer.domain.repository.ScheduleRepository
import com.flexzone.organizer.domain.repository.SharedImageRepository
import java.time.Clock
import com.flexzone.organizer.data.local.WarehouseReferenceDao
import com.flexzone.organizer.data.repository.RoomReferenceRepository
import com.flexzone.organizer.data.security.KeystoreSecretCipher
import com.flexzone.organizer.data.security.SecretCipher
import com.flexzone.organizer.domain.repository.ReferenceRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FzoDatabase =
        Room.databaseBuilder(context, FzoDatabase::class.java, FzoDatabase.NAME)
            .addMigrations(*FzoMigrations.ALL)
            .build()

    @Provides
    fun provideOutboxDao(db: FzoDatabase): OutboxDao = db.outboxDao()

    @Provides
    fun provideWorkScheduleDao(db: FzoDatabase): WorkScheduleDao = db.workScheduleDao()

    @Provides
    fun provideChecklistDao(db: FzoDatabase): ChecklistDao = db.checklistDao()

    @Provides
    fun provideSharedImageDao(db: FzoDatabase): SharedImageDao = db.sharedImageDao()

    @Provides
    fun provideWarehouseReferenceDao(db: FzoDatabase): WarehouseReferenceDao = db.warehouseReferenceDao()

    @Provides
    fun provideStopsDao(db: FzoDatabase): com.flexzone.organizer.data.local.StopsDao = db.stopsDao()

    @Provides
    fun provideSecureNoteDao(db: FzoDatabase): com.flexzone.organizer.data.local.SecureNoteDao = db.secureNoteDao()

    /** Injected so tests can control "today" and timestamps. */
    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create {
            context.preferencesDataStoreFile(DataStoreSettingsRepository.FILE_NAME)
        }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindNetworkMonitor(impl: AndroidNetworkMonitor): NetworkMonitor

    @Binds
    @Singleton
    abstract fun bindSyncStatusRepository(impl: RoomSyncStatusRepository): SyncStatusRepository

    @Binds
    @Singleton
    abstract fun bindScheduleRepository(impl: RoomScheduleRepository): ScheduleRepository

    @Binds
    @Singleton
    abstract fun bindChecklistRepository(impl: RoomChecklistRepository): ChecklistRepository

    @Binds
    @Singleton
    abstract fun bindSharedImageRepository(impl: FileSharedImageRepository): SharedImageRepository

    @Binds
    @Singleton
    abstract fun bindTextRecognizer(impl: MlKitTextRecognizer): TextRecognizer

    @Binds
    @Singleton
    abstract fun bindReferenceRepository(impl: RoomReferenceRepository): ReferenceRepository

    @Binds
    abstract fun bindSecretCipher(impl: KeystoreSecretCipher): SecretCipher
}
