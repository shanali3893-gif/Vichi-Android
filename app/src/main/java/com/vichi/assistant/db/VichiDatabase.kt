package com.vichi.assistant.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        EvidenceEntity::class,
        GovernanceRuleEntity::class,
        ProactiveEventEntity::class,
        DriveCatalogEntity::class,
        EvolutionItemEntity::class,
        CommandLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VichiDatabase : RoomDatabase() {
    abstract fun vichiDao(): VichiDao

    companion object {
        @Volatile private var INSTANCE: VichiDatabase? = null

        fun getInstance(ctx: Context): VichiDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    ctx.applicationContext,
                    VichiDatabase::class.java,
                    "vichi_v8.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
