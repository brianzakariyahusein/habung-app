package id.habung.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Outbox entry for offline-first mutations (TDD §8.2).
 * TODO(M12): add sync status/retry metadata as needed.
 */
@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val payloadJson: String,
    val clientMutationId: String,
    val createdAtEpochMs: Long,
)
