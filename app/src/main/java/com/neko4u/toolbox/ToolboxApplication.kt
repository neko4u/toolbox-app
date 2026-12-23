package com.neko4u.toolbox

import android.app.Application
import com.neko4u.toolbox.data.ToolboxRepository
import com.neko4u.toolbox.data.db.AppDatabase
import com.neko4u.toolbox.data.sync.SyncManager

class ToolboxApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val repository: ToolboxRepository by lazy { ToolboxRepository(database) }
    val syncManager: SyncManager by lazy { SyncManager(this, repository) }
}
