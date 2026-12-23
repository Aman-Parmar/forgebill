package com.singhsec.forgebill.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [BusinessProfile::class, Client::class, CatalogItem::class, Document::class,
        LineItem::class, Payment::class, TimeEntry::class, Expense::class, Mileage::class,
        Recurring::class],
    version = 1,
    exportSchema = false,
)
abstract class HammerBillDatabase : RoomDatabase() {
    abstract fun dao(): HammerBillDao

    companion object {
        @Volatile private var instance: HammerBillDatabase? = null
        fun get(context: Context): HammerBillDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, HammerBillDatabase::class.java, "hammerbill.db"
            ).build().also { instance = it }
        }
    }
}
