package com.fiqsky.catcontact.data.repository

import com.fiqsky.catcontact.data.model.AnalyticsAction
import com.fiqsky.catcontact.data.model.PhoneComment
import com.fiqsky.catcontact.data.model.PhoneLookupResult
import com.fiqsky.catcontact.data.model.PhonePreviewSummary
import com.fiqsky.catcontact.data.model.SpamCategory
import com.fiqsky.catcontact.data.model.SpamReport
import com.fiqsky.catcontact.data.model.SpamStatus
import com.fiqsky.catcontact.data.model.TagSummary
import com.fiqsky.catcontact.data.model.UserSyncInfo
import com.fiqsky.catcontact.data.remote.FirebaseService
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PhoneDirectoryRepository(private val firebaseService: FirebaseService) {

    /**
     * O(1) lookup langsung ke path spesifik phone_directory/{normalizedPhone}.
     * Tidak pernah melakukan query/read pada root phone_directory.
     */
    suspend fun lookupPhoneNumber(
        normalizedPhone: String,
        currentUid: String?
    ): Result<PhoneLookupResult> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = firebaseService.getRootReference()
                .child(NODE_PHONE_DIRECTORY)
                .child(normalizedPhone)
                .get()
                .await()

            if (!snapshot.exists()) {
                return@runCatching PhoneLookupResult(
                    normalizedPhone = normalizedPhone,
                    topTag = null,
                    tags = emptyList(),
                    totalContributors = 0,
                    spamReportCount = 0,
                    spamStatus = SpamStatus.SAFE,
                    topSpamCategory = null,
                    comments = emptyList(),
                    lastUpdated = null,
                    hasReportedByCurrentUser = false,
                    hasCommentedByCurrentUser = false
                )
            }

            val rawTags = parseRawTags(snapshot.child(NODE_TAGS))
            val rawReports = parseRawReports(snapshot.child(NODE_SPAM_REPORTS))

            val comments = mutableListOf<PhoneComment>()
            snapshot.child(NODE_COMMENTS).children.forEach { child ->
                val commentKey = child.key ?: return@forEach
                val senderUid = child.child(FIELD_SENDER_UID).getValue(String::class.java).orEmpty()
                val senderAlias =
                    child.child(FIELD_SENDER_ALIAS).getValue(String::class.java).orEmpty()
                val isVerified =
                    child.child(FIELD_IS_VERIFIED).getValue(Boolean::class.java) ?: false
                val text = child.child(FIELD_COMMENT_TEXT).getValue(String::class.java).orEmpty()
                val timestamp = child.child(FIELD_TIMESTAMP).getValue(Long::class.java) ?: 0L

                if (text.isNotBlank() && senderUid.isNotBlank()) {
                    comments.add(
                        PhoneComment(
                            id = commentKey,
                            senderUid = senderUid,
                            senderAlias = senderAlias,
                            isVerified = isVerified,
                            text = text,
                            timestamp = timestamp
                        )
                    )
                }
            }

            val lastUpdated = snapshot.child(NODE_LAST_UPDATED).getValue(Long::class.java)

            aggregateLookupResult(
                normalizedPhone = normalizedPhone,
                rawTags = rawTags,
                rawReports = rawReports,
                rawComments = comments,
                lastUpdated = lastUpdated,
                currentUid = currentUid
            )
        }
    }

    /**
     * Pengambilan ringkas O(1) khusus untuk tab Kontak:
     * hanya membaca tags & spam_reports tanpa mengunduh daftar komentar agar hemat kuota.
     */
    suspend fun lookupPhonePreview(
        normalizedPhone: String,
        currentUid: String?
    ): Result<PhonePreviewSummary> = withContext(Dispatchers.IO) {
        runCatching {
            coroutineScope {
                val phoneRef = firebaseService.getRootReference()
                    .child(NODE_PHONE_DIRECTORY)
                    .child(normalizedPhone)

                val tagsDeferred = async { phoneRef.child(NODE_TAGS).get().await() }
                val reportsDeferred = async { phoneRef.child(NODE_SPAM_REPORTS).get().await() }

                val rawTags = parseRawTags(tagsDeferred.await())
                val rawReports = parseRawReports(reportsDeferred.await())

                aggregateLookupResult(
                    normalizedPhone = normalizedPhone,
                    rawTags = rawTags,
                    rawReports = rawReports,
                    rawComments = emptyList(),
                    lastUpdated = null,
                    currentUid = currentUid
                ).toPreviewSummary()
            }
        }
    }

    private fun parseRawTags(tagsSnapshot: DataSnapshot): Map<String, String> {
        if (!tagsSnapshot.exists()) return emptyMap()
        val rawTags = mutableMapOf<String, String>()
        tagsSnapshot.children.forEach { child ->
            val contributorUid = child.key ?: return@forEach
            val tagName = child.getValue(String::class.java)?.trim()
            if (!tagName.isNullOrBlank()) {
                rawTags[contributorUid] = tagName
            }
        }
        return rawTags
    }

    private fun parseRawReports(reportsSnapshot: DataSnapshot): Map<String, SpamReport> {
        if (!reportsSnapshot.exists()) return emptyMap()
        val rawReports = mutableMapOf<String, SpamReport>()
        reportsSnapshot.children.forEach { child ->
            val contributorUid = child.key ?: return@forEach
            val category = child.child(FIELD_CATEGORY).getValue(String::class.java) ?: ""
            val timestamp = child.child(FIELD_TIMESTAMP).getValue(Long::class.java) ?: 0L
            if (category.isNotBlank()) {
                rawReports[contributorUid] = SpamReport(category = category, timestamp = timestamp)
            }
        }
        return rawReports
    }

    suspend fun recordPhoneSearchAnalytics(
        normalizedPhone: String,
        uid: String
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val dateKey = formatDateKey(now)
            val updates = hashMapOf<String, Any?>(
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_SEARCH_COUNT" to ServerValue.increment(1),
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_LAST_SEARCHED_AT" to now,
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_LAST_UPDATED_AT" to now,
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$NODE_DAILY_SEARCHES/$dateKey" to ServerValue.increment(1),
                "$NODE_ANALYTICS_EVENTS/$NODE_DAILY/$dateKey/$FIELD_TOTAL_SEARCHES" to ServerValue.increment(1),
                "$NODE_USERS/$uid/$FIELD_TOTAL_SEARCHES" to ServerValue.increment(1),
                "$NODE_USERS/$uid/$FIELD_LAST_ACTIVE_AT" to now
            )
            firebaseService.getRootReference().updateChildren(updates).await()
        }
    }

    suspend fun recordPhoneActionAnalytics(
        normalizedPhone: String,
        uid: String,
        action: AnalyticsAction
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val dateKey = formatDateKey(now)
            val actionField = when (action) {
                AnalyticsAction.CALL -> FIELD_ACTION_CALL_COUNT
                AnalyticsAction.WHATSAPP -> FIELD_ACTION_WHATSAPP_COUNT
            }
            val updates = hashMapOf<String, Any?>(
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$actionField" to ServerValue.increment(1),
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_LAST_UPDATED_AT" to now,
                "$NODE_ANALYTICS_EVENTS/$NODE_DAILY/$dateKey/$FIELD_TOTAL_ACTIONS" to ServerValue.increment(1),
                "$NODE_USERS/$uid/$FIELD_LAST_ACTIVE_AT" to now
            )
            firebaseService.getRootReference().updateChildren(updates).await()
        }
    }

    suspend fun submitSpamReport(
        normalizedPhone: String,
        category: SpamCategory,
        contributorUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val dateKey = formatDateKey(now)
            val updates = hashMapOf<String, Any?>(
                "$NODE_PHONE_DIRECTORY/$normalizedPhone/$NODE_SPAM_REPORTS/$contributorUid" to mapOf(
                    FIELD_CATEGORY to category.label.take(MAX_STRING_LENGTH),
                    FIELD_TIMESTAMP to now
                ),
                "$NODE_PHONE_DIRECTORY/$normalizedPhone/$NODE_LAST_UPDATED" to now,
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_SPAM_REPORT_COUNT" to ServerValue.increment(1),
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_LAST_UPDATED_AT" to now,
                "$NODE_ANALYTICS_EVENTS/$NODE_DAILY/$dateKey/$FIELD_TOTAL_SPAM_REPORTS" to ServerValue.increment(1),
                "$NODE_USERS/$contributorUid/$FIELD_TOTAL_SPAM_REPORTS" to ServerValue.increment(1),
                "$NODE_USERS/$contributorUid/$FIELD_LAST_ACTIVE_AT" to now
            )
            firebaseService.getRootReference().updateChildren(updates).await()
            Unit
        }
    }

    suspend fun submitComment(
        normalizedPhone: String,
        senderUid: String,
        senderAlias: String,
        isVerified: Boolean,
        text: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitizedText = text.trim().take(MAX_COMMENT_LENGTH)
            require(sanitizedText.isNotEmpty()) { "Komentar tidak boleh kosong." }

            val rootRef = firebaseService.getRootReference()
            val existingComment = rootRef.child(NODE_PHONE_DIRECTORY)
                .child(normalizedPhone)
                .child(NODE_COMMENTS)
                .child(senderUid)
                .get()
                .await()
            if (existingComment.exists()) {
                throw IllegalStateException("Anda sudah memberikan komentar untuk nomor ini.")
            }

            val fallbackAlias = senderUid.take(5).ifEmpty { "User" }
            val sanitizedAlias = senderAlias.trim().ifBlank { fallbackAlias }.take(MAX_STRING_LENGTH)
            val now = System.currentTimeMillis()
            val dateKey = formatDateKey(now)

            // Key komentar menggunakan senderUid agar tiap kontributor hanya bisa 1x berkomentar per nomor
            val updates = hashMapOf<String, Any?>(
                "$NODE_PHONE_DIRECTORY/$normalizedPhone/$NODE_COMMENTS/$senderUid" to mapOf(
                    FIELD_SENDER_UID to senderUid,
                    FIELD_SENDER_ALIAS to sanitizedAlias,
                    FIELD_IS_VERIFIED to isVerified,
                    FIELD_COMMENT_TEXT to sanitizedText,
                    FIELD_TIMESTAMP to now
                ),
                "$NODE_PHONE_DIRECTORY/$normalizedPhone/$NODE_LAST_UPDATED" to now,
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_COMMENT_COUNT" to ServerValue.increment(1),
                "$NODE_PHONE_ANALYTICS/$normalizedPhone/$FIELD_LAST_UPDATED_AT" to now,
                "$NODE_ANALYTICS_EVENTS/$NODE_DAILY/$dateKey/$FIELD_TOTAL_COMMENTS" to ServerValue.increment(1),
                "$NODE_USERS/$senderUid/$FIELD_TOTAL_COMMENTS" to ServerValue.increment(1),
                "$NODE_USERS/$senderUid/$FIELD_LAST_ACTIVE_AT" to now
            )
            rootRef.updateChildren(updates).await()
            Unit
        }
    }

    suspend fun uploadContactBatch(updates: Map<String, Any?>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (updates.isNotEmpty()) {
                    firebaseService.getRootReference().updateChildren(updates).await()
                }
                Unit
            }
        }

    suspend fun updateUserSyncInfo(
        uid: String,
        totalSynced: Int,
        timestamp: Long,
        contactSynced: Boolean = true
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val updates = mapOf(
                FIELD_LAST_SYNC to timestamp,
                FIELD_TOTAL_SYNCED to totalSynced,
                FIELD_CONTACT_SYNCED to contactSynced,
                FIELD_LAST_ACTIVE_AT to timestamp
            )
            firebaseService.getRootReference()
                .child(NODE_USERS)
                .child(uid)
                .updateChildren(updates)
                .await()
            Unit
        }
    }

    suspend fun updateUserAlias(
        uid: String,
        alias: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitizedAlias = alias.trim().take(MAX_STRING_LENGTH)
            firebaseService.getRootReference()
                .child(NODE_USERS)
                .child(uid)
                .child(FIELD_ALIAS)
                .setValue(sanitizedAlias)
                .await()
            Unit
        }
    }

    suspend fun getUserSyncInfo(uid: String): Result<UserSyncInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val snapshot = firebaseService.getRootReference()
                    .child(NODE_USERS)
                    .child(uid)
                    .get()
                    .await()

                val lastSync = snapshot.child(FIELD_LAST_SYNC).getValue(Long::class.java) ?: 0L
                val totalSynced = snapshot.child(FIELD_TOTAL_SYNCED).getValue(Int::class.java) ?: 0
                val alias = snapshot.child(FIELD_ALIAS).getValue(String::class.java) ?: ""
                val contactSynced =
                    snapshot.child(FIELD_CONTACT_SYNCED).getValue(Boolean::class.java) ?: false
                UserSyncInfo(
                    lastSync = lastSync,
                    totalSynced = totalSynced,
                    alias = alias,
                    contactSynced = contactSynced
                )
            }
        }

    private fun formatDateKey(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyyy_MM_dd", Locale.US)
        return formatter.format(Date(timestampMillis))
    }

    companion object {
        const val NODE_PHONE_DIRECTORY = "phone_directory"
        const val NODE_TAGS = "tags"
        const val NODE_SPAM_REPORTS = "spam_reports"
        const val NODE_COMMENTS = "comments"
        const val NODE_LAST_UPDATED = "last_updated"
        const val NODE_USERS = "users"
        const val NODE_PHONE_ANALYTICS = "phone_analytics"
        const val NODE_DAILY_SEARCHES = "daily_searches"
        const val NODE_ANALYTICS_EVENTS = "analytics_events"
        const val NODE_DAILY = "daily"

        const val FIELD_CATEGORY = "category"
        const val FIELD_TIMESTAMP = "timestamp"
        const val FIELD_LAST_SYNC = "last_sync"
        const val FIELD_TOTAL_SYNCED = "total_synced"
        const val FIELD_ALIAS = "alias"
        const val FIELD_CONTACT_SYNCED = "contact_synced"
        const val FIELD_SENDER_UID = "sender_uid"
        const val FIELD_SENDER_ALIAS = "sender_alias"
        const val FIELD_IS_VERIFIED = "is_verified"
        const val FIELD_COMMENT_TEXT = "text"

        const val FIELD_SEARCH_COUNT = "search_count"
        const val FIELD_ACTION_CALL_COUNT = "action_call_count"
        const val FIELD_ACTION_WHATSAPP_COUNT = "action_whatsapp_count"
        const val FIELD_SPAM_REPORT_COUNT = "spam_report_count"
        const val FIELD_COMMENT_COUNT = "comment_count"
        const val FIELD_LAST_SEARCHED_AT = "last_searched_at"
        const val FIELD_LAST_UPDATED_AT = "last_updated_at"
        const val FIELD_TOTAL_SEARCHES = "total_searches"
        const val FIELD_TOTAL_SPAM_REPORTS = "total_spam_reports"
        const val FIELD_TOTAL_COMMENTS = "total_comments"
        const val FIELD_TOTAL_ACTIONS = "total_actions"
        const val FIELD_LAST_ACTIVE_AT = "last_active_at"

        private const val MAX_STRING_LENGTH = 60
        private const val MAX_COMMENT_LENGTH = 250
        private const val WARNING_THRESHOLD = 1
        private const val SPAM_THRESHOLD = 3

        fun aggregateLookupResult(
            normalizedPhone: String,
            rawTags: Map<String, String>,
            rawReports: Map<String, SpamReport>,
            rawComments: List<PhoneComment> = emptyList(),
            lastUpdated: Long?,
            currentUid: String?
        ): PhoneLookupResult {
            val aggregatedTags = aggregateTagSummaries(rawTags.values)

            val communityRawTags = if (currentUid != null) {
                rawTags.filterKeys { it != currentUid }
            } else {
                rawTags
            }
            val communityAggregatedTags = aggregateTagSummaries(communityRawTags.values)

            val spamCount = rawReports.size
            val spamStatus = when {
                spamCount >= SPAM_THRESHOLD -> SpamStatus.SPAM
                spamCount >= WARNING_THRESHOLD -> SpamStatus.WARNING
                else -> SpamStatus.SAFE
            }

            val topSpamEntry = rawReports.values
                .map { it.category.trim() }
                .filter { it.isNotEmpty() }
                .groupingBy { it }
                .eachCount()
                .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })

            val sortedComments = rawComments.sortedByDescending { it.timestamp }
            val hasCommented = currentUid != null &&
                sortedComments.any { it.senderUid == currentUid || it.id == currentUid }

            return PhoneLookupResult(
                normalizedPhone = normalizedPhone,
                topTag = aggregatedTags.firstOrNull()?.tagName,
                tags = aggregatedTags,
                totalContributors = rawTags.size,
                spamReportCount = spamCount,
                spamStatus = spamStatus,
                topSpamCategory = topSpamEntry?.key,
                topSpamCategoryCount = topSpamEntry?.value ?: 0,
                comments = sortedComments,
                lastUpdated = lastUpdated,
                hasReportedByCurrentUser = currentUid != null && rawReports.containsKey(currentUid),
                hasCommentedByCurrentUser = hasCommented,
                communityTagCount = communityRawTags.size,
                communityTopTag = communityAggregatedTags.firstOrNull()?.tagName
            )
        }

        private fun aggregateTagSummaries(tagValues: Collection<String>): List<TagSummary> {
            val groupedByNormalizedName = tagValues
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .groupBy { it.lowercase() }

            return groupedByNormalizedName.values.map { variants ->
                val preferredDisplayName = variants
                    .groupingBy { it }
                    .eachCount()
                    .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })
                    ?.key ?: variants.first()

                TagSummary(
                    tagName = preferredDisplayName,
                    count = variants.size
                )
            }.sortedWith(
                compareByDescending<TagSummary> { it.count }
                    .thenBy { it.tagName.lowercase() }
            )
        }
    }
}
