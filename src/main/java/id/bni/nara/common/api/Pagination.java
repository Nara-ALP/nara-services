package id.bni.nara.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Pagination metadata for list responses")
public record Pagination(
        @Schema(description = "Zero-based page index", example = "0")
        Integer page,
        @Schema(description = "Page size", example = "20")
        Integer size,
        @Schema(description = "Total number of elements", example = "42")
        Long totalElements,
        @Schema(description = "Total number of pages", example = "3")
        Integer totalPages,
        @Schema(description = "Whether a next page exists", example = "true")
        Boolean hasNext,
        @Schema(description = "Whether a previous page exists", example = "false")
        Boolean hasPrevious
) {

    public static Pagination fromPage(Page<?> page) {
        return new Pagination(
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext(),
                page.hasPrevious()
        );
    }
}
