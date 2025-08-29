package com.mob.xtravu2.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun parseToLocalDateTime(dateTimeStr: String): Calendar {
    // Input format: 2025-08-29T14:28:00+00:00
    val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())
    inputFormat.timeZone = TimeZone.getTimeZone("UTC") // Parse correctly with offset

    val date: Date = inputFormat.parse(dateTimeStr)!!

    // Convert to local timezone using Calendar
    return Calendar.getInstance().apply {
        time = date
    }
}

fun isNowWithinRange(startTime: String, endTime: String): Boolean {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())

    val startDate: Date = format.parse(startTime)!!
    val endDate: Date = format.parse(endTime)!!

    val now = Date() // current local device time

    return now.after(startDate) && now.before(endDate)
}
fun isEventCompleted(startTime: String, endTime: String): Boolean {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())

    val endDate: Date = format.parse(endTime)!!
    val now = Date() // current local time

    return now.after(endDate) // true if current time is past the end time
}