package com.vara.mediatracker.data.backup

import com.vara.mediatracker.data.db.MEDIA_TRACKER_DATABASE_VERSION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryBackupValidationTest {

    @Test
    fun `a version two file with a matching manifest is accepted`() {
        val backup = LibraryBackup(
            format = LibraryBackupService.FORMAT,
            version = LibraryBackupService.CURRENT_FORMAT_VERSION,
            schema = 16,
            app = "MediaTracker",
            exportedAt = "2026-11-10T00:00:00",
            counts = BackupCounts()
        )
        assertNull(LibraryBackupService.validationError(backup))
    }

    @Test
    fun `a legacy version one file is still accepted`() {
        val backup = LibraryBackup(
            format = null,
            version = null,
            schema = 1,
            app = "MediaTracker",
            exportedAt = "2026-11-10T00:00:00"
        )
        assertNull(LibraryBackupService.validationError(backup))
    }

    @Test
    fun `a future format version is rejected`() {
        val backup = LibraryBackup(
            format = LibraryBackupService.FORMAT,
            version = LibraryBackupService.CURRENT_FORMAT_VERSION + 1,
            schema = 16,
            app = "MediaTracker",
            exportedAt = "2026-11-10T00:00:00",
            counts = BackupCounts()
        )
        assertEquals(
            "This backup was written by a newer version of MediaTracker",
            LibraryBackupService.validationError(backup)
        )
    }

    @Test
    fun `a future database schema is rejected`() {
        val backup = LibraryBackup(
            format = LibraryBackupService.FORMAT,
            version = 2,
            schema = MEDIA_TRACKER_DATABASE_VERSION + 1,
            app = "MediaTracker",
            exportedAt = "2026-11-10T00:00:00",
            counts = BackupCounts()
        )
        assertEquals(
            "This backup uses a newer database schema",
            LibraryBackupService.validationError(backup)
        )
    }

    @Test
    fun `a manifest that does not match the rows is rejected`() {
        val backup = LibraryBackup(
            format = LibraryBackupService.FORMAT,
            version = 2,
            schema = 16,
            app = "MediaTracker",
            exportedAt = "2026-11-10T00:00:00",
            counts = BackupCounts(media = 3)
        )
        assertEquals(
            "The backup is incomplete",
            LibraryBackupService.validationError(backup)
        )
    }

    @Test
    fun `a file from another app is rejected`() {
        val backup = LibraryBackup(
            format = LibraryBackupService.FORMAT,
            version = 2,
            schema = 16,
            app = "SomethingElse",
            exportedAt = "2026-11-10T00:00:00",
            counts = BackupCounts()
        )
        assertEquals(
            "That file is not a MediaTracker backup",
            LibraryBackupService.validationError(backup)
        )
    }
}
