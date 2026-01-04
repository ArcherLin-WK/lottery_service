package io.archer.lottery.cache;

import io.archer.lottery.model.Prize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class PrizeQuotaCache {
    private final String RENEW_QUOTA_LUA_SCRIPT =
            "local quotaKey = KEYS[1]" +
            "local newQuota = tonumber(ARGV[1])" +
            "redis.call('set', quotaKey, newQuota)" +
            "return '1'";
    private static final String prefixUserDraw = "user:draws:";
    private static final String prefixPrizeQuota = "prize:quota:";
    private static final String prefixPrizeWeight = "prize:weight:";

    // keys: [ userId, eventId ], args: [ maxDraws, weight ]
    public static final String DRAW_LUA_SCRIPT =
            "local userDrawKey = '" + prefixUserDraw + "' .. KEYS[2] .. ':' .. KEYS[1] " +
            "local maxDraws = tonumber(ARGV[1]) " +
            "local currentDraws = tonumber(redis.call('get', userDrawKey) or '0') " +
            "if currentDraws >= maxDraws then return '-1' end " + // over max draws

            "local weightKey = '" + prefixPrizeWeight + "' .. KEYS[2] " +
            "local weight = tonumber(ARGV[2]) " +
            "local prizeList = redis.call('hgetall', weightKey) " +
            "local prizeId = ''" +
            "local probability = 0" +
            "for i = 1, #prizeList, 2 do " +
            "    probability += tonumber(prizeList[i+1])" +
            "    if probability >= weight then " +
            "        prizeId = prizeList[i] " +
            "        break " +
            "    end" +
            "end " +

            "if prizeId == '' then return '-2' end " + // No prize found for this weight

            "local quotaKey = '" + prefixPrizeQuota + "' .. prizeId " +
            "local quotaData = redis.call('hmget', quotaKey, 'quota', 'redemption') " +
            "local quota = tonumber(quotaData[1] or 0) " +
            "local redemption = tonumber(quotaData[2] or 0) " +
            "if quota - redemption <= 0 then return '-3' end " + // ran out of prize

            "redis.call('hincrby', quotaKey, 'redemption', 1) " +
            "redis.call('incr', userDrawKey) " + // Increment draw count only after successful draw
            "return prizeId";

    @Autowired
    private StringRedisTemplate redisTemplate;

    private String quotaKey(String prizeId) {
        return prefixPrizeQuota + prizeId;
    }

    private String weightKey(String eventId) {
        return prefixPrizeWeight + eventId;
    }

    public void cache(List<Prize> prizes) {
        for (Prize prize : prizes) {
            Object value = redisTemplate.opsForHash().get(quotaKey(prize.getId()), "quota");
            if (value == null) {
                redisTemplate.opsForHash().putAll(
                        quotaKey(prize.getId()),
                        Map.of(
                                "quota", prize.getQuota().toString(),
                                "redemption", "0"
                        )
                );
            } else {
                redisTemplate.opsForHash().put(quotaKey(prize.getId()), "quota", prize.getQuota().toString());
            }
            redisTemplate.opsForHash().putAll(
                    weightKey(prize.getEvent().getId()),
                    Map.of(
                            prize.getId(), prize.getWeight().toString()
                    )
            );
            redisTemplate.expireAt(quotaKey(prize.getId()), prize.getEvent().getEndAt());
            redisTemplate.expireAt(weightKey(prize.getEvent().getId()), prize.getEvent().getEndAt());
        }
    }

    public void cache(String userId, String eventId, int numberOfTimes) {
        redisTemplate.opsForValue().set(prefixUserDraw + userId + ":" + eventId, String.valueOf(numberOfTimes));
    }

    public void remove(String prizeId, String eventId) {
        redisTemplate.delete(this.quotaKey(prizeId));
        redisTemplate.opsForHash().delete(weightKey(eventId), prizeId);
    }
}
