package com.dellivery.tms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PincodeResponse(String pincode, boolean valid, boolean serviceable) {
}
