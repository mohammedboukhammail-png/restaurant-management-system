package com.restaurant.rms.util;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * Turns an already-loaded list into a Spring {@link Page}.
 *
 * <p>The same offset/subList/PageImpl arithmetic was copied into
 * OrderServiceImpl and twice into ReservationServiceImpl; it now lives here
 * once and is unit-tested (DRY).</p>
 */
public final class PageUtils {

    private PageUtils() {
    }

    public static <T> Page<T> paginate(List<T> items, Pageable pageable) {
        if (pageable.isUnpaged()) {
            return new PageImpl<>(items, pageable, items.size());
        }
        int start = (int) Math.min(pageable.getOffset(), items.size());
        int end = Math.min(start + pageable.getPageSize(), items.size());
        return new PageImpl<>(items.subList(start, end), pageable, items.size());
    }
}
