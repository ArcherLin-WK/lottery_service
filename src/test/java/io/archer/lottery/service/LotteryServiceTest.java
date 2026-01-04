package io.archer.lottery.service;

import io.archer.lottery.cache.LotteryEventCache;
import io.archer.lottery.cache.PrizeQuotaCache;
import io.archer.lottery.exception.GlobalException;
import io.archer.lottery.model.LotteryEvent;
import io.archer.lottery.model.Prize;
import io.archer.lottery.repository.LotteryEventRepository;
import io.archer.lottery.repository.PrizeRepository;
import io.archer.lottery.util.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LotteryServiceTest {

    @Mock
    private LotteryEventRepository lotteryEventRepository;

    @Mock
    private PrizeRepository prizeRepository;

    @Mock
    private LotteryEventCache lotteryEventCache;

    @Mock
    private PrizeQuotaCache prizeQuotaCache;

    @Mock
    private StringRedisTemplate redisTemplate;

    @InjectMocks
    private LotteryService lotteryService;

    private LotteryEvent sampleEvent;
    private Prize samplePrize;

    @BeforeEach
    void setUp() {
        sampleEvent = new LotteryEvent();
        sampleEvent.setId("event-1");
        sampleEvent.setName("Test Event");
        sampleEvent.setMaxDrawsPerUser(5);
        sampleEvent.setStartAt(Instant.now().plus(1, ChronoUnit.HOURS));
        sampleEvent.setEndAt(Instant.now().plus(2, ChronoUnit.HOURS));
        sampleEvent.setPrizes(new ArrayList<>());

        samplePrize = new Prize();
        samplePrize.setId("prize-1");
        samplePrize.setName("Test Prize");
        samplePrize.setQuota(10);
        samplePrize.setWeight(10.0f);
        samplePrize.setEvent(sampleEvent);
    }

    @Test
    void createEvent_Success() throws GlobalException {
        when(lotteryEventRepository.save(any(LotteryEvent.class))).thenReturn(sampleEvent);

        LotteryEvent createdEvent = lotteryService.createEvent(
                sampleEvent.getName(),
                sampleEvent.getMaxDrawsPerUser(),
                sampleEvent.getStartAt(),
                sampleEvent.getEndAt()
        );

        assertNotNull(createdEvent);
        assertEquals(sampleEvent.getName(), createdEvent.getName());
        verify(lotteryEventRepository).save(any(LotteryEvent.class));
        verify(lotteryEventCache).cache(any(LotteryEvent.class));
    }

    @Test
    void createEvent_InvalidMaxDraws() {
        assertThrows(GlobalException.class, () ->
                lotteryService.createEvent("Test", 0, Instant.now().plusSeconds(60), Instant.now().plusSeconds(120))
        );
        assertThrows(GlobalException.class, () ->
                lotteryService.createEvent("Test", -1, Instant.now().plusSeconds(60), Instant.now().plusSeconds(120))
        );
    }

    @Test
    void createEvent_InvalidDates() {
        Instant now = Instant.now();
        // Start after End
        assertThrows(GlobalException.class, () ->
                lotteryService.createEvent("Test", 1, now.plusSeconds(120), now.plusSeconds(60))
        );
        // Start before Now
        assertThrows(GlobalException.class, () ->
                lotteryService.createEvent("Test", 1, now.minusSeconds(60), now.plusSeconds(60))
        );
        // End before Now
        assertThrows(GlobalException.class, () ->
                lotteryService.createEvent("Test", 1, now.plusSeconds(60), now.minusSeconds(60))
        );
    }

    @Test
    void getEvents_Success() {
        when(lotteryEventRepository.findAll()).thenReturn(List.of(sampleEvent));

        List<LotteryEvent> events = lotteryService.getEvents();

        assertFalse(events.isEmpty());
        assertEquals(1, events.size());
        assertEquals(sampleEvent.getId(), events.get(0).getId());
    }

    @Test
    void modifyEvent_Success() throws GlobalException {
        when(lotteryEventRepository.findById(sampleEvent.getId())).thenReturn(Optional.of(sampleEvent));
        when(lotteryEventRepository.save(any(LotteryEvent.class))).thenReturn(sampleEvent);

        LotteryEvent modifiedEvent = lotteryService.modifyEvent(
                sampleEvent.getId(),
                "New Name",
                10,
                sampleEvent.getStartAt(),
                sampleEvent.getEndAt()
        );

        assertEquals("New Name", modifiedEvent.getName());
        assertEquals(10, modifiedEvent.getMaxDrawsPerUser());
        verify(lotteryEventCache).cache(any(LotteryEvent.class));
    }

    @Test
    void modifyEvent_NotFound() {
        when(lotteryEventRepository.findById("non-existent")).thenReturn(Optional.empty());

        assertThrows(GlobalException.class, () ->
                lotteryService.modifyEvent("non-existent", "Name", 1, Instant.now(), Instant.now())
        );
    }

    @Test
    void deleteEvent_Success() {
        doNothing().when(lotteryEventRepository).deleteById(sampleEvent.getId());

        lotteryService.deleteEvent(sampleEvent.getId());

        verify(lotteryEventRepository).deleteById(sampleEvent.getId());
        verify(lotteryEventCache).remove(sampleEvent.getId());
    }

    @Test
    void addPrize_Success() throws GlobalException {
        when(lotteryEventRepository.findById(sampleEvent.getId())).thenReturn(Optional.of(sampleEvent));
        when(prizeRepository.save(any(Prize.class))).thenReturn(samplePrize);

        Prize createdPrize = lotteryService.addPrize(
                sampleEvent.getId(),
                "New Prize",
                5,
                20.0f
        );

        assertNotNull(createdPrize);
        verify(prizeRepository).save(any(Prize.class));
        verify(prizeQuotaCache).cache(anyList());
    }

    @Test
    void addPrize_EventNotFound() {
        when(lotteryEventRepository.findById("non-existent")).thenReturn(Optional.empty());

        assertThrows(GlobalException.class, () ->
                lotteryService.addPrize("non-existent", "Prize", 1, 10.0f)
        );
    }

    @Test
    void addPrize_WeightExceeded() {
        sampleEvent.getPrizes().add(samplePrize); // Existing prize with weight 10
        samplePrize.setWeight(95.0f); // Total would be 105
        
        when(lotteryEventRepository.findById(sampleEvent.getId())).thenReturn(Optional.of(sampleEvent));

        assertThrows(GlobalException.class, () ->
                lotteryService.addPrize(sampleEvent.getId(), "Heavy Prize", 1, 95.0f)
        );
    }

    @Test
    void getPrizes_Success() {
        when(prizeRepository.findByEventId(sampleEvent.getId())).thenReturn(List.of(samplePrize));

        List<Prize> prizes = lotteryService.getPrizes(sampleEvent.getId());

        assertFalse(prizes.isEmpty());
        assertEquals(1, prizes.size());
    }

    @Test
    void modifyPrize_Success() throws GlobalException {
        when(prizeRepository.findById(samplePrize.getId())).thenReturn(Optional.of(samplePrize));
        when(prizeRepository.save(any(Prize.class))).thenReturn(samplePrize);

        Prize modifiedPrize = lotteryService.modifyPrize(
                sampleEvent.getId(),
                samplePrize.getId(),
                "Updated Name",
                20,
                15.0f
        );

        assertEquals("Updated Name", modifiedPrize.getName());
        assertEquals(20, modifiedPrize.getQuota());
        verify(prizeQuotaCache).cache(anyList());
    }

    @Test
    void modifyPrize_NotFound() {
        when(prizeRepository.findById("non-existent")).thenReturn(Optional.empty());

        assertThrows(GlobalException.class, () ->
                lotteryService.modifyPrize("event-1", "non-existent", "Name", 1, 10.0f)
        );
    }

    @Test
    void modifyPrize_WrongEvent() {
        LotteryEvent otherEvent = new LotteryEvent();
        otherEvent.setId("event-2");
        samplePrize.setEvent(otherEvent);
        
        when(prizeRepository.findById(samplePrize.getId())).thenReturn(Optional.of(samplePrize));

        assertThrows(GlobalException.class, () ->
                lotteryService.modifyPrize("event-1", samplePrize.getId(), "Name", 1, 10.0f)
        );
    }

    @Test
    void modifyPrize_WeightExceeded() {
        Prize otherPrize = new Prize();
        otherPrize.setId("prize-2");
        otherPrize.setWeight(90.0f);
        sampleEvent.getPrizes().add(otherPrize);
        sampleEvent.getPrizes().add(samplePrize);
        
        when(prizeRepository.findById(samplePrize.getId())).thenReturn(Optional.of(samplePrize));

        // Trying to update samplePrize to 20.0f, total would be 90 + 20 = 110
        assertThrows(GlobalException.class, () ->
                lotteryService.modifyPrize(sampleEvent.getId(), samplePrize.getId(), "Name", 1, 20.0f)
        );
    }

    @Test
    void removePrize_Success() {
        doNothing().when(prizeRepository).deleteById(samplePrize.getId());

        lotteryService.removePrize(sampleEvent.getId(), samplePrize.getId());

        verify(prizeRepository).deleteById(samplePrize.getId());
        verify(prizeQuotaCache).remove(samplePrize.getId(), sampleEvent.getId());
    }

    @Test
    void testProbabilityDistribution() {
        // Setup
        LotteryEvent event = new LotteryEvent();
        event.setId("event-dist");
        event.setName("Distribution Event");
        event.setMaxDrawsPerUser(10000);
        event.setStartAt(Instant.now().minusSeconds(60));
        event.setEndAt(Instant.now().plusSeconds(60));

        Prize p1 = new Prize(); p1.setId("p1"); p1.setWeight(10.0f); p1.setQuota(1000); p1.setEvent(event);
        Prize p2 = new Prize(); p2.setId("p2"); p2.setWeight(20.0f); p2.setQuota(1000); p2.setEvent(event);
        Prize p3 = new Prize(); p3.setId("p3"); p3.setWeight(30.0f); p3.setQuota(1000); p3.setEvent(event);
        event.setPrizes(List.of(p1, p2, p3));

        when(lotteryEventCache.get("event-dist")).thenReturn(event);
        when(prizeRepository.findById("p1")).thenReturn(Optional.of(p1));
        when(prizeRepository.findById("p2")).thenReturn(Optional.of(p2));
        when(prizeRepository.findById("p3")).thenReturn(Optional.of(p3));

        // Mock Redis Lua Script
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any()))
                .thenAnswer(invocation -> {
                    String randomStr = invocation.getArgument(3);
                    int randomVal = Integer.parseInt(randomStr);

                    // 0-9 (10%), 10-29 (20%), 30-59 (30%)
                    if (randomVal < 10) return "p1";
                    if (randomVal < 30) return "p2";
                    if (randomVal < 60) return "p3";
                    return "-2"; // No prize
                });

        Map<String, Integer> results = new HashMap<>();
        results.put("p1", 0);
        results.put("p2", 0);
        results.put("p3", 0);
        results.put("no-prize", 0);

        for (int i = 0; i < 1000; i++) {
            try {
                Tuple<LotteryEvent, Prize> result = lotteryService.draw("user", "event-dist");
                if (result.getSecond() != null) {
                    results.put(result.getSecond().getId(), results.get(result.getSecond().getId()) + 1);
                } else {
                    results.put("no-prize", results.get("no-prize") + 1);
                }
            } catch (GlobalException e) {
                fail("Should not throw exception");
            }
        }

        // Allow 10% tolerance
        System.out.println(results);
        assertTrue(results.get("p1") > 50 && results.get("p1") < 150, "P1 should be around 100, got " + results.get("p1"));
        assertTrue(results.get("p2") > 150 && results.get("p2") < 250, "P2 should be around 200, got " + results.get("p2"));
        assertTrue(results.get("p3") > 250 && results.get("p3") < 350, "P3 should be around 300, got " + results.get("p3"));
        assertTrue(results.get("no-prize") > 350 && results.get("no-prize") < 450, "No Prize should be around 400, got " + results.get("no-prize"));
    }

    @Test
    void testConcurrentDraw() throws InterruptedException {
        int threadCount = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        LotteryEvent event = new LotteryEvent();
        event.setId("event-concurrent");
        event.setMaxDrawsPerUser(threadCount + 10); // Ensure enough draws
        event.setStartAt(Instant.now().minusSeconds(60));
        event.setEndAt(Instant.now().plusSeconds(60));

        Prize prize = new Prize();
        prize.setId("prize-c");

        when(lotteryEventCache.get("event-concurrent")).thenReturn(event);
        when(prizeRepository.findById("prize-c")).thenReturn(Optional.of(prize));

        // Mock Redis to always return success
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any()))
                .thenReturn("prize-c");

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    lotteryService.draw("user_1", "event-concurrent");
                } catch (GlobalException e) {
                    // ignore
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();

        // Verify redis execute was called 100 times
        verify(redisTemplate, times(threadCount)).execute(any(RedisScript.class), anyList(), any(), any());
    }
}
