package com.mob.xtravu2.utils

import com.google.gson.Gson
import com.mob.xtravu2.data.model.Event
import com.mob.xtravu2.data.model.PlayerContainer
import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.PlaylistContent
import com.mob.xtravu2.data.model.ScheduleJsonConfig
import com.mob.xtravu2.utils.ScheduleConstants.curEventPriorityOrder
import com.mob.xtravu2.utils.ScheduleConstants.curSchedulePriorityOrder

object ScheduleConstants {
    var curSchedulePriorityOrder:Int=0
    var curEventPriorityOrder:Int=0
}

// Keep track of playback stack
private val playbackStack: ArrayDeque<PlaylistConfig> = ArrayDeque()

fun getScheduleJsonConfigByStack(
    scheduleJsonConfig: ScheduleJsonConfig?,
    fallbackPlaylistConfig: PlaylistConfig?
): PlaylistConfig? {
    try {
        val scheduleJsonList = scheduleJsonConfig?.schedule_json ?: return fallbackPlaylistConfig

        // 🔹 Stop if all schedules are completed
        if (scheduleJsonList.all { schedule -> schedule.events.all { it.isPlaying } }) {
            println("✅ All schedules and events are completed")
            return fallbackPlaylistConfig
        }

        // 🔹 Iterate schedules in priority order
        val sortedSchedules = scheduleJsonList.sortedBy { it.priority_order }

        for (schedule in sortedSchedules) {
            if (schedule.priority_order == curSchedulePriorityOrder) {
                val scheduleEvents = schedule.events

                // All events of this schedule are completed → fallback
                if (scheduleEvents.all { it.isPlaying }) {
                    println("✅ All events of schedule ${schedule.priority_order} are done")
                    curSchedulePriorityOrder++
                    curEventPriorityOrder = 0
                    // Return fallback after finishing this schedule
                    if (playbackStack.isNotEmpty()) {
                        playbackStack.removeLast() // remove current schedule
                    }
                    return playbackStack.lastOrNull() ?: fallbackPlaylistConfig
                }

                // 🔹 Check current event
                for ((eventIndex, event) in scheduleEvents.withIndex()) {
                    if (eventIndex == curEventPriorityOrder &&
                        event.isPlaying &&
                        isEventCompleted(event.start_time, event.end_time)
                    ) {
                        curEventPriorityOrder++
                        return null
                    }

                    if (eventIndex == curEventPriorityOrder &&
                        !event.isPlaying &&
                        isNowWithinRange(event.start_time, event.end_time)
                    ) {
                        schedule.isPlaying = true
                        event.isPlaying = true

                        val activeConfig = getPlaylistConfig(event.playlist_content)
                        if (activeConfig != null) {
                            playbackStack.addLast(activeConfig) // push new active config
                            return activeConfig
                        }
                    }
                }
            }
        }

        // 🔹 No active schedule → fallback
        println("⏳ No active schedule event → returning fallback playlistConfig")
        if (playbackStack.isEmpty()) {
            playbackStack.addLast(fallbackPlaylistConfig!!)
        }
        return playbackStack.lastOrNull()

    } catch (e: Exception) {
        e.printStackTrace()
    }
    return fallbackPlaylistConfig
}

