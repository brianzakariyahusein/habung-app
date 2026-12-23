package id.habung.app.`data`.local.dao

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import id.habung.app.`data`.local.entity.OutboxEntity
import javax.`annotation`.processing.Generated
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class OutboxDao_Impl(
  __db: RoomDatabase,
) : OutboxDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfOutboxEntity: EntityInsertAdapter<OutboxEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfOutboxEntity = object : EntityInsertAdapter<OutboxEntity>() {
      protected override fun createQuery(): String = "INSERT OR REPLACE INTO `outbox` (`id`,`entityType`,`payloadJson`,`clientMutationId`,`createdAtEpochMs`) VALUES (?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: OutboxEntity) {
        statement.bindText(1, entity.id)
        statement.bindText(2, entity.entityType)
        statement.bindText(3, entity.payloadJson)
        statement.bindText(4, entity.clientMutationId)
        statement.bindLong(5, entity.createdAtEpochMs)
      }
    }
  }

  public override suspend fun upsert(item: OutboxEntity): Unit = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfOutboxEntity.insert(_connection, item)
  }

  public override suspend fun getAll(): List<OutboxEntity> {
    val _sql: String = "SELECT * FROM outbox ORDER BY createdAtEpochMs ASC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfEntityType: Int = getColumnIndexOrThrow(_stmt, "entityType")
        val _columnIndexOfPayloadJson: Int = getColumnIndexOrThrow(_stmt, "payloadJson")
        val _columnIndexOfClientMutationId: Int = getColumnIndexOrThrow(_stmt, "clientMutationId")
        val _columnIndexOfCreatedAtEpochMs: Int = getColumnIndexOrThrow(_stmt, "createdAtEpochMs")
        val _result: MutableList<OutboxEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: OutboxEntity
          val _tmpId: String
          _tmpId = _stmt.getText(_columnIndexOfId)
          val _tmpEntityType: String
          _tmpEntityType = _stmt.getText(_columnIndexOfEntityType)
          val _tmpPayloadJson: String
          _tmpPayloadJson = _stmt.getText(_columnIndexOfPayloadJson)
          val _tmpClientMutationId: String
          _tmpClientMutationId = _stmt.getText(_columnIndexOfClientMutationId)
          val _tmpCreatedAtEpochMs: Long
          _tmpCreatedAtEpochMs = _stmt.getLong(_columnIndexOfCreatedAtEpochMs)
          _item = OutboxEntity(_tmpId,_tmpEntityType,_tmpPayloadJson,_tmpClientMutationId,_tmpCreatedAtEpochMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun delete(id: String) {
    val _sql: String = "DELETE FROM outbox WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, id)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
