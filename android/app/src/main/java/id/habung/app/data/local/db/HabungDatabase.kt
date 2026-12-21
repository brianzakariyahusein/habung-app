package id.habung.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import id.habung.app.data.local.dao.OutboxDao
import id.habung.app.data.local.entity.OutboxEntity

/**
 * Room database placeholder.
 *
 * TODO(M12): add cached read-model entities/DAOs for accounts, categories,
 * transactions, budgets, savings, subscriptions, investments, chat drafts, etc. (TDD §8.2).
 */
@Database(
    entities = [OutboxEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class HabungDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao
}
