package ru.astrainteractive.astralibs.menu.paginator.model

import ru.astrainteractive.astralibs.menu.paginator.api.Paginator

/** Snapshot of the current pagination state used by [Paginator]. */
public data class PaginatorContext(
    val page: Int,
    val maxItems: Int,
    val maxItemsPerPage: Int,
)

/** Zero-based index of the last page; `0` when empty or when `maxItemsPerPage <= 0`. */
public val PaginatorContext.maxPages: Int
    get() {
        if (maxItemsPerPage <= 0 || maxItems <= 0) return 0
        return (maxItems - 1) / maxItemsPerPage
    }

/** Total number of available pages (always at least `1`). */
public val PaginatorContext.pageCount: Int
    get() = maxPages + 1

public val PaginatorContext.isFirstPage: Boolean
    get() = page == 0

public val PaginatorContext.isLastPage: Boolean
    get() = page >= maxPages

/** Converts a within-page slot index to the absolute index in the full item list. */
public fun PaginatorContext.indexOfSlot(i: Int): Int = maxItemsPerPage * page + i
