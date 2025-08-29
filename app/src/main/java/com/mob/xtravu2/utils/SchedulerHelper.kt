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

fun getScheduleJsonConfig(scheduleJsonConfig: ScheduleJsonConfig?, playlistConfig: PlaylistConfig?): PlaylistConfig? {
    try {
        val scheduleJsonList = scheduleJsonConfig?.schedule_json ?: return playlistConfig // return fallback if null

        // 🔹 Stop if all schedules are completed
        if (scheduleJsonList.all { schedule -> schedule.events.all { it.isPlaying } }) {
            println("✅ All schedules and their events are completed")
            return playlistConfig
        }

        // 🔹 Iterate schedules in priority order
        val sortedSchedules = scheduleJsonList.sortedBy { it.priority_order }

        var foundActiveEvent = false

        for ((scheduleIndex, schedule) in sortedSchedules.withIndex()) {
            if (schedule.priority_order == curSchedulePriorityOrder) {
                println("Matched schedule priority = ${schedule.priority_order}")

                val scheduleEvents = schedule.events

                // All events of this schedule are completed
                if (scheduleEvents.all { it.isPlaying }) {
                    println("✅ All events of schedule ${schedule.priority_order} are done")
                    curSchedulePriorityOrder++       // move to next schedule
                    curEventPriorityOrder = 0        // reset event order
                    continue
                }

                // 🔹 Iterate events of current schedule
                for ((eventIndex, event) in scheduleEvents.withIndex()) {
                    if (eventIndex == curEventPriorityOrder && event.isPlaying && isEventCompleted(event.start_time, event.end_time)) {
                        curEventPriorityOrder++ // move to next event
                        return null
                    }
                    if (eventIndex == curEventPriorityOrder && !event.isPlaying && isNowWithinRange(event.start_time, event.end_time)) {
                        schedule.isPlaying = true
                        event.isPlaying = true
                        foundActiveEvent = true
                        return getPlaylistConfig(event.playlist_content) // ✅ Play event content
                    }
                }
            }
        }

        // 🔹 If no active event found in schedules → return fallback playlistConfig
        if (!foundActiveEvent) {
            println("⏳ No active schedule event found → returning fallback playlistConfig")
            return playlistConfig
        }

    } catch (e: Exception) {
        e.printStackTrace()
    }
    return playlistConfig // default fallback
}




fun getPlaylistConfig(serverConfig: PlaylistContent): PlaylistConfig{

    val fullScreenContainer = PlayerContainer(
        pos_x = 0,
        pos_y = 0,
        pos_z = 0,
        player_width = serverConfig.playlist_width,
        player_height = serverConfig.playlist_height,
        playlist = serverConfig.playlist,
        id = 0
    )

    return PlaylistConfig(
        player_type = "fullscreen",
        version = 1,
        playlist = listOf(fullScreenContainer)
    )
}
