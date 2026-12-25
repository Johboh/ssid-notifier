package com.fjun.ssidnotifier.system

import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.os.ParcelFileDescriptor
import com.fjun.ssidnotifier.data.AppDatabase
import android.app.backup.BackupAgent as AndroidBackupAgent

/**
 * Android copies the files named in res/xml/data_extraction_rules.xml. For that it stops the app, also while the
 * Wi-Fi monitor runs (backupInForeground, or there would never be a backup), and then restarts the monitor.
 */
class BackupAgent : AndroidBackupAgent() {
    /**
     * Keeps only the rules. The rest is from another time, or another phone: a request that was still waiting
     * must not be sent now, and a connection of that phone could be taken for one of this phone.
     */
    override fun onRestoreFinished() {
        if (!getDatabasePath(AppDatabase.NAME).exists()) return
        val db = AppDatabase.build(this)
        try {
            db.openHelper.writableDatabase.apply {
                for (table in listOf("attempt", "delivery", "connection", "log_event")) execSQL("DELETE FROM `$table`")
            }
        } finally {
            db.close()
        }
    }

    // For backups of single values, which this app doesn't make.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit
}
