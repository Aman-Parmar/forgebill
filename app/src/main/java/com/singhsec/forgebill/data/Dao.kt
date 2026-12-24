package com.singhsec.forgebill.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HammerBillDao {
    @Query("SELECT * FROM business_profile WHERE id = 1") fun profile(): Flow<BusinessProfile?>
    @Query("SELECT * FROM business_profile WHERE id = 1") suspend fun profileOnce(): BusinessProfile?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveProfile(p: BusinessProfile)

    @Query("SELECT * FROM clients ORDER BY name") fun clients(): Flow<List<Client>>
    @Insert suspend fun insertClient(c: Client): Long
    @Update suspend fun updateClient(c: Client)
    @Delete suspend fun deleteClient(c: Client)

    @Query("SELECT * FROM catalog_items ORDER BY name") fun catalog(): Flow<List<CatalogItem>>
    @Insert suspend fun insertCatalog(i: CatalogItem): Long
    @Update suspend fun updateCatalog(i: CatalogItem)
    @Delete suspend fun deleteCatalog(i: CatalogItem)

    @Query("SELECT * FROM documents ORDER BY issueEpochDay DESC, id DESC") fun documents(): Flow<List<Document>>
    @Query("SELECT * FROM documents WHERE id = :id") suspend fun document(id: Long): Document?
    @Query("SELECT * FROM documents WHERE syncUuid = :syncUuid LIMIT 1")
    suspend fun documentBySyncUuid(syncUuid: String): Document?
    @Insert suspend fun insertDocument(d: Document): Long
    @Update suspend fun updateDocument(d: Document)
    @Delete suspend fun deleteDocument(d: Document)
    @Query("SELECT COUNT(*) FROM documents WHERE kind='INVOICE' AND issueEpochDay >= :fromDay AND issueEpochDay <= :toDay")
    suspend fun invoiceCountBetween(fromDay: Long, toDay: Long): Int
    @Query("SELECT * FROM documents WHERE kind='INVOICE' AND status IN ('SENT','PARTIAL','OVERDUE','PAID')")
    suspend fun openInvoices(): List<Document>

    @Query("SELECT * FROM line_items ORDER BY docId, sortOrder") fun lines(): Flow<List<LineItem>>
    @Query("SELECT * FROM line_items WHERE docId = :docId ORDER BY sortOrder") suspend fun linesFor(docId: Long): List<LineItem>
    @Insert suspend fun insertLine(l: LineItem): Long
    @Query("DELETE FROM line_items WHERE docId = :docId") suspend fun deleteLines(docId: Long)

    @Query("SELECT * FROM payments ORDER BY epochDay DESC") fun payments(): Flow<List<Payment>>
    @Query("SELECT * FROM payments WHERE docId = :docId") suspend fun paymentsForDoc(docId: Long): List<Payment>
    @Query("SELECT * FROM payments WHERE externalEventId = :externalEventId LIMIT 1")
    suspend fun paymentByExternalEventId(externalEventId: String): Payment?
    @Insert suspend fun insertPayment(p: Payment): Long
    @Delete suspend fun deletePayment(p: Payment)
    @Query("DELETE FROM payments WHERE docId = :docId") suspend fun deletePayments(docId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM sync_events_seen WHERE eventId = :eventId)")
    suspend fun hasSeenSyncEvent(eventId: String): Boolean
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markSyncEventSeen(event: ProcessedSyncEvent)
    @Query("UPDATE time_entries SET billedDocId = 0 WHERE billedDocId = :docId")
    suspend fun clearBilledTime(docId: Long)
    @Query("UPDATE mileage SET billedDocId = 0 WHERE billedDocId = :docId")
    suspend fun clearBilledMileage(docId: Long)
    @Query("UPDATE recurring SET templateDocId = 0 WHERE templateDocId = :docId")
    suspend fun clearRecurringTemplate(docId: Long)

    @Query("SELECT * FROM time_entries ORDER BY startMs DESC") fun timeEntries(): Flow<List<TimeEntry>>
    @Query("SELECT * FROM time_entries WHERE endMs = 0 ORDER BY startMs DESC LIMIT 1") suspend fun openTimeEntry(): TimeEntry?
    @Insert suspend fun insertTime(t: TimeEntry): Long
    @Update suspend fun updateTime(t: TimeEntry)
    @Delete suspend fun deleteTime(t: TimeEntry)

    @Query("SELECT * FROM expenses ORDER BY epochDay DESC") fun expenses(): Flow<List<Expense>>
    @Insert suspend fun insertExpense(e: Expense): Long
    @Update suspend fun updateExpense(e: Expense)
    @Delete suspend fun deleteExpense(e: Expense)

    @Query("SELECT * FROM mileage ORDER BY epochDay DESC") fun mileage(): Flow<List<Mileage>>
    @Insert suspend fun insertMileage(m: Mileage): Long
    @Update suspend fun updateMileage(m: Mileage)
    @Delete suspend fun deleteMileage(m: Mileage)

    @Query("SELECT * FROM recurring ORDER BY nextEpochDay") fun recurring(): Flow<List<Recurring>>
    @Query("SELECT * FROM recurring WHERE active = 1 AND nextEpochDay <= :today") suspend fun dueRecurring(today: Long): List<Recurring>
    @Insert suspend fun insertRecurring(r: Recurring): Long
    @Update suspend fun updateRecurring(r: Recurring)
    @Delete suspend fun deleteRecurring(r: Recurring)
}
