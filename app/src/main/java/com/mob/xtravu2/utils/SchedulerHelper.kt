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

    // 🔹 1. Expand recurring events before filtering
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

    // 🔹 2. Sort schedules by priority_order (lower number = higher priority)
    val sortedSchedules = expandedSchedules.sortedBy { it.priority_order }
    println("🕐 Scheduler - Schedules sorted by priority: ${sortedSchedules.map { "${it.priority_order}(${it.events.size} events)" }}")

    // 🔹 3. Check each schedule in priority order - CRITICAL: Higher priority schedules take precedence
    for (schedule in sortedSchedules) {
        println("🕐 Scheduler - ========================================")
        println("🕐 Scheduler - Checking schedule ${schedule.priority_order}")
        println("🕐 Scheduler - Schedule name: ${schedule.schedule_name}")
        println("🕐 Scheduler - Total events in schedule: ${schedule.events.size}")
        
        // Check if this schedule has any active events (not completed)
        // Also stop any events that are completed
        schedule.events.forEach { event ->
            if (event.isPlaying && isEventCompleted(event.start_time, event.end_time)) {
                println("🕐 Scheduler - Event ${event.priority_order} completed, stopping")
                event.isPlaying = false
            }
        }
        
        val activeEvents = schedule.events.filter { !isEventCompleted(it.start_time, it.end_time) }
        println("🕐 Scheduler - Schedule ${schedule.priority_order} has ${activeEvents.size} active events")
        
        if (activeEvents.isEmpty()) {
            println("🕐 Scheduler - Schedule ${schedule.priority_order} has no active events, skipping")
            continue
        }

        // Find events that are currently in time range within this schedule
        val nowActiveEvents = activeEvents.filter { isNowWithinRange(it.start_time, it.end_time) }
        println("🕐 Scheduler - Schedule ${schedule.priority_order} has ${nowActiveEvents.size} events currently in time range")
        
        // Log all currently active events for debugging
        nowActiveEvents.forEach { event ->
            println("🕐 Scheduler - Active event: priority=${event.priority_order}, Event ID=${event.event_id}, Playlist=${event.playlist_name}, time=${event.start_time} to ${event.end_time}")
        }
        
        // Additional debugging: Check if events are being filtered correctly
        println("🕐 Scheduler - DEBUGGING: All active events in schedule ${schedule.priority_order}:")
        activeEvents.forEach { event ->
            val isInRange = isNowWithinRange(event.start_time, event.end_time)
            println("🕐 Scheduler -   Event priority=${event.priority_order}, time=${event.start_time} to ${event.end_time}, isInRange=$isInRange")
        }
        
        // CRITICAL FIX: If this higher priority schedule has any active events (even if not currently in range),
        // we should NOT proceed to lower priority schedules until this one is completely done
        if (activeEvents.isNotEmpty()) {
            if (nowActiveEvents.isNotEmpty()) {
                // ENHANCED LOGIC: Handle overlapping events within the same schedule
                // Sort events by priority_order (lower number = higher priority) and then by start time
                val sortedActiveEvents = nowActiveEvents.sortedWith(compareBy<Event> { it.priority_order }.thenBy { it.start_time })
                
                println("🕐 Scheduler - Sorted active events by priority:")
                sortedActiveEvents.forEachIndexed { index, event ->
                    println("🕐 Scheduler -   ${index + 1}. Priority=${event.priority_order}, Event ID=${event.event_id}, Playlist=${event.playlist_name}, Time=${event.start_time} to ${event.end_time}, isPlaying=${event.isPlaying}")
                }
                
                // Pick the event with highest priority (lowest priority_order number)
                val currentEvent = sortedActiveEvents.first()
                
                println("🕐 Scheduler - 🎯 SELECTED EVENT:")
                println("🕐 Scheduler -   Event ID: ${currentEvent.event_id}")
                println("🕐 Scheduler -   Playlist: ${currentEvent.playlist_name}")
                println("🕐 Scheduler -   Priority: ${currentEvent.priority_order}")
                println("🕐 Scheduler -   Time: ${currentEvent.start_time} to ${currentEvent.end_time}")
                
                // CRITICAL FIX: Manage isPlaying state properly
                // Stop all other events in this schedule that are currently playing
                schedule.events.forEach { event ->
                    if (event != currentEvent && event.isPlaying) {
                        println("🕐 Scheduler - Stopping event ${event.priority_order} (was playing, now replaced by higher priority)")
                        event.isPlaying = false
                    }
                }
                
                // Start the selected event if not already playing
                if (!currentEvent.isPlaying) {
                    println("🕐 Scheduler - Starting event ${currentEvent.priority_order}")
                    currentEvent.isPlaying = true
                    schedule.isPlaying = true
                }
                
                val currentPlaylist = getPlaylistConfig(currentEvent.playlist_content)
                
                println("🕐 Scheduler - ✅ SELECTED: Schedule ${schedule.priority_order}, Event ${currentEvent.priority_order}")
                println("🕐 Scheduler - Event time: ${currentEvent.start_time} to ${currentEvent.end_time}")
                println("🕐 Scheduler - Playlist: $currentPlaylist")
                return currentPlaylist
            } else {
                // This schedule has active events but none currently in time range
                // Continue to check lower priority schedules instead of returning fallback
                println("🕐 Scheduler - Schedule ${schedule.priority_order} has active events but none in current time range")
                println("🕐 Scheduler - Checking lower priority schedules...")
                // Don't return fallback, continue to next schedule
            }
        }
    }

    // 🔹 4. If no schedule has any active events → fallback
    println("🕐 Scheduler - ========================================")
    println("🕐 Scheduler - No schedules have active events, returning fallback playlist")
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
