package io.archer.lottery.cache;

import io.archer.lottery.model.LotteryEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

@Component
public class LotteryEventCache {
    private final StringRedisTemplate redisTemplate;

    private String key(String eventId) {
        return "lottery:" + eventId;
    }

    public LotteryEventCache(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void cache(LotteryEvent event) {
        redisTemplate.opsForHash().putAll(
                this.key(event.getId()),
                Map.of(
                        "name", event.getName(),
                        "max_draws", event.getMaxDrawsPerUser().toString(),
                        "start_at", String.valueOf(event.getStartAt().getEpochSecond()),
                        "end_at", String.valueOf(event.getEndAt().getEpochSecond())
                )
        );
        redisTemplate.expireAt(this.key(event.getId()), event.getEndAt());
    }

    public void remove(String eventId) {
        redisTemplate.delete(this.key(eventId));
    }

    public LotteryEvent get(String eventId) {
        Map<?, ?> entries = redisTemplate.opsForHash().entries(this.key(eventId));
        if (entries.isEmpty()) {
            return null;
        }
        LotteryEvent event = new LotteryEvent();
        event.setId(eventId);
        event.setName(entries.get("name").toString());
        event.setMaxDrawsPerUser(Integer.parseInt(entries.get("max_draws").toString()));
        event.setStartAt(Instant.ofEpochSecond(Long.parseLong(entries.get("start_at").toString())));
        event.setEndAt(Instant.ofEpochSecond(Long.parseLong(entries.get("end_at").toString())));
        return event;
    }
}
