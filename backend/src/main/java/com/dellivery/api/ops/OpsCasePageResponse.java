package com.dellivery.api.ops;

import java.util.List;

public record OpsCasePageResponse(
        List<OpsCaseResponse> cases,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}