package io.archer.lottery.repository;

import io.archer.lottery.model.DrawRecord;
import io.archer.lottery.model.LotteryEvent;
import io.archer.lottery.model.Prize;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SpringExtension.class)
@DataJpaTest
public class DrawRecordRepositoryTest {

    @Autowired
    private DrawRecordRepository drawRecordRepository;

    @Autowired
    private LotteryEventRepository lotteryEventRepository;

    @Autowired
    private PrizeRepository prizeRepository;

    @Test
    public void testCountByUserIdAndLotteryId() {
        // Create and save a LotteryEvent
        LotteryEvent event = new LotteryEvent();
        event.setName("Draw Record Test Lottery");
        event.setMaxDrawsPerUser(5);
        event.setStartAt(Instant.now());
        event.setEndAt(Instant.now().plus(7, ChronoUnit.DAYS));
        LotteryEvent savedEvent = lotteryEventRepository.save(event);

        // Create and save a Prize (optional for DrawRecord but good for completeness)
        Prize prize = new Prize();
        prize.setName("Participation Prize");
        prize.setQuota(100);
        prize.setRedemption(0);
        prize.setWeight(1.0f);
        prize.setEvent(savedEvent);
        Prize savedPrize = prizeRepository.save(prize);

        String userId = "user123";

        // Create and save DrawRecords
        DrawRecord record1 = new DrawRecord();
        record1.setUserId(userId);
        record1.setEvent(savedEvent);
        record1.setPrize(savedPrize);
        record1.setCreatedAt(Instant.now());
        drawRecordRepository.save(record1);

        DrawRecord record2 = new DrawRecord();
        record2.setUserId(userId);
        record2.setEvent(savedEvent);
        record2.setPrize(savedPrize);
        record2.setCreatedAt(Instant.now());
        drawRecordRepository.save(record2);

        // Create a record for a different user
        DrawRecord record3 = new DrawRecord();
        record3.setUserId("otherUser");
        record3.setEvent(savedEvent);
        record3.setPrize(savedPrize);
        record3.setCreatedAt(Instant.now());
        drawRecordRepository.save(record3);

        // Test countByUserIdAndLotteryId
        long count = drawRecordRepository.countByUserIdAndLotteryId(userId, savedEvent.getId());
        assertThat(count).isEqualTo(2);

        long otherUserCount = drawRecordRepository.countByUserIdAndLotteryId("otherUser", savedEvent.getId());
        assertThat(otherUserCount).isEqualTo(1);
        
        long nonExistentUserCount = drawRecordRepository.countByUserIdAndLotteryId("nobody", savedEvent.getId());
        assertThat(nonExistentUserCount).isEqualTo(0);
    }
}