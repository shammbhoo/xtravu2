package com.mob.xtravu2.data.repository

import com.mob.xtravu2.data.model.Content
import com.mob.xtravu2.data.model.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentRepository @Inject constructor() {
    
    fun getContentList(): Flow<List<Content>> = flow {
        // In a real app, this would fetch from Supabase or other API
        val contentList = listOf(
            Content(
                id = "1",
                title = "Big Buck Bunny",
                type = ContentType.VIDEO,
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg",
                duration = 596,
                description = "Big Buck Bunny tells the story of a giant rabbit with a heart bigger than himself."
            ),
            Content(
                id = "2",
                title = "Elephant Dream",
                type = ContentType.VIDEO,
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                thumbnailUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ElephantsDream.jpg",
                duration = 634,
                description = "The first Blender Open Movie from 2006."
            ),
            Content(
                id = "3",
                title = "Beautiful Nature",
                type = ContentType.IMAGE,
                url = "https://picsum.photos/800/600?random=1",
                description = "A beautiful random nature image from Picsum"
            ),
            Content(
                id = "4",
                title = "City Landscape",
                type = ContentType.IMAGE,
                url = "https://picsum.photos/800/600?random=2",
                description = "Urban landscape photography"
            ),
            Content(
                id = "5",
                title = "Wikipedia",
                type = ContentType.WEBVIEW,
                url = "https://www.wikipedia.org",
                description = "The free encyclopedia that anyone can edit"
            ),
            Content(
                id = "6",
                title = "Google",
                type = ContentType.WEBVIEW,
                url = "https://www.google.com",
                description = "Search the world's information"
            )
        )
        
        emit(contentList)
    }
    
    fun getContentById(id: String): Flow<Content?> = flow {
        val contentList = getContentList().collect { list ->
            emit(list.find { it.id == id })
        }
    }
    
    fun searchContent(query: String): Flow<List<Content>> = flow {
        val contentList = getContentList().collect { list ->
            val filtered = list.filter { content ->
                content.title.contains(query, ignoreCase = true) ||
                content.description?.contains(query, ignoreCase = true) == true
            }
            emit(filtered)
        }
    }
}
