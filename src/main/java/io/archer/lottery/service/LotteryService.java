package io.archer.lottery.service;

import io.archer.lottery.cache.LotteryEventCache;
import io.archer.lottery.cache.PrizeQuotaCache;
import io.archer.lottery.exception.GlobalException;
import io.archer.lottery.model.LotteryEvent;
import io.archer.lottery.model.Prize;
import io.archer.lottery.repository.DrawRecordRepository;
import io.archer.lottery.repository.LotteryEventRepository;
import io.archer.lottery.repository.PrizeRepository;
import io.archer.lottery.util.Tuple;
import jakarta.transaction.Transactional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Random;

@Service
public class LotteryService {

    private final LotteryEventRepository lotteryEventRepository;

    private final PrizeRepository prizeRepository;

    private final DrawRecordRepository drawRecordRepository;

    private final LotteryEventCache lotteryEventCache;

    private final PrizeQuotaCache prizeQuotaCache;

    private final StringRedisTemplate redisTemplate;

    private final Random random = new Random();

    private void checkTotalWeight(List<Prize> prizes, Prize newPrize) throws GlobalException {
        double weights = prizes.stream().mapToDouble(p -> {
            if (p.getId().equals(newPrize.getId())) {
                return newPrize.getWeight();
            } else {
                return p.getWeight();
            }
        }).sum();
        
        if (newPrize.getId() == null) {
            weights += newPrize.getWeight();
        }

        if (weights > 100) {
            throw new GlobalException("weight_exceed");
        }
    }

    public LotteryService(
            LotteryEventRepository lotteryEventRepository,
            PrizeRepository prizeRepository,
            LotteryEventCache lotteryEventCache,
            DrawRecordRepository drawRecordRepository,
            PrizeQuotaCache prizeQuotaCache,
            StringRedisTemplate redisTemplate
    ) {
        this.lotteryEventRepository = lotteryEventRepository;
        this.prizeRepository = prizeRepository;
        this.lotteryEventCache = lotteryEventCache;
        this.drawRecordRepository = drawRecordRepository;
        this.prizeQuotaCache = prizeQuotaCache;
        this.redisTemplate = redisTemplate;
    }

    private void checkLotteryEvent(LotteryEvent event) throws GlobalException {
        if (event.getMaxDrawsPerUser() == null || event.getMaxDrawsPerUser() <= 0)
            throw new GlobalException("invalid_max_draws_per_user");
        if (event.getStartAt().isAfter(event.getEndAt())) {
            throw new GlobalException("start_at_later_than_end_at");
        }
        Instant now = Instant.now();
        if (event.getStartAt().isBefore(now)) {
            throw new GlobalException("start_at_earlier_than_current_date");
        }
        if (event.getEndAt().isBefore(now)) {
            throw new GlobalException("end_at_earlier_than_current_date");
        }
    }

    private void checkPrize(Prize prize) throws GlobalException {
        if (prize.getQuota() == null || prize.getQuota() <= 0) {
            throw new GlobalException("invalid_quota");
        }
        if (prize.getWeight() == null || prize.getWeight() < 0) {
            throw new GlobalException("invalid_weight");
        }
    }

    public LotteryEvent createEvent(
            String name, Integer maxDraws, Instant startAt, Instant endAt
    ) throws GlobalException {
        LotteryEvent event = new LotteryEvent();
        event.setName(name);
        event.setMaxDrawsPerUser(maxDraws);
        event.setStartAt(startAt);
        event.setEndAt(endAt);

        // verify the value of properties
        checkLotteryEvent(event);

        event = lotteryEventRepository.save(event);
        lotteryEventCache.cache(event);
        return event;
    }

    public List<LotteryEvent> getEvents() {
        return lotteryEventRepository.findAll();
    }

