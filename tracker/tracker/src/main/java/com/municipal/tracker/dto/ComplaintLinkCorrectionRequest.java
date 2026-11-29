package com.municipal.tracker.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record ComplaintLinkCorrectionRequest(@NotBlank @Size(max = 1000) String reason) { }