fun getScheduleJsonConfigOld(
    scheduleJsonConfig: ScheduleJsonConfig?,
    fallbackPlaylistConfig: PlaylistConfig?
): PlaylistConfig? {
    val scheduleJsonList = scheduleJsonConfig?.schedule_json ?: return fallbackPlaylistConfig

    // 🔹 1. Find schedules that have any event still active or upcoming
    val activeSchedules = scheduleJsonList.filter { schedule ->
        schedule.events.any { !isEventCompleted(it.start_time, it.end_time) }
    }

    // 🔹 2. No active schedules at all → fallback loops
    if (activeSchedules.isEmpty()) {
        println("⏳ No active schedules → fallback looping")
        return fallbackPlaylistConfig
    }

    // 🔹 3. Pick the lowest-priority active schedule
    val currentSchedule = activeSchedules.minByOrNull { it.priority_order }!!
    val nowActiveEvents = currentSchedule.events.filter { isNowWithinRange(it.start_time, it.end_time) }

    // 🔹 4. At least one active event → pick lowest-priority event
    if (nowActiveEvents.isNotEmpty()) {
        val currentEvent = nowActiveEvents.minByOrNull { it.priority_order }!!

        if (!currentEvent.isPlaying) {
            println("▶️ Starting schedule=${currentSchedule.priority_order}, event=${currentEvent.priority_order}")
            currentEvent.isPlaying = true
            currentSchedule.isPlaying = true
            return getPlaylistConfig(currentEvent.playlist_content) ?: fallbackPlaylistConfig ?: fallbackPlaylistConfig
        }

        // Event already playing but check if completed
        if (isEventCompleted(currentEvent.start_time, currentEvent.end_time)) {
            println("✅ Event ${currentEvent.priority_order} finished → fallback until next")
            return fallbackPlaylistConfig
        }

        // Still within this event → keep playing
        return null
    }

    // 🔹 5. Schedule active but no event currently in range → fallback loops until next event
    println("⏳ Schedule ${currentSchedule.priority_order} active but no running event → fallback looping")
    return fallbackPlaylistConfig
}
/*fun getScheduleJsonConfig(
    scheduleJsonConfig: ScheduleJsonConfig?,
    fallbackPlaylistConfig: PlaylistConfig?
): PlaylistConfig? {
    val scheduleJsonList = scheduleJsonConfig?.schedule_json ?: return fallbackPlaylistConfig

    // 🔹 1. Get active schedules
    val activeSchedules = scheduleJsonList.filter { schedule ->
        schedule.events.any { !isEventCompleted(it.start_time, it.end_time) }
    }

    if (activeSchedules.isEmpty()) {
        return fallbackPlaylistConfig
    }

    // 🔹 2. Select lowest-priority active schedule
    val currentSchedule = activeSchedules.minByOrNull { it.priority_order }!!
    val nowActiveEvents = currentSchedule.events.filter { isNowWithinRange(it.start_time, it.end_time) }

    // 🔹 3. If event is active → pick lowest-priority one
    if (nowActiveEvents.isNotEmpty()) {
        val currentEvent = nowActiveEvents.minByOrNull { it.priority_order }!!
        return getPlaylistConfig(currentEvent.playlist_content) ?: fallbackPlaylistConfig
    }

    // 🔹 4. Schedule active but no event → fallback
    return fallbackPlaylistConfig
}*/
fun getScheduleJsonConfig(
    scheduleJsonConfig: ScheduleJsonConfig?,
    fallbackPlaylistConfig: PlaylistConfig?
): PlaylistConfig? {

    val scheduleJsonList = scheduleJsonConfig?.schedule_json ?: return fallbackPlaylistConfig

    println("scheduler config scheduellist item::${Gson().toJson(scheduleJsonConfig.schedule_json.get(1))}")
    println("🕐 Scheduler - Processing ${scheduleJsonList.size} schedules")
    println("🕐 Scheduler - Fallback playlist config: $fallbackPlaylistConfig")
    
    // Debug: Show current time
    val currentTime = java.util.Date()
    println("🕐 Scheduler - Current time: $currentTime")

    // 🔹 1. Expand recurring events and filter out completed events
    val expandedSchedules = scheduleJsonList.map { schedule ->
        println("🕐 Scheduler - 📋 RAW SCHEDULE DATA: ${schedule.schedule_name}")
        println("🕐 Scheduler -   Schedule Priority: ${schedule.priority_order}")
        println("🕐 Scheduler -   Total Events: ${schedule.events.size}")
        schedule.events.forEach { event ->
            println("🕐 Scheduler -     Event: ${event.playlist_name} (ID: ${event.event_id})")
            println("🕐 Scheduler -       Priority: ${event.priority_order}, Time: ${event.start_time} to ${event.end_time}")
        }
        
        val expandedEvents = schedule.events.mapNotNull { event ->
            println("🕐 Scheduler - Processing event: ${event.start_time} to ${event.end_time}, repeated: ${event.repeated}")
            
            // For "none" repeated events, check if they're still active (not completed)
            if (event.repeated.isNullOrBlank() || event.repeated.lowercase() == "none") {
                val isCompleted = isEventCompleted(event.start_time, event.end_time)
                println("🕐 Scheduler - None repeated event, isCompleted: $isCompleted")
                if (isCompleted) {
                    // Event is completed, return null to exclude it from active events
                    null
                } else {
                    // Event is still active, use original times
                    println("🕐 Scheduler - None repeated event still active: ${event.start_time} to ${event.end_time}")
                    event
                }
            } else {
                // For recurring events, get current occurrence
                val currentStart = getCurrentOccurrence(event.start_time, event.repeated)
                val currentEnd = getCurrentOccurrence(event.end_time, event.repeated)
                println("🕐 Scheduler - Expanded recurring event: $currentStart to $currentEnd")
                event.copy(
                    start_time = currentStart,
                    end_time = currentEnd
                )
            }
        }
        println("🕐 Scheduler - Schedule ${schedule.priority_order} has ${expandedEvents.size} active events after filtering")
        schedule.copy(events = expandedEvents)
    }

    // 🔹 2. Filter out schedules that have no active events (all events completed)
    val activeSchedules = expandedSchedules.filter { schedule ->
        schedule.events.isNotEmpty() // Only schedules with active events
    }
    
    println("🕐 Scheduler - Active schedules after filtering: ${activeSchedules.size}")
    activeSchedules.forEach { schedule ->
        println("🕐 Scheduler -   Schedule ${schedule.priority_order}: ${schedule.events.size} active events")
    }

    // 🔹 3. If no active schedules → fallback
    if (activeSchedules.isEmpty()) {
        println("🕐 Scheduler - No active schedules, returning fallback playlist")
        return fallbackPlaylistConfig
    }

    // 🔹 4. Sort schedules by priority_order (lower number = higher priority)
    val sortedSchedules = activeSchedules.sortedBy { it.priority_order }
    println("🕐 Scheduler - Schedules sorted by priority: ${sortedSchedules.map { "${it.priority_order}(${it.events.size} events)" }}")

    // 🔹 5. Check each schedule in priority order and find the first event that matches current time
    for (schedule in sortedSchedules) {
        println("🕐 Scheduler - ========================================")
        println("🕐 Scheduler - Checking schedule ${schedule.priority_order}")
        println("🕐 Scheduler - Schedule name: ${schedule.schedule_name}")
        println("🕐 Scheduler - Total events in schedule: ${schedule.events.size}")
        
        // Stop any events that are completed
        schedule.events.forEach { event ->
            if (event.isPlaying && isEventCompleted(event.start_time, event.end_time)) {
                println("🕐 Scheduler - Event ${event.priority_order} completed, stopping")
                event.isPlaying = false
            }
        }
        
        // Sort events by priority_order (lower number = higher priority)
        val sortedEvents = schedule.events.sortedBy { it.priority_order }
        println("🕐 Scheduler - Events sorted by priority: ${sortedEvents.map { "${it.priority_order}" }}")
        
        // Check each event in priority order to find the first one that matches current time
        for (event in sortedEvents) {
            val isInTimeRange = isNowWithinRange(event.start_time, event.end_time)
            val isNotCompleted = !isEventCompleted(event.start_time, event.end_time)
            
            println("🕐 Scheduler - Event ${event.priority_order}: time=${event.start_time} to ${event.end_time}, isInRange=$isInTimeRange, isNotCompleted=$isNotCompleted")
            
            if (isInTimeRange && isNotCompleted) {
                // Found an event that matches current time - this is the one to play
                println("🕐 Scheduler - 🎯 SELECTED EVENT:")
                println("🕐 Scheduler -   Event ID: ${event.event_id}")
                println("🕐 Scheduler -   Playlist: ${event.playlist_name}")
                println("🕐 Scheduler -   Priority: ${event.priority_order}")
                println("🕐 Scheduler -   Time: ${event.start_time} to ${event.end_time}")
                
                // Stop all other events in this schedule that are currently playing
                schedule.events.forEach { otherEvent ->
                    if (otherEvent != event && otherEvent.isPlaying) {
                        println("🕐 Scheduler - Stopping event ${otherEvent.priority_order} (was playing, now replaced by higher priority)")
                        otherEvent.isPlaying = false
                    }
                }
                
                // Start the selected event if not already playing
                if (!event.isPlaying) {
                    println("🕐 Scheduler - Starting event ${event.priority_order}")
                    event.isPlaying = true
                    schedule.isPlaying = true
                }
                
                val currentPlaylist = getPlaylistConfig(event.playlist_content)
                
                println("🕐 Scheduler - ✅ SELECTED: Schedule ${schedule.priority_order}, Event ${event.priority_order}")
                println("🕐 Scheduler - Event time: ${event.start_time} to ${event.end_time}")
                println("🕐 Scheduler - Playlist: $currentPlaylist")
                return currentPlaylist
            }
        }
        
        // If we reach here, this schedule has no events currently in time range
        println("🕐 Scheduler - Schedule ${schedule.priority_order} has no events currently in time range")
    }

    // 🔹 6. If no events match current time in any schedule → fallback
    println("🕐 Scheduler - ========================================")
    println("🕐 Scheduler - No events match current time, returning fallback playlist")
    println("🕐 Scheduler - Total schedules checked: ${sortedSchedules.size}")
    sortedSchedules.forEach { schedule ->
        println("🕐 Scheduler - Schedule ${schedule.priority_order}: ${schedule.events.size} events")
    }
    return fallbackPlaylistConfig
}




