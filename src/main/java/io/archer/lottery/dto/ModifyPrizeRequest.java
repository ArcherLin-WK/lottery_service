package io.archer.lottery.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ModifyPrizeRequest {
    @NotBlank
    private String name;

    @NotNull
    @Min(1)
    private Integer quota;

    @NotNull
    @Min(0)
    private Float weight;
}
