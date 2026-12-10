package com.jg.hub.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.jg.hub.data.HubDatabase

suspend fun releaseAttachmentPermissionsIfUnused(
    context: Context,
    database: HubDatabase,
    uriStrings: Collection<String>
) {
    uriStrings.distinct().forEach { uriString ->
        if (database.projectAttachmentDao().countByUri(uriString) == 0) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(uriString),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }
}
