package me.rhunk.snapenhance.common.util

import android.database.sqlite.SQLiteDatabase

object SQLiteDatabaseHelper {
    // Declarations come from the app's static schemas. A type change is not a new column.
    fun missingColumns(existing: Collection<String>, declarations: List<String>): List<String> {
        val names = existing.mapTo(mutableSetOf()) { it.lowercase() }
        return declarations.filter { declaration ->
            val name = declaration.trim().substringBefore(' ').trim('`', '"', '[', ']')
            names.add(name.lowercase())
        }
    }

    fun createTablesFromSchema(sqLiteDatabase: SQLiteDatabase, databaseSchema: Map<String, List<String>>) {
        with(sqLiteDatabase) {
            beginTransaction()
            try {
                for ((table, columns) in databaseSchema) {
                    val identifier = "\"" + table.replace("\"", "\"\"") + "\""
                    execSQL("CREATE TABLE IF NOT EXISTS $identifier (${columns.joinToString()})")
                    val existing = rawQuery("PRAGMA table_info($identifier)", null).use { cursor ->
                        val index = cursor.getColumnIndexOrThrow("name")
                        buildList { while (cursor.moveToNext()) add(cursor.getString(index)) }
                    }
                    // If SQLite cannot add a constraint, the entire migration rolls back.
                    for (column in missingColumns(existing, columns)) {
                        execSQL("ALTER TABLE $identifier ADD COLUMN $column")
                    }
                }
                setTransactionSuccessful()
            } finally {
                endTransaction()
            }
        }
    }
}
