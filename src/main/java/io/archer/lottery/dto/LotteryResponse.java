package io.archer.lottery.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.archer.lottery.model.LotteryEvent;
import io.archer.lottery.model.Prize;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class LotteryResponse {
    public static LotteryResponse valueOf(LotteryEvent event) {
        LotteryResponse response = new LotteryResponse();
        response.id = event.getId();
        response.name = event.getName();
        response.maxDrawsPerUser = event.getMaxDrawsPerUser();
        response.startAt = event.getStartAt().getEpochSecond();
        response.endAt = event.getEndAt().getEpochSecond();
        return response;
    }

    @NotNull
    private String id;

    @NotNull
    private String name;

    @NotNull
    @JsonProperty("max_draws_per_user")
    private Integer maxDrawsPerUser;

    @NotNull
    @JsonProperty("start_at")
    private Long startAt;

    @NotNull
    @JsonProperty("end_at")
    private Long endAt;
}
