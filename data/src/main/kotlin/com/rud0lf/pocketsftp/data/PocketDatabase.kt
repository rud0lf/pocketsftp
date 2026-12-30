package com.rud0lf.pocketsftp.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "server_profile")
data class ServerProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val username: String,
    val authKind: String,
    val passwordSecretId: String?,
    val privateKeySecretId: String?,
    val startFolder: String?,
    val rememberPassword: Boolean,
)

@Entity(tableName = "server_identity", primaryKeys = ["host", "port"])
data class ServerIdentityEntity(
    val host: String,
    val port: Int,
    val algorithm: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val publicKeyBytes: ByteArray,
    val sha256Fingerprint: String,
    val trustedAtEpochMs: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ServerIdentityEntity) return false
        return host == other.host &&
            port == other.port &&
            algorithm == other.algorithm &&
            publicKeyBytes.contentEquals(other.publicKeyBytes) &&
            sha256Fingerprint == other.sha256Fingerprint &&
            trustedAtEpochMs == other.trustedAtEpochMs
    }

    override fun hashCode(): Int {
        var result = host.hashCode()
        result = 31 * result + port
        result = 31 * result + algorithm.hashCode()
        result = 31 * result + publicKeyBytes.contentHashCode()
        result = 31 * result + sha256Fingerprint.hashCode()
        result = 31 * result + trustedAtEpochMs.hashCode()
        return result
    }
}

@Entity(tableName = "secret")
data class SecretEntity(
    @PrimaryKey val id: String,
    val kind: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val ciphertext: ByteArray,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val iv: ByteArray,
    val keyVersion: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SecretEntity) return false
        return id == other.id &&
            kind == other.kind &&
            ciphertext.contentEquals(other.ciphertext) &&
            iv.contentEquals(other.iv) &&
            keyVersion == other.keyVersion
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + kind.hashCode()
        result = 31 * result + ciphertext.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + keyVersion
        return result
    }
}

@Dao
interface ServerProfileDao {
    @Query("SELECT * FROM server_profile ORDER BY id ASC")
    fun observeAll(): Flow<List<ServerProfileEntity>>

    @Query("SELECT * FROM server_profile ORDER BY id ASC LIMIT 1")
    suspend fun getFirst(): ServerProfileEntity?

    @Query("SELECT * FROM server_profile WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ServerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ServerProfileEntity): Long

    @Query("DELETE FROM server_profile WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ServerIdentityDao {
    @Query("SELECT * FROM server_identity WHERE host = :host AND port = :port LIMIT 1")
    suspend fun get(host: String, port: Int): ServerIdentityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ServerIdentityEntity)

    @Query("DELETE FROM server_identity WHERE host = :host AND port = :port")
    suspend fun delete(host: String, port: Int)
}

@Dao
interface SecretDao {
    @Query("SELECT * FROM secret WHERE id = :id LIMIT 1")
    suspend fun get(id: String): SecretEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SecretEntity)

    @Query("DELETE FROM secret WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(
    entities = [
        ServerProfileEntity::class,
        ServerIdentityEntity::class,
        SecretEntity::class,
        TransferJobEntity::class,
        TransferItemEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class PocketDatabase : RoomDatabase() {
    abstract fun profiles(): ServerProfileDao
    abstract fun identities(): ServerIdentityDao
    abstract fun secrets(): SecretDao
    abstract fun transfers(): TransferDao

    companion object {
        const val DB_NAME = "pocketsftp.db"

        fun create(context: Context): PocketDatabase = Room.databaseBuilder(
            context.applicationContext,
            PocketDatabase::class.java,
            DB_NAME,
        )
            .addMigrations(MIGRATION_1_2)
            .build()
    }
}
