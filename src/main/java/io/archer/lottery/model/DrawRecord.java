package io.archer.lottery.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.Instant;

@Data
@Entity
@Table(name = "draw_records")
public class DrawRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lottery_id", nullable = false)
    private LotteryEvent event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prize_id")
    private Prize prize; // Nullable if "Thank You" is not stored as a prize entity, or link to a specific "Thank You" prize

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}