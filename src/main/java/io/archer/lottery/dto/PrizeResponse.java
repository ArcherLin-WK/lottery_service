package io.archer.lottery.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PrizeResponse {
    public static PrizeResponse valueOf(io.archer.lottery.model.Prize prize) {
        PrizeResponse response = new PrizeResponse();
        response.id = prize.getId();
        response.name = prize.getName();
        response.quota = prize.getQuota();
        response.weight = prize.getWeight();
        return response;
    }

    @NotNull
    private String id;

    @NotNull
    private String name;

    @NotNull
    private Integer quota;

    @NotNull
    private Float weight;

}
