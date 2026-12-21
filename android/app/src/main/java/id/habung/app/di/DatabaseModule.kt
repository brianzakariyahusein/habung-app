package id.habung.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import id.habung.app.data.local.dao.OutboxDao
import id.habung.app.data.local.db.HabungDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): HabungDatabase =
        Room.databaseBuilder(context, HabungDatabase::class.java, "habung.db").build()

    @Provides
    fun provideOutboxDao(database: HabungDatabase): OutboxDao = database.outboxDao()
}
