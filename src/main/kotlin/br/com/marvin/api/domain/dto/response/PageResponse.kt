package br.com.marvin.api.domain.dto.response

import br.com.marvin.api.domain.model.PageResult

data class PageResponse<T : Any>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
) {
    companion object {
        fun <E, T : Any> from(page: PageResult<E>, mapper: (E) -> T) = PageResponse(
            content = page.content.map(mapper),
            page = page.page,
            size = page.size,
            totalElements = page.totalElements,
            totalPages = page.totalPages,
        )
    }
}
