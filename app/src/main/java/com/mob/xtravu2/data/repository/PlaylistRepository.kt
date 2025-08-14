package com.mob.xtravu2.data.repository

import com.mob.xtravu2.data.model.PlaylistConfig
import com.mob.xtravu2.data.model.PlayerContainer
import com.mob.xtravu2.data.model.PlaylistItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONObject

@Singleton
class PlaylistRepository @Inject constructor() {
    
    fun getPlaylistConfig(): Flow<PlaylistConfig> = flow {
        // In a real app, this would fetch from API or local storage
        // For now, we'll use the sample data from the JSON
        val samplePlaylistConfig = createSamplePlaylistConfig()
        emit(samplePlaylistConfig)
    }
    
    fun getPlayerContainers(): Flow<List<PlayerContainer>> = flow {
        val config = createSamplePlaylistConfig()
        emit(config.playlist)
    }
    
    private fun createSamplePlaylistConfig(): PlaylistConfig {
        return PlaylistConfig(
            container_height = 1080,
            container_width = 1920,
            player_type = "mediaplayer",
            version = 101,
            mqtt_username = "admin",
            mqtt_password = "public",
            mqtt_host_url = "tcp://192.168.31.961:1883",
            ftpp_url = "http:google.com",
            playlist = listOf(
                PlayerContainer(
                    pos_x = 0,
                    pos_y = 0,
                    pos_z = 10,
                    player_width = 500,
                    player_height = 500,
                    playlist = listOf(
                        PlaylistItem(
                            name = "menu_image",
                            subTitle = "menu_image",
                            url = "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//menu_image.png",
                            thumbnailImage = "",
                            type = "image",
                            duration = "5",
                            resize_mode = "",
                            orientation = "",
                            deviceId = "",
                            lastModified = "",
                            id = 0
                        ),
                        PlaylistItem(
                            name = "SampleVideo_1280x720_10mb",
                            subTitle = "SampleVideo_1280x720_10mb",
                            url = "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//SampleVideo_1280x720_10mb%20(1).mp4",
                            thumbnailImage = "",
                            type = "video",
                            duration = "10",
                            resize_mode = "",
                            orientation = "",
                            deviceId = "",
                            lastModified = "",
                            id = 1
                        ),
                        PlaylistItem(
                            name = "SampleVideo_1280x720_10mb",
                            subTitle = "SampleVideo_1280x720_10mb",
                            url = "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//WhatsApp%20Video%202024-11-05%20at%203.12.35%20PM.mp4",
                            thumbnailImage = "",
                            type = "video",
                            duration = "10",
                            resize_mode = "",
                            orientation = "",
                            deviceId = "",
                            lastModified = "",
                            id = 2
                        ),
                        PlaylistItem(
                            name = "webpage",
                            subTitle = "webpage",
                            url = "https://www.google.com/",
                            thumbnailImage = "",
                            type = "webpage",
                            duration = "30",
                            resize_mode = "",
                            orientation = "",
                            deviceId = "",
                            lastModified = "",
                            id = 3
                        )
                    )
                )/*,
                PlayerContainer(
                    pos_x = 500,
                    pos_y = 500,
                    pos_z = 0,
                    player_width = 200,
                    player_height = 200,
                    playlist = listOf(
                        PlaylistItem(
                            name = "menu_image",
                            subTitle = "menu_image",
                            url = "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//menu_image.png",
                            thumbnailImage = "",
                            type = "image",
                            duration = "5",
                            resize_mode = "",
                            orientation = "",
                            deviceId = "",
                            lastModified = "",
                            id = 0
                        ),
                        PlaylistItem(
                            name = "SampleVideo_1280x720_10mb",
                            subTitle = "SampleVideo_1280x720_10mb",
                            url = "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//SampleVideo_1280x720_10mb%20(1).mp4",
                            thumbnailImage = "",
                            type = "video",
                            duration = "10",
                            resize_mode = "",
                            orientation = "",
                            deviceId = "",
                            lastModified = "",
                            id = 1
                        ),
                        PlaylistItem(
                            name = "SampleVideo_1280x720_10mb",
                            subTitle = "SampleVideo_1280x720_10mb",
                            url = "https://rurwpuzxhtfcrvnsayyt.supabase.co/storage/v1/object/public/test//WhatsApp%20Video%202024-11-05%20at%203.12.35%20PM.mp4",
                            thumbnailImage = "",
                            type = "video",
                            duration = "10",
                            resize_mode = "",
                            orientation = "",
                            deviceId = "",
                            lastModified = "",
                            id = 2
                        )
                    )
                )*/
            )
        )
    }
    
    suspend fun loadPlaylistFromJson(jsonString: String): PlaylistConfig? {
        return try {
            val jsonObject = JSONObject(jsonString)
            parsePlaylistConfig(jsonObject)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    private fun parsePlaylistConfig(jsonObject: JSONObject): PlaylistConfig {
        val playlistArray = jsonObject.getJSONArray("playlist")
        val playerContainers = mutableListOf<PlayerContainer>()
        
        for (i in 0 until playlistArray.length()) {
            val containerObj = playlistArray.getJSONObject(i)
            val containerPlaylistArray = containerObj.getJSONArray("playlist")
            val playlistItems = mutableListOf<PlaylistItem>()
            
            for (j in 0 until containerPlaylistArray.length()) {
                val itemObj = containerPlaylistArray.getJSONObject(j)
                playlistItems.add(
                    PlaylistItem(
                        name = itemObj.getString("name"),
                        subTitle = itemObj.getString("subTitle"),
                        url = itemObj.getString("url"),
                        thumbnailImage = itemObj.optString("thumbnailImage", ""),
                        type = itemObj.getString("type"),
                        duration = itemObj.getString("duration"),
                        resize_mode = itemObj.optString("resize_mode", ""),
                        orientation = itemObj.optString("orientation", ""),
                        deviceId = itemObj.optString("deviceId", ""),
                        lastModified = itemObj.optString("lastModified", ""),
                        id = itemObj.getInt("id")
                    )
                )
            }
            
            playerContainers.add(
                PlayerContainer(
                    pos_x = containerObj.getInt("pos_x"),
                    pos_y = containerObj.getInt("pos_y"),
                    pos_z = containerObj.getInt("pos_z"),
                    player_width = containerObj.getInt("player_width"),
                    player_height = containerObj.getInt("player_height"),
                    playlist = playlistItems,
                    id = i
                )
            )
        }
        
        return PlaylistConfig(
            container_height = jsonObject.getInt("container_height"),
            container_width = jsonObject.getInt("container_width"),
            player_type = jsonObject.getString("player_type"),
            version = jsonObject.getInt("version"),
            mqtt_username = jsonObject.getString("mqtt_username"),
            mqtt_password = jsonObject.getString("mqtt_password"),
            mqtt_host_url = jsonObject.getString("mqtt_host_url"),
            ftpp_url = jsonObject.getString("ftpp_url"),
            playlist = playerContainers
        )
    }
}
