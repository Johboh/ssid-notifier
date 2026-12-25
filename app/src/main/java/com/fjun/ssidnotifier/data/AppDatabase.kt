package com.fjun.ssidnotifier.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.serialization.json.Json

@Database(
    entities = [Rule::class, Connection::class, Delivery::class, Attempt::class, LogEvent::class],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
    abstract fun connectionDao(): ConnectionDao
    abstract fun deliveryDao(): DeliveryDao
    abstract fun logDao(): LogDao

    companion object {
        const val NAME = "ssid-notifier.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun headersToString(headers: List<Header>): String = json.encodeToString(headers)

    @TypeConverter
    fun stringToHeaders(value: String): List<Header> = json.decodeFromString(value)

    @TypeConverter
    fun requestToString(request: RequestSpec): String = json.encodeToString(request)

    @TypeConverter
    fun stringToRequest(value: String): RequestSpec = json.decodeFromString(value)
}
