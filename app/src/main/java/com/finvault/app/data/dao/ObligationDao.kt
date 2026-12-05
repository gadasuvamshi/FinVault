package com.finvault.app.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.finvault.app.data.entities.ObligationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ObligationDao {

    @Query("SELECT * FROM obligations ORDER BY active DESC, dueDayOfMonth ASC")
    fun observeAll(): Flow<List<ObligationEntity>>

    @Query("SELECT * FROM obligations WHERE active = 1 ORDER BY dueDayOfMonth ASC")
    suspend fun getActive(): List<ObligationEntity>

    @Query("SELECT * FROM obligations")
    suspend fun getAllOnce(): List<ObligationEntity>

    @Query("SELECT * FROM obligations WHERE id = :id")
    suspend fun getById(id: Long): ObligationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(obligation: ObligationEntity): Long

    @Update
    suspend fun update(obligation: ObligationEntity)

    @Delete
    suspend fun delete(obligation: ObligationEntity)
}
