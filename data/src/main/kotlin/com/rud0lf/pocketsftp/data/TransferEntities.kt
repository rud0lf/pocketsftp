package com.rud0lf.pocketsftp.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transfer_job")
data class TransferJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val profileId: Long,
    val direction: String,
    val destinationFsId: String,
    val destinationId: String,
    val defaultConflictChoice: String?,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "transfer_item")
data class TransferItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val jobId: Long,
    val sourceFsId: String,
    val sourceId: String,
    val destFsId: String,
    val destDirId: String,
    val destName: String,
    val size: Long?,
    val modifiedAtEpochMs: Long?,
    val bytesDone: Long,
    val resumeToken: String?,
    val state: String,
    val errorKind: String?,
    val errorCode: String?,
    val errorDetail: String?,
    val attempts: Int,
    val choice: String?,
    val orderIndex: Int,
)

@Dao
interface TransferDao {
    @Query("SELECT * FROM transfer_job ORDER BY createdAtEpochMs DESC, id DESC")
    fun observeJobs(): Flow<List<TransferJobEntity>>

    @Query("SELECT * FROM transfer_job WHERE id = :id LIMIT 1")
    suspend fun getJob(id: Long): TransferJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: TransferJobEntity): Long

    @Query("UPDATE transfer_job SET defaultConflictChoice = :choice WHERE id = :jobId")
    suspend fun updateJobDefaultChoice(jobId: Long, choice: String)

    @Query("SELECT * FROM transfer_item ORDER BY jobId DESC, orderIndex ASC, id ASC")
    fun observeAllItems(): Flow<List<TransferItemEntity>>

    @Query("SELECT * FROM transfer_item WHERE jobId = :jobId ORDER BY orderIndex ASC, id ASC")
    fun observeItemsForJob(jobId: Long): Flow<List<TransferItemEntity>>

    @Query("SELECT * FROM transfer_item WHERE jobId = :jobId ORDER BY orderIndex ASC, id ASC")
    suspend fun getItemsForJob(jobId: Long): List<TransferItemEntity>

    @Query("SELECT * FROM transfer_item WHERE id = :id LIMIT 1")
    suspend fun getItem(id: Long): TransferItemEntity?

    @Query("SELECT * FROM transfer_item WHERE state = :state ORDER BY id ASC")
    suspend fun getItemsByState(state: String): List<TransferItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<TransferItemEntity>)

    @Update
    suspend fun updateItem(item: TransferItemEntity)

    @Query("DELETE FROM transfer_item WHERE state IN ('DONE', 'SKIPPED', 'FAILED', 'CANCELLED')")
    suspend fun deleteFinishedItems()

    @Query("DELETE FROM transfer_job WHERE id NOT IN (SELECT DISTINCT jobId FROM transfer_item)")
    suspend fun deleteOrphanJobs()
}

/**
 * Explicit migration from v1 to v2 adding persistent transfer_job and transfer_item tables.
 * No destructive fallback (CROSS-CUTTING.md).
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `transfer_job` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `profileId` INTEGER NOT NULL,
                `direction` TEXT NOT NULL,
                `destinationFsId` TEXT NOT NULL,
                `destinationId` TEXT NOT NULL,
                `defaultConflictChoice` TEXT,
                `createdAtEpochMs` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `transfer_item` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `jobId` INTEGER NOT NULL,
                `sourceFsId` TEXT NOT NULL,
                `sourceId` TEXT NOT NULL,
                `destFsId` TEXT NOT NULL,
                `destDirId` TEXT NOT NULL,
                `destName` TEXT NOT NULL,
                `size` INTEGER,
                `modifiedAtEpochMs` INTEGER,
                `bytesDone` INTEGER NOT NULL,
                `resumeToken` TEXT,
                `state` TEXT NOT NULL,
                `errorKind` TEXT,
                `errorCode` TEXT,
                `errorDetail` TEXT,
                `attempts` INTEGER NOT NULL,
                `choice` TEXT,
                `orderIndex` INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}
