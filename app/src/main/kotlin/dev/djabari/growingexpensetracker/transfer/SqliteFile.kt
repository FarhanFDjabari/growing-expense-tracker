package dev.djabari.growingexpensetracker.transfer

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.core.database.sqlite.transaction
import java.io.File

/** Reads and writes whole SQLite files. [folder] is where Android needs them for a moment, because it can't open bytes. */
class SqliteFile(private val folder: File) {
    /** The rows of those [tables] the file has, by the name of the table and then of the column. Null if it isn't a readable database. */
    fun read(bytes: ByteArray, tables: Set<String>): Map<String, List<Map<String, Any?>>>? = inFile { file ->
        file.writeBytes(bytes)
        try {
            open(file, SQLiteDatabase.OPEN_READWRITE).use { database ->
                val there = database.rows("SELECT name FROM sqlite_master WHERE type = 'table'").map { "${it["name"]}" }
                there.filter { it in tables }.associateWith { database.rows("SELECT * FROM $it") }
            }
        } catch (_: SQLiteException) {
            null
        } catch (_: IllegalStateException) {
            // A row that is too large for Android.
            null
        }
    }

    /** The first row of each table has the names of its columns. Everything is text, so an amount stays exactly what it is. */
    fun write(tables: Map<String, List<List<String>>>): ByteArray = inFile { file ->
        open(file, SQLiteDatabase.CREATE_IF_NECESSARY).use { database ->
            database.transaction {
                tables.forEach { (name, rows) ->
                    val columns = rows.first()
                    execSQL("CREATE TABLE $name (${columns.joinToString { "\"$it\" TEXT" }})")
                    val insert = compileStatement("INSERT INTO $name VALUES (${columns.joinToString { "?" }})")
                    rows.drop(1).forEach { row ->
                        insert.clearBindings()
                        row.forEachIndexed { i, value -> if (value.isNotEmpty()) insert.bindString(i + 1, value) }
                        insert.executeInsert()
                    }
                }
            }
        }
        file.readBytes()
    }

    private fun open(file: File, flags: Int) = SQLiteDatabase.openDatabase(
        file.path, null, flags or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        // Android's own handler deletes a damaged file and says nothing.
    ) { throw SQLiteException("The file is damaged") }

    private fun SQLiteDatabase.rows(query: String): List<Map<String, Any?>> = rawQuery(query, null).use { cursor ->
        val names = cursor.columnNames.map { it.lowercase() }
        buildList {
            while (cursor.moveToNext()) add(names.indices.associate { names[it] to cursor.value(it) })
        }
    }

    private fun Cursor.value(column: Int): Any? = when (getType(column)) {
        Cursor.FIELD_TYPE_INTEGER -> getLong(column)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(column)
        Cursor.FIELD_TYPE_STRING -> getString(column)
        else -> null
    }

    private fun <T> inFile(block: (File) -> T): T {
        val file = File.createTempFile("transfer", ".db", folder)
        // It holds everything the user has recorded, so nothing of it stays.
        fun clear() = listOf("", "-journal", "-wal", "-shm").forEach { File(file.path + it).delete() }
        clear()
        try {
            return block(file)
        } finally {
            clear()
        }
    }

    companion object {
        fun isOne(bytes: ByteArray): Boolean = String(bytes, 0, minOf(bytes.size, 15), Charsets.US_ASCII) == "SQLite format 3"
    }
}
