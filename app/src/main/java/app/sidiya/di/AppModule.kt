package app.sidiya.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import app.sidiya.data.db.AppDatabase
import app.sidiya.data.db.DefaultCategories
import app.sidiya.parsing.KeywordLists
import app.sidiya.parsing.TransactionParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "sidiya.db")
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) = DefaultCategories.insertAll(db)
            })
            .addMigrations(*AppDatabase.MIGRATIONS)
            .build()

    @Provides fun sourceAppDao(db: AppDatabase) = db.sourceAppDao()
    @Provides fun rawNotificationDao(db: AppDatabase) = db.rawNotificationDao()
    @Provides fun transactionDao(db: AppDatabase) = db.transactionDao()
    @Provides fun categoryDao(db: AppDatabase) = db.categoryDao()
    @Provides fun labelEventDao(db: AppDatabase) = db.labelEventDao()
    @Provides fun captureGapDao(db: AppDatabase) = db.captureGapDao()

    @Provides @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides @Singleton
    fun parser(): TransactionParser = TransactionParser(KeywordLists.load())
}
