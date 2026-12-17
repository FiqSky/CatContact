package com.fiqsky.catcontact

import com.fiqsky.catcontact.data.model.PhoneComment
import com.fiqsky.catcontact.data.model.SpamCategory
import com.fiqsky.catcontact.data.model.SpamReport
import com.fiqsky.catcontact.data.model.SpamStatus
import com.fiqsky.catcontact.data.repository.PhoneDirectoryRepository
import com.fiqsky.catcontact.ui.search.PhoneCommentAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneDirectoryAggregationTest {

    @Test
    fun `aggregates tags sorted by frequency descending and computes top spam category with count`() {
        val rawTags = mapOf(
            "u1" to "Budi AC",
            "u2" to "budi ac",
            "u3" to "Budi AC",
            "u4" to "Teknisi AC"
        )
        val rawReports = mapOf(
            "u5" to SpamReport(SpamCategory.SPAM.label, 1000L),
            "u6" to SpamReport(SpamCategory.TIDAK_DIKENAL.label, 2000L),
            "u7" to SpamReport(SpamCategory.TIDAK_DIKENAL.label, 3000L),
            "u8" to SpamReport(SpamCategory.PENIPUAN.label, 4000L)
        )

        val result = PhoneDirectoryRepository.aggregateLookupResult(
            normalizedPhone = "6281234567890",
            rawTags = rawTags,
            rawReports = rawReports,
            lastUpdated = 4000L,
            currentUid = "u7"
        )

        assertEquals("Budi AC", result.topTag)
        assertEquals(2, result.tags.size)
        assertEquals(3, result.tags[0].count)
        assertEquals(1, result.tags[1].count)
        assertEquals(4, result.totalContributors)
        assertEquals(4, result.spamReportCount)
        assertEquals(SpamStatus.SPAM, result.spamStatus)
        assertEquals("Tidak Dikenal", result.topSpamCategory)
        assertEquals(2, result.topSpamCategoryCount)
        assertTrue(result.hasReportedByCurrentUser)
    }

    @Test
    fun `returns safe or warning status based on report thresholds`() {
        val safeResult = PhoneDirectoryRepository.aggregateLookupResult(
            normalizedPhone = "628111111111",
            rawTags = mapOf("u1" to "Kantor"),
            rawReports = emptyMap(),
            lastUpdated = 100L,
            currentUid = "u2"
        )
        assertEquals(SpamStatus.SAFE, safeResult.spamStatus)
        assertEquals(0, safeResult.topSpamCategoryCount)
        assertFalse(safeResult.hasReportedByCurrentUser)

        val warningResult = PhoneDirectoryRepository.aggregateLookupResult(
            normalizedPhone = "628111111111",
            rawTags = mapOf("u1" to "Sales"),
            rawReports = mapOf("u2" to SpamReport(SpamCategory.TELEMARKETER.label, 200L)),
            lastUpdated = 200L,
            currentUid = "u3"
        )
        assertEquals(SpamStatus.WARNING, warningResult.spamStatus)
        assertEquals("Telemarketer", warningResult.topSpamCategory)
        assertEquals(1, warningResult.topSpamCategoryCount)
    }

    @Test
    fun `sorts comments newest first and tracks whether current user already commented`() {
        val comments = listOf(
            PhoneComment("u1", "u1", "Andi", true, "Komentar lama", 1000L),
            PhoneComment("u2", "u2", "Budi", true, "Komentar terbaru", 5000L)
        )

        val resultForU1 = PhoneDirectoryRepository.aggregateLookupResult(
            normalizedPhone = "628999999999",
            rawTags = emptyMap(),
            rawReports = emptyMap(),
            rawComments = comments,
            lastUpdated = 5000L,
            currentUid = "u1"
        )

        assertTrue(resultForU1.isFoundInDirectory)
        assertEquals(2, resultForU1.comments.size)
        assertEquals("u2", resultForU1.comments[0].id)
        assertTrue(resultForU1.comments[0].isVerified)
        assertTrue(resultForU1.hasCommentedByCurrentUser)

        val resultForU3 = PhoneDirectoryRepository.aggregateLookupResult(
            normalizedPhone = "628999999999",
            rawTags = emptyMap(),
            rawReports = emptyMap(),
            rawComments = comments,
            lastUpdated = 5000L,
            currentUid = "u3"
        )
        assertFalse(resultForU3.hasCommentedByCurrentUser)
    }

    @Test
    fun `formats comment sender uniquely with 5-char uid prefix and ellipsis`() {
        assertEquals(
            "xYz12...",
            PhoneCommentAdapter.formatContributorDisplay("Kontributor", "xYz12AbCdEf")
        )
        assertEquals(
            "xYz12...",
            PhoneCommentAdapter.formatContributorDisplay("", "xYz12AbCdEf")
        )
        assertEquals(
            "Budi (xYz12...)",
            PhoneCommentAdapter.formatContributorDisplay("Budi", "xYz12AbCdEf")
        )
    }

    @Test
    fun `excludes current user own tag from community tag preview counts`() {
        val onlyOwnTag = PhoneDirectoryRepository.aggregateLookupResult(
            normalizedPhone = "62811223344",
            rawTags = mapOf("me" to "Budi"),
            rawReports = emptyMap(),
            lastUpdated = 100L,
            currentUid = "me"
        )
        assertEquals(0, onlyOwnTag.communityTagCount)
        assertEquals(null, onlyOwnTag.communityTopTag)
        assertFalse(onlyOwnTag.toPreviewSummary().hasCommunityTag)

        val withCommunityTag = PhoneDirectoryRepository.aggregateLookupResult(
            normalizedPhone = "62811223344",
            rawTags = mapOf("me" to "Budi", "other1" to "Budi Teknisi AC", "other2" to "Budi Teknisi AC"),
            rawReports = emptyMap(),
            lastUpdated = 200L,
            currentUid = "me"
        )
        assertEquals(2, withCommunityTag.communityTagCount)
        assertEquals("Budi Teknisi AC", withCommunityTag.communityTopTag)
        assertTrue(withCommunityTag.toPreviewSummary().hasCommunityTag)
    }
}
