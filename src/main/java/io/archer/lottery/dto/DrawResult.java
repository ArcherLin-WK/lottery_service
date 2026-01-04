package io.archer.lottery.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DrawResult {
    @JsonProperty("prize_name")
    private String prizeName;

    @JsonProperty("prize_id")
    private String prizeId; // Can be null if "Thank You"

    @JsonProperty("is_win")
    private boolean isWin;
}