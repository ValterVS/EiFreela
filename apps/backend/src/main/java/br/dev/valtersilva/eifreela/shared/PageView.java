package br.dev.valtersilva.eifreela.shared;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

public record PageView<T>(List<T> items, int page, int size, long totalElements, int totalPages) {
    public static <T> PageView<T> from(Page<T> page) {
        return new PageView<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    public static PageRequest request(int page, int size, String timestampField) {
        if (page < 0 || page > 10_000 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_pagination", "Use page entre 0 e 10000 e size entre 1 e 100.");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc(timestampField), Sort.Order.asc("id")));
    }
}
