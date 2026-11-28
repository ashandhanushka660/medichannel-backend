package com.medichannel.dto.common;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Stable pagination envelope for list endpoints.
 *
 * <p>Existing array endpoints are kept where callers still depend on them;
 * paginated endpoints return this shape so the UI can render page controls
 * without guessing from response headers. The {@code first}/{@code last}
 * flags are derived from the underlying Spring Data page.</p>
 */
public record PagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static <T> PagedResponse<T> from(Page<T> pageData) {
        return new PagedResponse<>(
                pageData.getContent(),
                pageData.getNumber(),
                pageData.getSize(),
                pageData.getTotalElements(),
                pageData.getTotalPages(),
                pageData.isFirst(),
                pageData.isLast()
        );
    }
}
