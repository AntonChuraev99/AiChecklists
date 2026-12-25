package com.antonchuraev.homesearchchecklist.shared.web

import kotlin.coroutines.cancellation.CancellationException

/**
 * [runCatching] that lets coroutine cancellation through: a cancelled caller must stop, not get a
 * `Result.failure` it would log as an error. Inline, so the block may suspend.
 */
internal inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    runCatching(block).onFailure { if (it is CancellationException) throw it }
