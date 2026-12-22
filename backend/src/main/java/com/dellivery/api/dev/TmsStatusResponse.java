package com.dellivery.api.dev;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TmsStatusResponse(
        String connectivity,
        Long total,
        Integer page,
        @JsonProperty("per_page") Integer perPage,
        @JsonProperty("next_page") Integer nextPage) {

    public static TmsStatusResponse down() {
        return new TmsStatusResponse("DOWN", null, null, null, null);
    }
}
