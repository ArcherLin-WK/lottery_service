package io.archer.lottery.repository;

import io.archer.lottery.model.Prize;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PrizeRepository extends JpaRepository<Prize, String> {
    @Query("SELECT p FROM Prize p WHERE p.event.id = :lotteryId")
    List<Prize> findByEventId(String lotteryId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Prize p SET p.redemption = p.redemption + 1 WHERE p.id = :id AND p.redemption < p.quota")
    int incrementRedemption(@Param("id") String id);
}