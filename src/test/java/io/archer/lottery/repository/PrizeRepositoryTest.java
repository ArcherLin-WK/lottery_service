package io.archer.lottery.repository;

import io.archer.lottery.model.LotteryEvent;
import io.archer.lottery.model.Prize;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SpringExtension.class)
@DataJpaTest
public class PrizeRepositoryTest {

    @Autowired
    private PrizeRepository prizeRepository;

    @Autowired
    private LotteryEventRepository lotteryEventRepository;

    @Test
    public void testFindByEventId() {
        // Create and save a LotteryEvent
        LotteryEvent event = new LotteryEvent();
        event.setName("Prize Test Lottery");
        event.setMaxDrawsPerUser(5);
        event.setStartAt(Instant.now());
        event.setEndAt(Instant.now().plus(7, ChronoUnit.DAYS));
        
        LotteryEvent savedEvent = lotteryEventRepository.save(event);

        // Create and save Prizes linked to the event
        Prize prize1 = new Prize();
        prize1.setName("Prize 1");
        prize1.setQuota(10);
        prize1.setRedemption(0);
        prize1.setWeight(0.5f);
        prize1.setEvent(savedEvent);
        prizeRepository.save(prize1);

        Prize prize2 = new Prize();
        prize2.setName("Prize 2");
        prize2.setQuota(5);
        prize2.setRedemption(0);
        prize2.setWeight(0.3f);
        prize2.setEvent(savedEvent);
        prizeRepository.save(prize2);

        // Test findByEventId
        List<Prize> prizes = prizeRepository.findByEventId(savedEvent.getId());
        assertThat(prizes).hasSize(2);
        assertThat(prizes).extracting(Prize::getName).containsExactlyInAnyOrder("Prize 1", "Prize 2");
    }

    @Test
    public void testIncrementRedemption() {
        // Create and save a LotteryEvent
        LotteryEvent event = new LotteryEvent();
        event.setName("Redemption Test Lottery");
        event.setMaxDrawsPerUser(5);
        event.setStartAt(Instant.now());
        event.setEndAt(Instant.now().plus(7, ChronoUnit.DAYS));
        LotteryEvent savedEvent = lotteryEventRepository.save(event);

        // Create and save a Prize
        Prize prize = new Prize();
        prize.setName("Limited Prize");
        prize.setQuota(2);
        prize.setRedemption(0);
        prize.setWeight(0.5f);
        prize.setEvent(savedEvent);
        Prize savedPrize = prizeRepository.save(prize);

        // Test incrementRedemption success
        int updatedRows = prizeRepository.incrementRedemption(savedPrize.getId());
        assertThat(updatedRows).isEqualTo(1);

        // Verify redemption count increased
        Prize updatedPrize = prizeRepository.findById(savedPrize.getId()).orElseThrow();
        assertThat(updatedPrize.getRedemption()).isEqualTo(1);

        // Increment again
        updatedRows = prizeRepository.incrementRedemption(savedPrize.getId());
        assertThat(updatedRows).isEqualTo(1);
        
        updatedPrize = prizeRepository.findById(savedPrize.getId()).orElseThrow();
        assertThat(updatedPrize.getRedemption()).isEqualTo(2);

        // Test incrementRedemption failure (quota reached)
        updatedRows = prizeRepository.incrementRedemption(savedPrize.getId());
        assertThat(updatedRows).isEqualTo(0);
        
        updatedPrize = prizeRepository.findById(savedPrize.getId()).orElseThrow();
        assertThat(updatedPrize.getRedemption()).isEqualTo(2);
    }
}