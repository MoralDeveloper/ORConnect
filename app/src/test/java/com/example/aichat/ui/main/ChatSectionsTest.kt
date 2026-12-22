package com.example.aichat.ui.main

import com.example.aichat.data.chat.ChatSummary
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ChatSectionsTest {

    private val today = LocalDate.of(2026, 12, 22)
    private val zone = ZoneId.of("UTC")

    private fun chat(id: String, daysAgo: Long, pinned: Boolean = false) =
        ChatSummary(id = id, title = id, pinned = pinned, updatedAt = noonDaysAgo(daysAgo))

    private fun noonDaysAgo(days: Long): Long =
        today.minusDays(days).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun chatsAreSectionedByTheDayTheyWereUpdated() {
        val chats = listOf(
            chat("today", 0),
            chat("yesterday", 1),
            chat("last-week-start", 2),
            chat("last-week-end", 7),
            chat("last-month-start", 8),
            chat("last-month-end", 30),
            chat("last-year-start", 31),
            chat("last-year-end", 365),
            chat("older", 366),
        )

        val sections = groupChats(chats, today, zone)

        assertEquals(
            listOf(
                ChatSection.Today,
                ChatSection.Yesterday,
                ChatSection.LastWeek,
                ChatSection.LastMonth,
                ChatSection.LastYear,
                ChatSection.Older,
            ),
            sections.map { it.section },
        )
        assertEquals(listOf("today"), sections[0].chats.map { it.id })
        assertEquals(listOf("yesterday"), sections[1].chats.map { it.id })
        assertEquals(listOf("last-week-start", "last-week-end"), sections[2].chats.map { it.id })
        assertEquals(listOf("last-month-start", "last-month-end"), sections[3].chats.map { it.id })
        assertEquals(listOf("last-year-start", "last-year-end"), sections[4].chats.map { it.id })
        assertEquals(listOf("older"), sections[5].chats.map { it.id })
    }

    @Test
    fun pinnedChatsFormTheirOwnSectionFirst() {
        val chats = listOf(
            chat("pinned-old", 400, pinned = true),
            chat("today", 0),
            chat("pinned-today", 0, pinned = true),
        )

        val sections = groupChats(chats, today, zone)

        assertEquals(listOf(ChatSection.Pinned, ChatSection.Today), sections.map { it.section })
        assertEquals(listOf("pinned-old", "pinned-today"), sections[0].chats.map { it.id })
        assertEquals(listOf("today"), sections[1].chats.map { it.id })
    }

    @Test
    fun aChatWithNoSavedTimeIsOlder() {
        val sections = groupChats(listOf(ChatSummary(id = "legacy", title = "Legacy")), today, zone)

        assertEquals(listOf(ChatSection.Older), sections.map { it.section })
    }

    @Test
    fun aChatUpdatedAfterTodayCountsAsToday() {
        val tomorrow = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val sections = groupChats(listOf(ChatSummary(id = "later", title = "Later", updatedAt = tomorrow)), today, zone)

        assertEquals(listOf(ChatSection.Today), sections.map { it.section })
    }

    @Test
    fun theDayIsTakenInTheGivenTimeZone() {
        val newYork = ZoneId.of("America/New_York")
        // 23:30 on the 21st in New York is already the 22nd in UTC, but still yesterday for a New York user.
        val updatedAt = LocalDateTime.of(2026, 12, 21, 23, 30).atZone(newYork).toInstant().toEpochMilli()

        val sections = groupChats(listOf(ChatSummary(id = "late", title = "Late", updatedAt = updatedAt)), today, newYork)

        assertEquals(listOf(ChatSection.Yesterday), sections.map { it.section })
    }

    @Test
    fun noChatsGiveNoSections() {
        assertEquals(emptyList<ChatSectionChats>(), groupChats(emptyList(), today, zone))
    }
}
