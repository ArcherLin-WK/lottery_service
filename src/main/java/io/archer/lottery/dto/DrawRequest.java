package io.archer.lottery.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DrawRequest {
    @NotBlank
    @JsonProperty("user_id")
    private String userId;
}