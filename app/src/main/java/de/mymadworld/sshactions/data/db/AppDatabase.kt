package de.mymadworld.sshactions.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID

/**
 * Die Datenbank der App. Liegt als Datei "ssh_actions.db" im
 * privaten App-Speicher, den andere Apps nicht lesen können.
 */
@Database(
    entities = [
        HostEntity::class,
        GroupEntity::class,
        ActionEntity::class,
        GroupMemberEntity::class
    ],
    version = 9,
    // Schema-Dateien unter app/schemas/ (Speicherort in build.gradle.kts, ksp-Argument room.schemaLocation)
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun hostDao(): HostDao
    abstract fun groupDao(): GroupDao
    abstract fun actionDao(): ActionDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** Version 1 auf 2: neue Tabellen für Gruppen und Actions, Hosts bleiben unberührt. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `action_groups` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `locked` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `actions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `hostId` INTEGER,
                        `commandEncrypted` TEXT NOT NULL,
                        `locked` INTEGER NOT NULL,
                        `groupId` INTEGER,
                        `sortOrder` INTEGER NOT NULL,
                        FOREIGN KEY(`hostId`) REFERENCES `hosts`(`id`)
                            ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`groupId`) REFERENCES `action_groups`(`id`)
                            ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_actions_hostId` ON `actions` (`hostId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_actions_groupId` ON `actions` (`groupId`)")
            }
        }

        /** Version 2 auf 3: Eine Action kann in mehreren Gruppen liegen. Daten bleiben erhalten. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Bisherige Gruppenzuordnungen zwischenspeichern.
                db.execSQL(
                    """
                    CREATE TABLE `tmp_members` AS
                    SELECT `id` AS `actionId`, `groupId`, `sortOrder`
                    FROM `actions` WHERE `groupId` IS NOT NULL
                    """.trimIndent()
                )

                // Tabelle actions ohne die Spalte groupId neu aufbauen.
                db.execSQL(
                    """
                    CREATE TABLE `actions_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `hostId` INTEGER,
                        `commandEncrypted` TEXT NOT NULL,
                        `locked` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        FOREIGN KEY(`hostId`) REFERENCES `hosts`(`id`)
                            ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `actions_new`
                        (`id`, `label`, `hostId`, `commandEncrypted`, `locked`, `sortOrder`)
                    SELECT `id`, `label`, `hostId`, `commandEncrypted`, `locked`, `sortOrder`
                    FROM `actions`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `actions`")
                db.execSQL("ALTER TABLE `actions_new` RENAME TO `actions`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_actions_hostId` ON `actions` (`hostId`)")

                // Neue Verknüpfungstabelle anlegen und die Zuordnungen übernehmen.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `action_group_members` (
                        `actionId` INTEGER NOT NULL,
                        `groupId` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`actionId`, `groupId`),
                        FOREIGN KEY(`actionId`) REFERENCES `actions`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`groupId`) REFERENCES `action_groups`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_action_group_members_groupId` " +
                            "ON `action_group_members` (`groupId`)"
                )
                db.execSQL(
                    """
                    INSERT INTO `action_group_members` (`actionId`, `groupId`, `sortOrder`)
                    SELECT `actionId`, `groupId`, `sortOrder` FROM `tmp_members`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `tmp_members`")
            }
        }

        /** Version 3 auf 4: Zeitlimit pro Action, vorhandene Actions bekommen 60 Sekunden. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `actions` ADD COLUMN `timeoutSeconds` INTEGER NOT NULL DEFAULT 60"
                )
            }
        }

        /** Version 4 auf 5: gemerkter Schlüssel des Servers, anfangs bei allen Hosts leer. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `hosts` ADD COLUMN `hostKey` TEXT")
            }
        }

        /**
         * Version 5 auf 6: Hosts bekommen eine Position für die Reihenfolge per Ziehen.
         * Startwert ist die bisherige alphabetische Position, die Liste bleibt also gleich.
         * (Ohne ROW_NUMBER, das kann SQLite auf Android 10 noch nicht.)
         */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `hosts` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE `hosts` SET `sortOrder` = (
                        SELECT COUNT(*) FROM `hosts` AS `other`
                        WHERE `other`.`label` < `hosts`.`label` COLLATE NOCASE
                           OR (`other`.`label` = `hosts`.`label` COLLATE NOCASE AND `other`.`id` < `hosts`.`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        /** Version 6 auf 7: Anmeldung mit SSH-Schlüssel, anfangs bei allen Hosts leer. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `hosts` ADD COLUMN `privateKeyEncrypted` TEXT")
                db.execSQL("ALTER TABLE `hosts` ADD COLUMN `publicKey` TEXT")
            }
        }

        /** Version 7 auf 8: Häkchen „Laufzeit >3 min“ pro action, anfangs bei allen aus. */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `actions` ADD COLUMN `longRunning` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Version 8 auf 9: feste Kennung (uuid) je action, z. B. für Widgets und die Sicherung.
         * Jede vorhandene action bekommt eine neue, zufällige uuid; danach ist sie eindeutig.
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `actions` ADD COLUMN `uuid` TEXT NOT NULL DEFAULT ''")
                val ids = mutableListOf<Long>()
                db.query("SELECT `id` FROM `actions`").use { cursor ->
                    while (cursor.moveToNext()) ids += cursor.getLong(0)
                }
                ids.forEach { id ->
                    db.execSQL(
                        "UPDATE `actions` SET `uuid` = ? WHERE `id` = ?",
                        arrayOf<Any>(UUID.randomUUID().toString(), id)
                    )
                }
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_actions_uuid` ON `actions` (`uuid`)")
            }
        }

        /** Liefert immer dieselbe Datenbank-Instanz (wird beim ersten Mal erzeugt). */
        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ssh_actions.db"
                ).addMigrations(
                    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                    MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9
                )
                    .build()
                    .also { instance = it }
            }
    }
}