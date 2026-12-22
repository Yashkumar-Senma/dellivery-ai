package com.dellivery.tms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record NdrPage(
        List<NdrEventDto> data,
        Integer page,
        @JsonProperty("per_page") Integer perPage,
        Long total,
        @JsonProperty("next_page") Integer nextPage) {
}
