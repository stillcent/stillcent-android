package com.stillcent.ui.smsprocessing

import com.stillcent.pipeline.AutomaticSmsProcessingActivity
import com.stillcent.ui.home.HomeSyncState
import com.stillcent.ui.home.SyncSmsItem

/**
 * Opaque identity for the exact UI operation represented by a processing card
 * or telemetry sheet. Action handlers must compare [runId] with their current
 * owner before dispatching so a stale composition cannot affect a successor.
 */
sealed interface SmsProcessingTarget {
    val runId: String?
    val candidateKey: String?

    /**
     * Exact ownership for one claimed automatic WorkManager attempt. The
     * claim token is intentionally exposed through [runId] only so shared
     * presentation code can key an inspect sheet without learning about
     * WorkManager ids or gaining a stop capability.
     */
    data class Automatic(
        val claimToken: String,
        override val candidateKey: String
    ) : SmsProcessingTarget {
        override val runId: String = claimToken

        init {
            require(claimToken.isNotBlank()) {
                "Automatic SMS claim token must not be blank"
            }
            require(candidateKey.isNotBlank()) {
                "Automatic SMS candidate key must not be blank"
            }
        }
    }

    data class ManualRecent(
        override val runId: String,
        override val candidateKey: String?
    ) : SmsProcessingTarget {
        init {
            require(runId.isNotBlank()) { "Manual SMS run id must not be blank" }
            require(candidateKey == null || candidateKey.isNotBlank()) {
                "Manual SMS candidate key must be null or non-blank"
            }
        }
    }

    /** A settled manual result no longer has a live run that can be stopped. */
    data class ManualResult(
        override val candidateKey: String
    ) : SmsProcessingTarget {
        override val runId: String? = null

        init {
            require(candidateKey.isNotBlank()) {
                "Manual SMS result key must not be blank"
            }
        }
    }

    data class Historical(
        override val runId: String,
        override val candidateKey: String?
    ) : SmsProcessingTarget {
        init {
            require(runId.isNotBlank()) {
                "Historical SMS run id must not be blank"
            }
            require(candidateKey == null || candidateKey.isNotBlank()) {
                "Historical SMS candidate key must be null or non-blank"
            }
        }
    }
}

enum class SmsPipelinePhase {
    SCANNING,
    PROCESSING,
    STOPPING,
    FINISHING,
    COMPLETE,
    ISSUE
}

enum class SmsStopUiState {
    HIDDEN,
    AVAILABLE,
    STOPPING,
    COMMIT_UNAVAILABLE
}

/** Exact claim check used by both the automatic card and telemetry sheet. */
fun AutomaticSmsProcessingActivity.ownsAutomaticProcessingTarget(
    target: SmsProcessingTarget.Automatic
): Boolean = owner.claimToken == target.claimToken &&
    owner.candidateKey == target.candidateKey

/** The candidate that still owns the live manual pipeline, if any. */
fun HomeSyncState.activeSmsPipelineItem(): SyncSmsItem? {
    if (
        status !in setOf(
            HomeSyncState.Status.SCANNING,
            HomeSyncState.Status.SYNCING,
            HomeSyncState.Status.CANCELLING
        )
    ) {
        return null
    }
    return currentIndex
        ?.let(queue::getOrNull)
        ?.takeIf { it.status == "syncing" }
        ?: queue.firstOrNull { it.status == "syncing" }
}

/** Matches the exact run/candidate identity captured by a rendered control. */
fun HomeSyncState.ownsManualProcessingTarget(
    target: SmsProcessingTarget.ManualRecent
): Boolean =
    activeRunId == target.runId &&
        status in setOf(
            HomeSyncState.Status.SCANNING,
            HomeSyncState.Status.SYNCING,
            HomeSyncState.Status.CANCELLING
        ) &&
        activeSmsPipelineItem()?.id == target.candidateKey
