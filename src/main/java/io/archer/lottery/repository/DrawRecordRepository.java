package io.archer.lottery.repository;

import io.archer.lottery.model.DrawRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface DrawRecordRepository extends JpaRepository<DrawRecord, String> {
    @Query("SELECT COUNT(d) FROM DrawRecord d WHERE d.userId = :userId AND d.event.id = :lotteryId")
    long countByUserIdAndLotteryId(String userId, String lotteryId);

    @Query("SELECT d.userId, COUNT(d) FROM DrawRecord d" +
            " WHERE d.event.startAt <= :current AND d.event.endAt >= :current" +
            " GROUP BY d.userId, d.event.id")
    List<Object[]> countByUserAndLottery(String lotteryId, Instant current);

    @Query("SELECT d.userId, d.event.id, COUNT(d) as draws FROM DrawRecord d" +
            " WHERE d.event.startAt <= :current AND d.event.endAt >= :current" +
            " GROUP BY d.userId, d.event.id")
    List<Object[]> groupingCountByUserAndLottery(Instant current);
}