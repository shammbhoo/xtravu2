package com.mob.xtravu2.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun getNextOccurrence(dateTimeStr: String, repeated: String?): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())
    val calendar = Calendar.getInstance()

    // Parse the passed datetime
    val date = sdf.parse(dateTimeStr) ?: return dateTimeStr
    calendar.time = date

    if (repeated.isNullOrBlank()) {
        return sdf.format(calendar.time)
    }

    when (repeated.lowercase()) {
        "none" -> {
            sdf.format(calendar.time)
        }
        "daily" -> {
            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }
        "weekdays" -> {
            while (true) {
                calendar.add(Calendar.DAY_OF_MONTH, 1)
                val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
                if (dayOfWeek != Calendar.SATURDAY && dayOfWeek != Calendar.SUNDAY) {
                    break
                }
            }
        }
        "weekends" -> {
            while (true) {
                calendar.add(Calendar.DAY_OF_MONTH, 1)
                val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
                if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
                    break
                }
            }
        }

        "weekly" -> {
            calendar.add(Calendar.WEEK_OF_YEAR, 1)
        }

        "monthly" -> {
            calendar.add(Calendar.MONTH, 1)
        }

        "yearly" -> {
            calendar.add(Calendar.YEAR, 1)
        }
    }

    return sdf.format(calendar.time)
}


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
    println("startTime::$startTime and endTime::$endTime")
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())

    val startDate: Date = format.parse(startTime)!!
    val endDate: Date = format.parse(endTime)!!

    val now = Date() // current local device time

    println("startDate::$startDate and endDate::$endDate")

    println("now::$now")

    return now.after(startDate) && now.before(endDate)
}
fun isEventCompleted(startTime: String, endTime: String): Boolean {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())

    val endDate: Date = format.parse(endTime)!!
    val now = Date() // current local time

    return now.after(endDate) // true if current time is past the end time
}
fun getTime(dateTime:String,filterTxt:String): String{
    var dateTime=""

    return dateTime
}
