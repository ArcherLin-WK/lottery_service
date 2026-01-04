package io.archer.lottery.repository;

import io.archer.lottery.model.LotteryEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface LotteryEventRepository extends JpaRepository<LotteryEvent, String> {
    @Query("SELECT e FROM LotteryEvent e WHERE e.startAt <= :current AND e.endAt >= :current")
    List<LotteryEvent> findAvailableLotteryEvent(Instant current);
}