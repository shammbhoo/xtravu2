package com.mob.xtravu2.utils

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

    // 🔹 1. Expand recurring events before filtering
    val expandedSchedules = scheduleJsonList.map { schedule ->
        val expandedEvents = schedule.events.map { event ->
            // Calculate next occurrence for repeating events
            println("before nextStart::${event.start_time} and before nextEnd::${event.end_time}")
            val nextStart = getNextOccurrence(event.start_time, event.repeated)
            val nextEnd = getNextOccurrence(event.end_time, event.repeated)
           println("nextStart::$nextStart and nextEnd::$nextEnd")
            event.copy(
                start_time = nextStart,
                end_time = nextEnd
            )
        }
        schedule.copy(events = expandedEvents)
    }

    // 🔹 2. Get active schedules
    val activeSchedules = expandedSchedules.filter { schedule ->
        schedule.events.any { !isEventCompleted(it.start_time, it.end_time) }
    }

    if (activeSchedules.isEmpty()) {
        return fallbackPlaylistConfig
    }

    // 🔹 3. Select lowest-priority active schedule
    val currentSchedule = activeSchedules.minByOrNull { it.priority_order }!!
    val nowActiveEvents = currentSchedule.events.filter {
        isNowWithinRange(it.start_time, it.end_time)
    }

    // 🔹 4. If event is active → pick lowest-priority one
    if (nowActiveEvents.isNotEmpty()) {
        val currentEvent = nowActiveEvents.minByOrNull { it.priority_order }!!
        return getPlaylistConfig(currentEvent.playlist_content) ?: fallbackPlaylistConfig
    }

    // 🔹 5. Schedule active but no event → fallback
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
