package io.archer.lottery.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.Instant;

@Data
public class ModifyLotteryRequest {
    @NotBlank
    private String name;

    @NotNull
    @Min(1)
    @JsonProperty("max_draws_per_user")
    private Integer maxDrawsPerUser;

    @NotNull
    @JsonProperty("start_at")
    private Instant startAt;

    @NotNull
    @JsonProperty("end_at")
    private Instant endAt;
}
