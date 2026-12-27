package com.rmc8.mionmobile.shared

import kotlinx.coroutines.sync.Mutex

internal object SyncLocks {
    val mion = Mutex()
    val gpodder = Mutex()
}
