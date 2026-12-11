package com.example.kidshieldapp.data

import android.content.ContentValues
import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.*

class UserRepository(context: Context) {
    private val dbHelper = DatabaseHelper(context)

    fun registerUser(user: User): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues()
        values.put(DatabaseHelper.COLUMN_NAME, user.name)
        values.put(DatabaseHelper.COLUMN_GENDER, user.gender)
        values.put(DatabaseHelper.COLUMN_AGE_CATEGORY, user.ageCategory)
        values.put(DatabaseHelper.COLUMN_FACE_EMBEDDING, floatArrayToByteArray(user.faceEmbedding))
        values.put(DatabaseHelper.COLUMN_CREATED_AT, SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))

        val id = db.insert(DatabaseHelper.TABLE_USERS, null, values)
        db.close()
        return id
    }

    fun getPrimaryUser(): User? {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USERS, null, null, null, null, null,
            "${DatabaseHelper.COLUMN_ID} DESC", "1"
        )

        var user: User? = null
        if (cursor.moveToFirst()) {
            val id = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_ID))
            val name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_NAME))
            val gender = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GENDER))
            val age = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_AGE_CATEGORY))
            val embeddingBlob = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_FACE_EMBEDDING))
            val createdAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_CREATED_AT))

            user = User(id, name, gender, age, byteArrayToFloatArray(embeddingBlob), createdAt)
        }
        cursor.close()
        db.close()
        return user
    }

    fun getAllUsers(): List<User> {
        val users = mutableListOf<User>()
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USERS, null, null, null, null, null,
            "${DatabaseHelper.COLUMN_ID} DESC"
        )
        if (cursor.moveToFirst()) {
            do {
                val id = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_ID))
                val name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_NAME))
                val gender = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GENDER))
                val age = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_AGE_CATEGORY))
                val embeddingBlob = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_FACE_EMBEDDING))
                val createdAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_CREATED_AT)) ?: ""

                users.add(User(id, name, gender, age, byteArrayToFloatArray(embeddingBlob), createdAt))
            } while (cursor.moveToNext())
        }
        cursor.close()
        db.close()
        return users
    }

    fun getUserById(id: Long): User? {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USERS, null,
            "${DatabaseHelper.COLUMN_ID} = ?", arrayOf(id.toString()),
            null, null, null, "1"
        )
        var user: User? = null
        if (cursor.moveToFirst()) {
            val name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_NAME))
            val gender = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GENDER))
            val age = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_AGE_CATEGORY))
            val embeddingBlob = cursor.getBlob(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_FACE_EMBEDDING))
            val createdAt = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_CREATED_AT)) ?: ""

            user = User(id, name, gender, age, byteArrayToFloatArray(embeddingBlob), createdAt)
        }
        cursor.close()
        db.close()
        return user
    }

    fun deleteUser(id: Long): Boolean {
        val db = dbHelper.writableDatabase
        val rows = db.delete(DatabaseHelper.TABLE_USERS, "${DatabaseHelper.COLUMN_ID} = ?", arrayOf(id.toString()))
        db.close()
        return rows > 0
    }

    fun deleteAllUsers(): Boolean {
        val db = dbHelper.writableDatabase
        val rows = db.delete(DatabaseHelper.TABLE_USERS, null, null)
        db.close()
        return rows > 0
    }

    private fun floatArrayToByteArray(floats: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(floats.size * 4)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        for (f in floats) buffer.putFloat(f)
        return buffer.array()
    }

    private fun byteArrayToFloatArray(bytes: ByteArray): FloatArray {
        val buffer = ByteBuffer.wrap(bytes)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        val floats = FloatArray(bytes.size / 4)
        for (i in floats.indices) floats[i] = buffer.float
        return floats
    }
}
