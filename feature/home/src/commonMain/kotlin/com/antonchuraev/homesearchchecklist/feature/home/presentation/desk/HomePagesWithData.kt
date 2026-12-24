package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart

/**
 * The Home pages whose own data is already stored, so building one writes nothing: the desk has its layout
 * row, the list has the system Inbox. Only reads. A page not read yet, or unreadable, is not in the set.
 */
internal fun homePagesWithData(
    deskSeeded: Flow<Boolean>,
    inboxExists: Flow<Boolean>,
    logger: AppLogger,
): Flow<Set<HomeView>> {
    fun Flow<Boolean>.orNo(page: HomeView) = this
        .catch { e ->
            logger.error("HomeView", "data of $page unreadable, the page is not built ahead: ${e.message}", e)
            emit(false)
        }
        .onStart { emit(false) }
        .distinctUntilChanged()
    return combine(deskSeeded.orNo(HomeView.Desk), inboxExists.orNo(HomeView.Inbox)) { desk, list ->
        buildSet {
            if (desk) add(HomeView.Desk)
            if (list) add(HomeView.Inbox)
        }
    }.distinctUntilChanged()
}

/** The page the user is not on may be built before the tap. [shown] = the page on screen, null = not known yet. */
internal fun HomeViewHolder.buildsAhead(shown: HomeView?, withData: Set<HomeView>): Boolean {
    if (!deskSupported || shown == null) return false
    val other = if (shown == HomeView.Desk) HomeView.Inbox else HomeView.Desk
    return other in withData || bothPagesOpened
}
