package no.oterbust.ekko.model

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

// When to speak up about backups (docs/product.md#backup-status). BackupRulesTest spells out
// the rule.

/** How long backups may go without succeeding before the app says so. */
val backupOverdueAfter = 3.days

/** The number of days to show in the backup hint, or null for no hint. */
fun overdueBackupDays(lastSuccess: Instant?, now: Instant): Int? {
    if (lastSuccess == null) return null
    val sinceLastSuccess = now - lastSuccess
    return sinceLastSuccess.takeIf { it > backupOverdueAfter }?.inWholeDays?.toInt()
}
