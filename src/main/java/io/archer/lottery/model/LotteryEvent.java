package io.archer.lottery.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Data
@Entity
@Table(name = "lotteries")
public class LotteryEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(name = "max_draws_per_user", nullable = false)
    private Integer maxDrawsPerUser;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    private List<Prize> prizes = new ArrayList<>();

    public void addPrize(Prize prize) {
        prizes.add(prize);
        prize.setEvent(this);
    }
}