package com.antonchuraev.homesearchchecklist.aichat

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * "A reminder was just set by the assistant, and notifications are off". No replay on purpose: a
 * request made while the app is not on screen (AppFunctions) must not pop a dialog at the next start.
 */
class ReminderPermissionRequests {
    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val requests: SharedFlow<Unit> = _requests.asSharedFlow()

    fun request() {
        _requests.tryEmit(Unit)
    }
}
