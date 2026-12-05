package com.dianet.vouchers.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PackageDao {
    @Insert fun insert(p: PackageEntity): Long
    @Update fun update(p: PackageEntity)
    @Query("DELETE FROM packages WHERE id=:id") fun delete(id: Long)
    @Query("SELECT * FROM packages WHERE id=:id") fun get(id: Long): PackageEntity?
    @Query("SELECT * FROM packages ORDER BY kind, id") fun all(): List<PackageEntity>
    @Query("SELECT * FROM packages WHERE kind=0 AND enabled=1 AND price=:price ORDER BY id LIMIT 1")
    fun mainByPrice(price: Int): PackageEntity?
    @Query("SELECT COUNT(*) FROM packages WHERE kind=0 AND enabled=1 AND price=:price AND id<>:exceptId")
    fun countSamePrice(price: Int, exceptId: Long): Int
    @Query("UPDATE packages SET lastAlertLevel=:level WHERE id=:id") fun setAlertLevel(id: Long, level: Int)

    @Query(
        """SELECT p.*,
        (SELECT COUNT(*) FROM cards c WHERE c.packageId=p.id AND c.status=0) AS available,
        (SELECT COUNT(*) FROM cards c WHERE c.packageId=p.id AND c.status=1) AS used,
        (SELECT COUNT(*) FROM cards c WHERE c.packageId=p.id AND c.status=2) AS reserved
        FROM packages p ORDER BY p.kind, p.price, p.id"""
    )
    fun stockFlow(): Flow<List<PackageStock>>
}

@Dao
interface CardDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) fun insertAll(cards: List<CardEntity>): List<Long>
    @Query("SELECT * FROM cards WHERE packageId=:pkg AND status=0 ORDER BY id LIMIT 1") fun firstAvailable(pkg: Long): CardEntity?
    @Query("SELECT COUNT(*) FROM cards WHERE packageId=:pkg AND status=0") fun availableCount(pkg: Long): Int
    @Query("UPDATE cards SET status=:status WHERE id=:id") fun setStatus(id: Long, status: Int)
    @Query("UPDATE cards SET status=1, usedAt=:ts, usedBy=:by WHERE id=:id") fun markUsed(id: Long, ts: Long, by: String)
    @Query("SELECT code FROM cards WHERE code IN (:codes)") fun existing(codes: List<String>): List<String>
    @Query("DELETE FROM cards WHERE id IN (:ids) AND status<>1") fun deleteUnused(ids: List<Long>): Int
    @Query("DELETE FROM cards WHERE batchId=:batch AND status=0") fun deleteBatchUnused(batch: Long): Int
    @Query("UPDATE cards SET code=:code WHERE id=:id AND status<>1") fun updateCode(id: Long, code: String): Int
    @Query(
        """SELECT * FROM cards WHERE packageId=:pkg AND (:status=-1 OR status=:status)
        AND (:q='' OR code LIKE '%'||:q||'%' OR usedBy LIKE '%'||:q||'%') ORDER BY id DESC LIMIT 300"""
    )
    fun search(pkg: Long, status: Int, q: String): Flow<List<CardEntity>>
    @Query("SELECT * FROM cards WHERE packageId=:pkg AND status=0 ORDER BY id LIMIT 1") fun nextFlow(pkg: Long): Flow<CardEntity?>
    @Query("SELECT * FROM cards WHERE packageId=:pkg AND status=0 ORDER BY id DESC LIMIT 20") fun last20(pkg: Long): Flow<List<CardEntity>>
    @Query("SELECT COUNT(*) FROM cards WHERE status=2") fun reservedCount(): Flow<Int>
    @Query("SELECT * FROM cards WHERE status=2 ORDER BY id") fun reserved(): Flow<List<CardEntity>>
    @Query("SELECT * FROM cards") fun allCards(): List<CardEntity>
    @Query("DELETE FROM cards") fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun restoreAll(cards: List<CardEntity>)
}

