package com.fiqsky.catcontact.data.model

enum class SpamStatus {
    SAFE,
    WARNING,
    SPAM
}

data class PhoneLookupResult(
    val normalizedPhone: String,
    val topTag: String?,
    val tags: List<TagSummary>,
    val totalContributors: Int,
    val spamReportCount: Int,
    val spamStatus: SpamStatus,
    val topSpamCategory: String?,
    val topSpamCategoryCount: Int = 0,
    val comments: List<PhoneComment> = emptyList(),
    val lastUpdated: Long?,
    val hasReportedByCurrentUser: Boolean = false,
    val hasCommentedByCurrentUser: Boolean = false,
    val communityTagCount: Int = 0,
    val communityTopTag: String? = null
) {
    val isFoundInDirectory: Boolean
        get() = tags.isNotEmpty() || spamReportCount > 0 || comments.isNotEmpty()

    fun toPreviewSummary(cachedAt: Long = System.currentTimeMillis()): PhonePreviewSummary {
        return PhonePreviewSummary(
            normalizedPhone = normalizedPhone,
            communityTopTag = communityTopTag,
            communityTagCount = communityTagCount,
            spamStatus = spamStatus,
            spamReportCount = spamReportCount,
            topSpamCategory = topSpamCategory,
            cachedAt = cachedAt
        )
    }
}
