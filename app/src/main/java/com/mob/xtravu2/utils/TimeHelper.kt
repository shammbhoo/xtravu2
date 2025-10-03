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
            return sdf.format(calendar.time)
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

fun getCurrentOccurrence(dateTimeStr: String, repeated: String?): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())
    val calendar = Calendar.getInstance()
    val now = Calendar.getInstance()

    // Parse the passed datetime
    val date = sdf.parse(dateTimeStr) ?: return dateTimeStr
    calendar.time = date
    
    println("🕐 getCurrentOccurrence - Parsed date: $date, Calendar time: ${calendar.time}")
    println("🕐 getCurrentOccurrence - Current time: ${now.time}")

    println("🕐 getCurrentOccurrence - Original: $dateTimeStr, Repeated: $repeated")

    if (repeated.isNullOrBlank() || repeated.lowercase() == "none") {
        println("🕐 getCurrentOccurrence - No repeat, returning original: ${sdf.format(calendar.time)}")
        return sdf.format(calendar.time)
    }

    when (repeated.lowercase()) {
        "daily" -> {
            // Find the current day's occurrence
            println("🕐 getCurrentOccurrence - Daily: Original time ${sdf.format(calendar.time)}")
            println("🕐 getCurrentOccurrence - Daily: Original year=${calendar.get(Calendar.YEAR)}, month=${calendar.get(Calendar.MONTH)}, day=${calendar.get(Calendar.DAY_OF_MONTH)}")
            println("🕐 getCurrentOccurrence - Daily: Current year=${now.get(Calendar.YEAR)}, month=${now.get(Calendar.MONTH)}, day=${now.get(Calendar.DAY_OF_MONTH)}")
            
            // Set to today's date with original time
            calendar.set(Calendar.YEAR, now.get(Calendar.YEAR))
            calendar.set(Calendar.MONTH, now.get(Calendar.MONTH))
            calendar.set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
            
            println("🕐 getCurrentOccurrence - Daily: Today's occurrence ${sdf.format(calendar.time)}")
            println("🕐 getCurrentOccurrence - Daily: Updated year=${calendar.get(Calendar.YEAR)}, month=${calendar.get(Calendar.MONTH)}, day=${calendar.get(Calendar.DAY_OF_MONTH)}")
        }
        "weekdays" -> {
            // Find the current weekday occurrence
            val dayOfWeek = now.get(Calendar.DAY_OF_WEEK)
            if (dayOfWeek != Calendar.SATURDAY && dayOfWeek != Calendar.SUNDAY) {
                // Set to today's date with original time
                calendar.set(Calendar.YEAR, now.get(Calendar.YEAR))
                calendar.set(Calendar.MONTH, now.get(Calendar.MONTH))
                calendar.set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
            } else {
                // Not a weekday, return original time
                return sdf.format(calendar.time)
            }
        }
        "weekends" -> {
            // Find the current weekend occurrence
            val dayOfWeek = now.get(Calendar.DAY_OF_WEEK)
            if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
                // Set to today's date with original time
                calendar.set(Calendar.YEAR, now.get(Calendar.YEAR))
                calendar.set(Calendar.MONTH, now.get(Calendar.MONTH))
                calendar.set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
            } else {
                // Not a weekend, return original time
                return sdf.format(calendar.time)
            }
        }
        "weekly" -> {
            // Find the current week's occurrence
            val originalDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
            val currentDayOfWeek = now.get(Calendar.DAY_OF_WEEK)
            
            println("🕐 getCurrentOccurrence - Weekly: Original day=${originalDayOfWeek}, Current day=${currentDayOfWeek}")
            println("🕐 getCurrentOccurrence - Weekly: Original date=${sdf.format(calendar.time)}")
            
            // Set to today's date first
            calendar.set(Calendar.YEAR, now.get(Calendar.YEAR))
            calendar.set(Calendar.MONTH, now.get(Calendar.MONTH))
            calendar.set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
            
            // Then adjust to the same day of week as the original
            val daysDiff = originalDayOfWeek - currentDayOfWeek
            calendar.add(Calendar.DAY_OF_MONTH, daysDiff)
            
            println("🕐 getCurrentOccurrence - Weekly: Days diff=${daysDiff}, Updated date=${sdf.format(calendar.time)}")
        }
        "monthly" -> {
            // Find the current month's occurrence
            calendar.set(Calendar.YEAR, now.get(Calendar.YEAR))
            calendar.set(Calendar.MONTH, now.get(Calendar.MONTH))
        }
        "yearly" -> {
            // Find the current year's occurrence
            calendar.set(Calendar.YEAR, now.get(Calendar.YEAR))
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
    println("🕐 isNowWithinRange - startTime: $startTime and endTime: $endTime")
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())
    format.timeZone = TimeZone.getDefault() // Use local timezone

    val startDate: Date = format.parse(startTime)!!
    val endDate: Date = format.parse(endTime)!!

    val now = Date() // current local device time

    println("🕐 isNowWithinRange - startDate: $startDate and endDate: $endDate")
    println("🕐 isNowWithinRange - now: $now")
    println("🕐 isNowWithinRange - timezone: ${TimeZone.getDefault().id}")
    
    val isAfterStart = now.after(startDate)
    val isBeforeEnd = now.before(endDate)
    val isInRange = isAfterStart && isBeforeEnd
    
    println("🕐 isNowWithinRange - isAfterStart: $isAfterStart, isBeforeEnd: $isBeforeEnd, isInRange: $isInRange")

    return isInRange
}
fun isEventCompleted(startTime: String, endTime: String): Boolean {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())

    val endDate: Date = format.parse(endTime)!!
    val now = Date() // current local time

    val isCompleted = now.after(endDate)
    println("🕐 isEventCompleted - startTime: $startTime, endTime: $endTime")
    println("🕐 isEventCompleted - endDate: $endDate, now: $now")
    println("🕐 isEventCompleted - isCompleted: $isCompleted")

    return isCompleted // true if current time is past the end time
}
fun getTime(dateTime:String,filterTxt:String): String{
    var dateTime=""

    return dateTime
}