/*Behavior Recap

12:30–1:00 → if B has event, play it.

1:00–2:00 → A (priority 0) overrides B.

2:00–3:00 → B resumes (if still active).

3:00–4:00 → fallback loops. ✅

4:00–6:00 → C plays.

After 6:00 → fallback loops forever. ✅*/

/*fun getScheduleJsonConfig(
    scheduleJsonConfig: ScheduleJsonConfig?,
    fallbackPlaylistConfig: PlaylistConfig?
): PlaylistConfig? {
    val scheduleJsonList = scheduleJsonConfig?.schedule_json ?: return fallbackPlaylistConfig

    // 🔹 1. Get active schedules
    val activeSchedules = scheduleJsonList.filter { schedule ->
        schedule.events.any { !isEventCompleted(it.start_time, it.end_time) }
    }

    if (activeSchedules.isEmpty()) {
        return fallbackPlaylistConfig
    }

    // 🔹 2. Select lowest-priority active schedule
    val currentSchedule = activeSchedules.minByOrNull { it.priority_order }!!
    val nowActiveEvents = currentSchedule.events.filter { isNowWithinRange(it.start_time, it.end_time) }

    // 🔹 3. If event is active → pick lowest-priority one
    if (nowActiveEvents.isNotEmpty()) {
        val currentEvent = nowActiveEvents.minByOrNull { it.priority_order }!!
        return getPlaylistConfig(currentEvent.playlist_content) ?: fallbackPlaylistConfig
    }

    // 🔹 4. Schedule active but no event → fallback
    return fallbackPlaylistConfig
}*/


// New function that returns both playlist config and updated schedule config
fun getScheduleJsonConfigWithState(
    scheduleJsonConfig: ScheduleJsonConfig?,
    fallbackPlaylistConfig: PlaylistConfig?
): Pair<PlaylistConfig?, ScheduleJsonConfig?> {
    val playlistConfig = getScheduleJsonConfig(scheduleJsonConfig, fallbackPlaylistConfig)
    return Pair(playlistConfig, scheduleJsonConfig)
}

fun getPlaylistConfig(serverConfig: PlaylistContent?): PlaylistConfig? {
    if (serverConfig == null) return null

    val fullScreenContainer = PlayerContainer(
        pos_x = 0,
        pos_y = 0,
        pos_z = 0,
        player_width = serverConfig.playlist_width ?: 1920, // Default to 1920 if null
        player_height = serverConfig.playlist_height ?: 1080, // Default to 1080 if null
        playlist = serverConfig.playlist,
        id = 0
    )

    return PlaylistConfig(
        player_type = "fullscreen",
        version = 1,
        playlist = listOf(fullScreenContainer)
    )
}
