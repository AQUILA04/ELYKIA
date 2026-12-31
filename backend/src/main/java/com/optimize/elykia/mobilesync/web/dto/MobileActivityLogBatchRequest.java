package com.optimize.elykia.mobilesync.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class MobileActivityLogBatchRequest {
    @NotEmpty
    @Size(max = 50)
    @Valid
    private List<MobileActivityLogEventDto> events;
}
