package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SortingListEntity::class, PostalRecordEntity::class],
    version = 2,
    exportSchema = false
)
abstract class SortingDatabase : RoomDatabase() {
    abstract fun postalRecordDao(): PostalRecordDao
    abstract fun sortingListDao(): SortingListDao

    companion object {
        private const val DB_NAME = "sorting_helper.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sorting_lists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_sorting_lists_name` ON `sorting_lists` (`name`)"
                )

                val hasExistingRecords = db.query("SELECT COUNT(*) FROM `postal_records`").use { cursor ->
                    cursor.moveToFirst() && cursor.getInt(0) > 0
                }
                if (hasExistingRecords) {
                    val now = System.currentTimeMillis()
                    db.execSQL(
                        "INSERT INTO `sorting_lists` (`id`, `name`, `createdAt`, `updatedAt`) VALUES (1, 'Imported Sorting List', ?, ?)",
                        arrayOf(now, now)
                    )
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `postal_records_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `listId` INTEGER NOT NULL,
                        `villageName` TEXT NOT NULL,
                        `deliveryPostOffice` TEXT NOT NULL,
                        `accountOffice` TEXT NOT NULL,
                        `district` TEXT NOT NULL,
                        `pinCode` TEXT NOT NULL,
                        `villageNorm` TEXT NOT NULL,
                        `deliveryPoNorm` TEXT NOT NULL,
                        `accountOfficeNorm` TEXT NOT NULL,
                        `districtNorm` TEXT NOT NULL,
                        `pinCodeNorm` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`listId`) REFERENCES `sorting_lists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )

                if (hasExistingRecords) {
                    db.execSQL(
                        """
                        INSERT INTO `postal_records_new` (
                            `id`, `listId`, `villageName`, `deliveryPostOffice`, `accountOffice`,
                            `district`, `pinCode`, `villageNorm`, `deliveryPoNorm`, `accountOfficeNorm`,
                            `districtNorm`, `pinCodeNorm`, `updatedAt`
                        )
                        SELECT
                            `id`, 1, `villageName`, `deliveryPostOffice`, `accountOffice`,
                            `district`, `pinCode`, `villageNorm`, `deliveryPoNorm`, `accountOfficeNorm`,
                            `districtNorm`, `pinCodeNorm`, `updatedAt`
                        FROM `postal_records`
                        """.trimIndent()
                    )
                }

                db.execSQL("DROP TABLE `postal_records`")
                db.execSQL("ALTER TABLE `postal_records_new` RENAME TO `postal_records`")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_postal_records_listId` ON `postal_records` (`listId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_postal_records_villageNorm` ON `postal_records` (`villageNorm`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_postal_records_deliveryPoNorm` ON `postal_records` (`deliveryPoNorm`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_postal_records_accountOfficeNorm` ON `postal_records` (`accountOfficeNorm`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_postal_records_pinCodeNorm` ON `postal_records` (`pinCodeNorm`)")
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    `index_postal_records_listId_villageNorm_deliveryPoNorm_accountOfficeNorm_districtNorm_pinCodeNorm`
                    ON `postal_records` (`listId`, `villageNorm`, `deliveryPoNorm`, `accountOfficeNorm`, `districtNorm`, `pinCodeNorm`)
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): SortingDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SortingDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
        }
    }
}
