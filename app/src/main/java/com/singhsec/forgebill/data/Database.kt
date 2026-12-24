package com.singhsec.forgebill.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [BusinessProfile::class, Client::class, CatalogItem::class, Document::class,
        LineItem::class, Payment::class, TimeEntry::class, Expense::class, Mileage::class,
        Recurring::class, ProcessedSyncEvent::class],
    version = 2,
    exportSchema = false,
)
abstract class HammerBillDatabase : RoomDatabase() {
    abstract fun dao(): HammerBillDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN syncUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE documents ADD COLUMN paymentUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE documents ADD COLUMN paymentSessionId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE documents ADD COLUMN paymentLinkState TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE documents ADD COLUMN paymentLinkAmountCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE documents ADD COLUMN paymentLinkCurrency TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE documents ADD COLUMN paymentSyncAlert TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE payments ADD COLUMN externalEventId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE payments ADD COLUMN provider TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_events_seen (" +
                        "eventId TEXT NOT NULL, processedMs INTEGER NOT NULL, PRIMARY KEY(eventId))"
                )
            }
        }

        @Volatile private var instance: HammerBillDatabase? = null
        fun get(context: Context): HammerBillDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, HammerBillDatabase::class.java, "hammerbill.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
