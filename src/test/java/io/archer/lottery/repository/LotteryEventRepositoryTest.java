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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SpringExtension.class)
@DataJpaTest
public class LotteryEventRepositoryTest {

    @Autowired
    private LotteryEventRepository lotteryEventRepository;

    @Test
    public void testSaveAndFindLotteryEvent() {
        // Create a LotteryEvent
        LotteryEvent event = new LotteryEvent();
        event.setName("New Year Lottery");
        event.setMaxDrawsPerUser(5);
        event.setStartAt(Instant.now());
        event.setEndAt(Instant.now().plus(7, ChronoUnit.DAYS));

        // Create a Prize
        Prize prize = new Prize();
        prize.setName("iPhone 15");
        prize.setQuota(10);
        prize.setRedemption(0);
        prize.setWeight(0.1f);
        
        event.addPrize(prize);

        // Save the event
        LotteryEvent savedEvent = lotteryEventRepository.save(event);

        // Verify the saved event
        assertThat(savedEvent.getId()).isNotNull();
        assertThat(savedEvent.getName()).isEqualTo("New Year Lottery");
        assertThat(savedEvent.getPrizes()).hasSize(1);
        assertThat(savedEvent.getPrizes().get(0).getName()).isEqualTo("iPhone 15");

        // Find the event by ID
        Optional<LotteryEvent> foundEvent = lotteryEventRepository.findById(savedEvent.getId());
        assertThat(foundEvent).isPresent();
        assertThat(foundEvent.get().getName()).isEqualTo("New Year Lottery");
    }

    @Test
    public void testDeleteLotteryEvent() {
        // Create a LotteryEvent
        LotteryEvent event = new LotteryEvent();
        event.setName("Delete Me Lottery");
        event.setMaxDrawsPerUser(1);
        event.setStartAt(Instant.now());
        event.setEndAt(Instant.now().plus(1, ChronoUnit.DAYS));

        LotteryEvent savedEvent = lotteryEventRepository.save(event);
        assertThat(lotteryEventRepository.findById(savedEvent.getId())).isPresent();

        // Delete the event
        lotteryEventRepository.deleteById(savedEvent.getId());

        // Verify deletion
        assertThat(lotteryEventRepository.findById(savedEvent.getId())).isEmpty();
    }
}