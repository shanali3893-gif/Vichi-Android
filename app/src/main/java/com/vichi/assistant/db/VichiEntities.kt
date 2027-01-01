package com.vichi.assistant.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "evidence_board")
data class EvidenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: String,
    val sourcePkg: String,
    val screenNodeText: String,
    val clickOutcome: String,
    val jaccardDelta: Double = 0.0,
    val verified: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "governance_rules")
data class GovernanceRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    val actionSummary: String,
    val confidence: Double = 0.85,
    val verifyCount: Int = 1,
    val failCount: Int = 0,
    val ttlDays: Int = 30,
    val status: String = "ACTIVE",
    val origin: String = "AUTO",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "proactive_events")
data class ProactiveEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String,
    val title: String,
    val detail: String,
    val triggerHour: Int = 9,
    val triggerMinute: Int = 0,
    val status: String = "QUEUED",
    val streakCount: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "drive_catalog")
data class DriveCatalogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val title: String,
    val urlOrPath: String,
    val lastOpenedMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "evolution_queue")
data class EvolutionItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val reason: String,
    val priority: String = "HIGH",
    val status: String = "PENDING",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val commandText: String,
    val owner: String,
    val outcome: String,
    val timestampMs: Long = System.currentTimeMillis()
)