    public LotteryEvent modifyEvent(
            String eventId, String name, Integer maxDraws, Instant startAt, Instant endAt
    ) throws GlobalException {
        LotteryEvent event = lotteryEventRepository.findById(eventId)
                .orElseThrow(() -> new GlobalException("lottery_not_found"));
        event.setName(name);
        event.setMaxDrawsPerUser(maxDraws);
        event.setStartAt(startAt);
        event.setEndAt(endAt);

        // verify the value of properties
        checkLotteryEvent(event);

        event = lotteryEventRepository.save(event);
        lotteryEventCache.cache(event);
        return event;
    }

    public void deleteEvent(String eventId) {
        lotteryEventRepository.deleteById(eventId);
        lotteryEventCache.remove(eventId);
    }

    public Prize addPrize(String eventId, String name, Integer quota, Float weight) throws GlobalException {
        LotteryEvent event = lotteryEventRepository.findById(eventId)
                .orElseThrow(() -> new GlobalException("lottery_not_found"));

        Prize prize = new Prize();
        prize.setName(name);
        prize.setQuota(quota);
        prize.setRedemption(0);
        prize.setWeight(weight);

        // verify the value of properties
        checkPrize(prize);
        checkTotalWeight(event.getPrizes(), prize);

        prize.setEvent(event);
        Prize savedPrize = prizeRepository.save(prize);
        prizeQuotaCache.cache(List.of(savedPrize));
        return savedPrize;
    }

    public List<Prize> getPrizes(String eventId) {
        return prizeRepository.findByEventId(eventId);
    }

    public Prize modifyPrize(
            String eventId, String prizeId, String name, Integer quota, Float weight
    ) throws GlobalException {
        Prize prize = prizeRepository.findById(prizeId)
                .orElseThrow(() -> new GlobalException("prize_not_found"));
        if (!prize.getEvent().getId().equals(eventId)) {
            throw new GlobalException("prize_not_belong_to_lottery");
        }
        prize.setName(name);
        prize.setQuota(quota);
        prize.setWeight(weight);

        // verify the value of properties
        checkPrize(prize);
        checkTotalWeight(prize.getEvent().getPrizes(), prize);

        Prize savedPrize = prizeRepository.save(prize);
        prizeQuotaCache.cache(List.of(savedPrize));
        return savedPrize;
    }
    
    public void removePrize(String eventId, String prizeId) {
        prizeRepository.deleteById(prizeId);
        prizeQuotaCache.remove(prizeId, eventId);
    }

    @Transactional
    public Tuple<LotteryEvent, Prize> draw(String userId, String eventId) throws GlobalException {
        // 1. Validate Lottery
        LotteryEvent lotteryEvent = lotteryEventCache.get(eventId);
        if (lotteryEvent == null) {
            lotteryEvent = lotteryEventRepository.findById(eventId)
                    .orElseThrow(() -> new GlobalException("lottery_not_found"));
            lotteryEventCache.cache(lotteryEvent);
            prizeQuotaCache.cache(lotteryEvent.getPrizes());
            List<Object[]> records = drawRecordRepository.countByUserAndLottery(eventId, Instant.now());
            for (Object[] record : records) {
                prizeQuotaCache.cache(record[0].toString(), eventId, Integer.parseInt(record[1].toString()));
            }
        }

        Instant now = Instant.now();
        if (now.isBefore(lotteryEvent.getStartAt()) || now.isAfter(lotteryEvent.getEndAt())) {
            throw new GlobalException("lottery_not_active");
        }

        // 2. Take one draw
        String result = redisTemplate.execute(
                new DefaultRedisScript<>(PrizeQuotaCache.DRAW_LUA_SCRIPT, String.class),
                List.of(userId, eventId),
                lotteryEvent.getMaxDrawsPerUser().toString(),
                String.valueOf(random.nextInt(100))
        );
        Prize prize = switch (result) {
            case "-1" -> throw new GlobalException("exceeded_max_draws");
            case "-2", "-3" -> null;
            default ->
                    // 3. Return the prize info
                    prizeRepository.findById(result).orElseThrow(() -> new GlobalException("prize_not_found"));
        };

        return new Tuple<>(lotteryEvent, prize);
    }
}
