package co.bitfuse.roamready.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * THE OUTBOX (7A): every change the traveller made that the server hasn't
 * accepted yet, as the OPERATION the API expects, in the order it happened.
 *
 *   seq  opId      type          entityId  payload
 *   1    6f1c…     CREATE_TRIP   9b2e…     {"opId":"6f1c…","type":"CREATE_TRIP","tripId":"9b2e…",...}
 *   2    a83d…     ADD_STOP      c41a…     {"opId":"a83d…","type":"ADD_STOP","stopId":"c41a…",...}
 *
 * WHY STORE OPERATIONS (not "trip 9b2e changed")? The server merges
 * OPERATIONS: two phones that rename a trip and tick a stop offline both
 * survive, because each operation touches one field. The opId is made ONCE,
 * here, so a push retried after a timeout is recognized by the server and
 * not applied twice (it answers the stored result).
 *
 * Written in the SAME transaction as the change itself (LocalWriter): never a
 * change without its operation, or the other way round. Deleted when the
 * server answers APPLIED or REJECTED.
 *
 * entityId: the trip / stop / place the operation is about (Sync Center, tests).
 */
@Entity(
    tableName = "pending_operations",
    indices = [Index(value = ["opId"], unique = true)],
)
data class PendingOperationEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val opId: String,
    val type: String,
    val entityId: String,
    /** The operation's JSON, exactly as it will be pushed. */
    val payload: String,
    val createdAt: Long,
)
