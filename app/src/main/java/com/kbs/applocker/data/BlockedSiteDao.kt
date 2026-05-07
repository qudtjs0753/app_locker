package com.kbs.applocker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockedSiteDao {

    @Query("SELECT * FROM blocked_sites")
    fun getAll(): Flow<List<BlockedSite>>

    @Query("SELECT domain FROM blocked_sites")
    suspend fun getAllDomains(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(site: BlockedSite):Unit

    @Delete
    suspend fun delete(site: BlockedSite):Unit
}