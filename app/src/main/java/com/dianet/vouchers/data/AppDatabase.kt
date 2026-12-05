package com.dianet.vouchers.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PackageEntity::class, CardEntity::class, BatchEntity::class, CustomerEntity::class,
        SaleEntity::class, WalletEntity::class, RuleEntity::class, ProgressEntity::class,
        InboundEvent::class, DedupeEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun packages(): PackageDao
    abstract fun cards(): CardDao
    abstract fun batches(): BatchDao
    abstract fun customers(): CustomerDao
    abstract fun sales(): SaleDao
    abstract fun wallets(): WalletDao
    abstract fun rules(): RuleDao
    abstract fun events(): EventDao
    abstract fun dedupe(): DedupeDao

    companion object {
        fun build(ctx: Context): AppDatabase =
            Room.databaseBuilder(ctx.applicationContext, AppDatabase::class.java, "dianet.db")
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}

/** تنفيذ كتلة واحدة داخل معاملة (كل شيء أو لا شيء). */
fun AppDatabase.tx(block: () -> Unit) {
    runInTransaction(Runnable { block() })
}
