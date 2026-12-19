package ar.matias.listmaster.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProjectEntity::class,
        TaskEntity::class,
        ListEntity::class,
        ListItemEntity::class,
        TrashEntryEntity::class,
        SyncFotoEntity::class,
    ],
    version = 12,
    exportSchema = true,
)
abstract class ListMasterDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun taskDao(): TaskDao
    abstract fun listDao(): ListDao
    abstract fun listItemDao(): ListItemDao
    abstract fun trashDao(): TrashDao
    abstract fun syncDao(): SyncDao

    companion object {
        const val NAME = "list_master.db"

        /** Los proyectos ahora pueden tener un ícono o un emoji propio. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN icon TEXT")
            }
        }

        /** Las tareas ahora pueden tener una descripción. Solo agrega una columna: no toca los datos. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN description TEXT")
            }
        }

        /** Las tareas ahora pueden tener prioridad. Solo agrega una columna: no toca los datos. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN priority TEXT")
            }
        }

        /**
         * Las listas ahora pueden anidarse (sublistas). SQLite no permite agregar
         * una clave foránea con ALTER TABLE, así que se recrea la tabla.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE lists_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        project_id TEXT,
                        parent_id TEXT,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        FOREIGN KEY(project_id) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(parent_id) REFERENCES lists(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO lists_new (id, title, project_id, parent_id, created_at, updated_at)
                    SELECT id, title, project_id, NULL, created_at, updated_at FROM lists
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE lists")
                db.execSQL("ALTER TABLE lists_new RENAME TO lists")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lists_project_id ON lists(project_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lists_parent_id ON lists(parent_id)")
            }
        }

        /**
         * Las listas y sublistas ahora tienen una posición propia, para poder
         * reordenarlas entre sí (y con los ítems) arrastrándolas.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lists ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Las tareas ahora pueden tener una ubicación. Solo agrega una columna. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN location TEXT")
            }
        }

        /**
         * Los proyectos tienen un objetivo y las tareas pueden depender de otra
         * tarea. Son dos columnas nuevas: no se tocan los datos existentes.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN description TEXT")
                db.execSQL("ALTER TABLE tasks ADD COLUMN depends_on TEXT")
            }
        }

        /**
         * Papelera transversal. Tabla nueva sin claves foráneas: guarda copias
         * JSON de lo eliminado para poder restaurarlo más tarde.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS trash (
                        id TEXT NOT NULL PRIMARY KEY,
                        kind TEXT NOT NULL,
                        title TEXT NOT NULL,
                        deleted_at TEXT NOT NULL,
                        payload TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        /**
         * Conexión opcional con Segundo Cerebro. Sólo agrega: una fecha de modificación
         * en los ítems de lista y la tabla de fotos de sincronización (vacía hasta que
         * el usuario conecta). No toca ningún dato existente.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE list_items ADD COLUMN updated_at TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE list_items SET updated_at = '" + java.time.Instant.now().toString() + "'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_foto (
                        tabla TEXT NOT NULL,
                        id TEXT NOT NULL,
                        hash TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        PRIMARY KEY(tabla, id)
                    )
                    """.trimIndent(),
                )
            }
        }

        /** Los proyectos ahora pueden tener una imagen de portada. Solo agrega una columna. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN cover TEXT")
            }
        }

        /**
         * Las tareas suman estado de ejecución y dependencias de proyecto y
         * lista. Son columnas nuevas con valores por defecto seguros.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN state TEXT NOT NULL DEFAULT 'pendiente'")
                db.execSQL("ALTER TABLE tasks ADD COLUMN depends_on_project TEXT")
                db.execSQL("ALTER TABLE tasks ADD COLUMN depends_on_list TEXT")
            }
        }

        fun create(context: Context): ListMasterDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ListMasterDatabase::class.java,
                NAME,
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                )
                .build()
    }
}
