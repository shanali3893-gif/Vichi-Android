package com.vichi.assistant.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VichiDao {
    @Query("SELECT * FROM evidence_board ORDER BY timestampMs DESC LIMIT 100")
    fun observeEvidence(): Flow<List<EvidenceEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvidence(item: EvidenceEntity): Long

    @Query("SELECT * FROM governance_rules ORDER BY confidence DESC, updatedAtMs DESC")
    fun observeRules(): Flow<List<GovernanceRuleEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: GovernanceRuleEntity): Long
    @Update
    suspend fun updateRule(rule: GovernanceRuleEntity)
    @Query("SELECT COUNT(*) FROM governance_rules")
    suspend fun countRules(): Int

    @Query("SELECT * FROM proactive_events ORDER BY createdAtMs DESC")
    fun observeProactive(): Flow<List<ProactiveEventEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProactive(item: ProactiveEventEntity): Long
    @Query("SELECT COUNT(*) FROM proactive_events")
    suspend fun countProactive(): Int

    @Query("SELECT * FROM drive_catalog ORDER BY lastOpenedMs DESC")
    fun observeCatalog(): Flow<List<DriveCatalogEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalog(item: DriveCatalogEntity): Long

    @Query("SELECT * FROM evolution_queue ORDER BY createdAtMs DESC")
    fun observeEvolution(): Flow<List<EvolutionItemEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvolution(item: EvolutionItemEntity): Long
    @Update
    suspend fun updateEvolution(item: EvolutionItemEntity)
    @Query("SELECT COUNT(*) FROM evolution_queue")
    suspend fun countEvolution(): Int

    @Query("SELECT * FROM command_logs ORDER BY timestampMs DESC LIMIT 50")
    fun observeLogs(): Flow<List<CommandLogEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: CommandLogEntity): Long

    @Query("SELECT * FROM governance_rules")
    suspend fun getAllRulesOnce(): List<GovernanceRuleEntity>

    @Query("SELECT * FROM evolution_queue ORDER BY createdAtMs DESC")
    suspend fun getAllEvolutionOnce(): List<EvolutionItemEntity>

    @Query("DELETE FROM proactive_events WHERE id = :id")
    suspend fun deleteProactive(id: Long)

    @Query("DELETE FROM drive_catalog WHERE id = :id")
    suspend fun deleteCatalog(id: Long)
}
