package com.entreamigos.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.entreamigos.app.data.local.dao.GastoDao
import com.entreamigos.app.data.local.dao.GrupoDao
import com.entreamigos.app.data.local.dao.MiembroDao
import com.entreamigos.app.data.local.dao.PagoDao
import com.entreamigos.app.data.local.entity.CategoriaGasto
import com.entreamigos.app.data.local.entity.GastoEliminadoEntity
import com.entreamigos.app.data.local.entity.GastoEntity
import com.entreamigos.app.data.local.entity.GastoParticipanteEntity
import com.entreamigos.app.data.local.entity.GrupoEntity
import com.entreamigos.app.data.local.entity.GrupoIcono
import com.entreamigos.app.data.local.entity.MiembroEntity
import com.entreamigos.app.data.local.entity.PagoEliminadoEntity
import com.entreamigos.app.data.local.entity.PagoEntity

class Converters {
    @TypeConverter
    fun fromCategoria(categoria: CategoriaGasto): String = categoria.name

    @TypeConverter
    fun toCategoria(valor: String): CategoriaGasto = CategoriaGasto.valueOf(valor)

    @TypeConverter
    fun fromIcono(icono: GrupoIcono): String = icono.name

    @TypeConverter
    fun toIcono(valor: String): GrupoIcono = GrupoIcono.desdeNombre(valor)
}

@Database(
    entities = [
        GrupoEntity::class,
        MiembroEntity::class,
        GastoEntity::class,
        GastoParticipanteEntity::class,
        PagoEntity::class,
        GastoEliminadoEntity::class,
        PagoEliminadoEntity::class
    ],
    // v3 (Fase 3): cuentas de usuario, idempotencia y borrados pendientes. Los datos locales
    // anteriores no tienen dueño, así que se descartan (fallbackToDestructiveMigration).
    // v4 (Fase 4): creador del grupo y pagos deshechos pendientes; migra sin perder datos.
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun grupoDao(): GrupoDao
    abstract fun miembroDao(): MiembroDao
    abstract fun gastoDao(): GastoDao
    abstract fun pagoDao(): PagoDao

    companion object {
        val MIGRACION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE grupos ADD COLUMN creadoPor INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS pagos_eliminados " +
                        "(remoteId INTEGER NOT NULL, grupoRemoteId INTEGER NOT NULL, PRIMARY KEY(remoteId))"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instancia = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "entreamigos_db"
                )
                    .addMigrations(MIGRACION_3_4)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instancia
                instancia
            }
        }
    }
}