@Dao
interface BatchDao {
    @Insert fun insert(b: BatchEntity): Long
    @Query("UPDATE batches SET count=:count WHERE id=:id") fun setCount(id: Long, count: Int)
    @Query("DELETE FROM batches WHERE id=:id") fun delete(id: Long)
    @Query(
        """SELECT b.*, (SELECT COUNT(*) FROM cards c WHERE c.batchId=b.id AND c.status=0) AS remaining
        FROM batches b WHERE b.packageId=:pkg ORDER BY b.id DESC LIMIT 50"""
    )
    fun forPackage(pkg: Long): Flow<List<BatchView>>
    @Query("SELECT * FROM batches") fun all(): List<BatchEntity>
    @Query("DELETE FROM batches") fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun restoreAll(items: List<BatchEntity>)
}

@Dao
interface CustomerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun upsert(c: CustomerEntity)
    @Query("SELECT * FROM customers WHERE phone=:phone") fun get(phone: String): CustomerEntity?
    @Query("SELECT * FROM customers") fun all(): List<CustomerEntity>
    @Query("SELECT * FROM customers ORDER BY lastSeen DESC") fun flow(): Flow<List<CustomerEntity>>
    @Query("DELETE FROM customers") fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun restoreAll(items: List<CustomerEntity>)
}

@Dao
interface SaleDao {
    @Insert fun insert(s: SaleEntity): Long
    @Query("SELECT * FROM sales WHERE id=:id") fun get(id: Long): SaleEntity?
    @Query("UPDATE sales SET resolved=:r WHERE id=:id") fun setResolved(id: Long, r: Boolean)
    @Query("UPDATE sales SET resolved=1, note=note||:note WHERE id=:id") fun resolveWithNote(id: Long, note: String)
    @Query("DELETE FROM sales WHERE id=:id") fun delete(id: Long)

    @Query(
        """SELECT * FROM sales WHERE status=:status AND (:reason='' OR reason=:reason)
        AND (:q='' OR customerName LIKE '%'||:q||'%' OR phone LIKE '%'||:q||'%' OR cardCode LIKE '%'||:q||'%')
        AND (:onlyOpen=0 OR resolved=0) ORDER BY id DESC LIMIT 500"""
    )
    fun archive(status: Int, reason: String, q: String, onlyOpen: Int): Flow<List<SaleEntity>>

    @Query("SELECT COUNT(*) FROM sales WHERE status=1 AND resolved=0") fun openFailures(): Flow<Int>
    @Query("SELECT COUNT(*) FROM sales WHERE status=0 AND isReward=0 AND timestamp>=:from") fun countSince(from: Long): Flow<Int>
    @Query("SELECT COALESCE(SUM(amount),0) FROM sales WHERE status=0 AND isReward=0 AND timestamp>=:from") fun sumSince(from: Long): Flow<Long>

    @Query(
        """SELECT packageName AS label, COUNT(*) AS cnt, COALESCE(SUM(amount),0) AS total FROM sales
        WHERE status=0 AND isReward=0 AND timestamp BETWEEN :from AND :to GROUP BY packageId ORDER BY cnt DESC"""
    )
    fun byPackage(from: Long, to: Long): Flow<List<Agg>>

    @Query(
        """SELECT strftime(:fmt, timestamp/1000, 'unixepoch', 'localtime') AS label, COUNT(*) AS cnt,
        COALESCE(SUM(amount),0) AS total FROM sales
        WHERE status=0 AND isReward=0 AND timestamp BETWEEN :from AND :to GROUP BY label ORDER BY label DESC LIMIT 400"""
    )
    fun series(from: Long, to: Long, fmt: String): Flow<List<Agg>>

