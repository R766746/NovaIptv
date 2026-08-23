package com.nova.iptv.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson
import kotlin.math.floor

/**
 * Xtream panels send the same field as a string or a number
 * (`start_timestamp`: 1700000000 vs "1700000000"). A generated String
 * adapter rejects the number and drops the whole short-EPG payload.
 */
class XtreamFlexibleStringAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.STRING -> reader.nextString()
            JsonReader.Token.NUMBER -> {
                val value = reader.nextDouble()
                if (value.isFinite() &&
                    value == floor(value) &&
                    value in Long.MIN_VALUE.toDouble()..Long.MAX_VALUE.toDouble()
                ) {
                    value.toLong().toString()
                } else {
                    value.toString()
                }
            }
            JsonReader.Token.BOOLEAN -> reader.nextBoolean().toString()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: String?) {
        if (value == null) writer.nullValue() else writer.value(value)
    }
}
