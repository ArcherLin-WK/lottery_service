package io.archer.lottery.model;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "prizes")
public class Prize {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lottery_id", nullable = false)
    private LotteryEvent event;

    @Column(nullable = false)
    private String name;

    @Column(name = "quota", nullable = false)
    private Integer quota;

    @Column(name = "redemption", nullable = false)
    private Integer redemption;

    @Column(nullable = false)
    private Float weight;
    
    // Optimistic locking version
    @Version
    private Integer version;
}