    @Query(
        """SELECT phone, MAX(customerName) AS name, COUNT(*) AS cnt, COALESCE(SUM(amount),0) AS total FROM sales
        WHERE status=0 AND isReward=0 AND phone<>'' AND timestamp BETWEEN :from AND :to AND (:pkg=0 OR packageId=:pkg)
        GROUP BY phone ORDER BY cnt DESC, total DESC LIMIT 200"""
    )
    fun topCustomers(from: Long, to: Long, pkg: Long): Flow<List<CustomerAgg>>

    @Query("SELECT * FROM sales WHERE phone=:phone ORDER BY id DESC LIMIT 200") fun forCustomer(phone: String): Flow<List<SaleEntity>>
    @Query("SELECT * FROM sales ORDER BY id") fun allSales(): List<SaleEntity>
    @Query("SELECT * FROM sales WHERE status=:status ORDER BY id DESC LIMIT 2000") fun exportList(status: Int): List<SaleEntity>
    @Query("DELETE FROM sales") fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun restoreAll(items: List<SaleEntity>)
}

@Dao
interface WalletDao {
    @Insert fun insert(w: WalletEntity): Long
    @Update fun update(w: WalletEntity)
    @Delete fun delete(w: WalletEntity)
    @Query("SELECT * FROM wallets ORDER BY id") fun flow(): Flow<List<WalletEntity>>
    @Query("SELECT * FROM wallets ORDER BY id") fun all(): List<WalletEntity>
    @Query("DELETE FROM wallets") fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun restoreAll(items: List<WalletEntity>)
}

@Dao
interface RuleDao {
    @Insert fun insert(r: RuleEntity): Long
    @Update fun update(r: RuleEntity)
    @Query("DELETE FROM rules WHERE id=:id") fun delete(id: Long)
    @Query("DELETE FROM progress WHERE ruleId=:id") fun deleteProgress(id: Long)
    @Query("SELECT * FROM rules ORDER BY id") fun flow(): Flow<List<RuleEntity>>
    @Query("SELECT * FROM rules WHERE enabled=1 ORDER BY id") fun enabled(): List<RuleEntity>
    @Query("SELECT * FROM rules ORDER BY id") fun all(): List<RuleEntity>
    @Query("SELECT * FROM progress WHERE phone=:phone") fun progressOf(phone: String): List<ProgressEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun putProgress(p: ProgressEntity)
    @Query(
        """SELECT r.id AS ruleId, r.name AS ruleName, r.threshold AS threshold,
        COALESCE(p.progress,0) AS progress, COALESCE(p.rewardsEarned,0) AS rewardsEarned
        FROM rules r LEFT JOIN progress p ON p.ruleId=r.id AND p.phone=:phone ORDER BY r.id"""
    )
    fun progressViews(phone: String): Flow<List<RuleProgressView>>
    @Query("SELECT * FROM progress") fun allProgress(): List<ProgressEntity>
    @Query("DELETE FROM rules") fun clear()
    @Query("DELETE FROM progress") fun clearProgress()
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun restoreAll(items: List<RuleEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun restoreProgress(items: List<ProgressEntity>)
}

@Dao
interface EventDao {
    @Insert fun insert(e: InboundEvent): Long
    @Query("SELECT * FROM events WHERE status=0 ORDER BY id") fun pending(): List<InboundEvent>
    @Query("SELECT * FROM events WHERE status=3 ORDER BY id") fun waiting(): List<InboundEvent>
    @Query("SELECT * FROM events WHERE status=2 AND receivedAt<:before") fun stuck(before: Long): List<InboundEvent>
    @Query("UPDATE events SET status=:status WHERE id=:id") fun setStatus(id: Long, status: Int)
    @Query("DELETE FROM events WHERE status=1 AND receivedAt<:before") fun purge(before: Long)
}

@Dao
interface DedupeDao {
    @Query("SELECT * FROM dedupe WHERE `key`=:key") fun get(key: String): DedupeEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun put(d: DedupeEntity)
    @Query("DELETE FROM dedupe WHERE ts<:before") fun purge(before: Long)
}
