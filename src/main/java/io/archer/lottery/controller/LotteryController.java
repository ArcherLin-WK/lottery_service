package io.archer.lottery.controller;

import io.archer.lottery.dto.*;
import io.archer.lottery.exception.GlobalException;
import io.archer.lottery.model.DrawRecord;
import io.archer.lottery.model.LotteryEvent;
import io.archer.lottery.model.Prize;
import io.archer.lottery.service.DrawRecordService;
import io.archer.lottery.service.LotteryService;
import io.archer.lottery.util.Tuple;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/lotteries")
public class LotteryController {

    @Autowired
    private LotteryService lotteryService;

    @Autowired
    private DrawRecordService drawRecordService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LotteryResponse> createLottery(
            @Valid @RequestBody CreateLotteryRequest request
    ) throws GlobalException {
        LotteryEvent event = lotteryService.createEvent(
                request.getName(),
                request.getMaxDrawsPerUser(),
                request.getStartAt(),
                request.getEndAt()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(LotteryResponse.valueOf(event));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<LotteryResponse>> getLotteries() {
        List<LotteryEvent> events = lotteryService.getEvents();
        return ResponseEntity.ok(events.stream().map(LotteryResponse::valueOf).toList());
    }

    @PutMapping("/{lotteryId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LotteryResponse> modifyLottery(
            @PathVariable String lotteryId,
            @Valid @RequestBody ModifyLotteryRequest request
    ) throws GlobalException {
        LotteryEvent event = lotteryService.modifyEvent(
                lotteryId,
                request.getName(),
                request.getMaxDrawsPerUser(),
                request.getStartAt(),
                request.getEndAt()
        );
        return ResponseEntity.ok(LotteryResponse.valueOf(event));
    }

    @DeleteMapping("/{lotteryId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteLottery(@PathVariable String lotteryId) {
        lotteryService.deleteEvent(lotteryId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{lotteryId}/prizes")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PrizeResponse> addPrize(
            @PathVariable String lotteryId,
            @Valid @RequestBody AddPrizeRequest request
    ) throws GlobalException {
        Prize prize = lotteryService.addPrize(
                lotteryId,
                request.getName(),
                request.getQuota(),
                request.getWeight()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(PrizeResponse.valueOf(prize));
    }

    @GetMapping("/{lotteryId}/prizes")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<PrizeResponse>> getPrizes(@PathVariable String lotteryId) {
        List<Prize> prizes = lotteryService.getPrizes(lotteryId);
        return ResponseEntity.ok(prizes.stream().map(PrizeResponse::valueOf).toList());
    }

    @PutMapping("/{lotteryId}/prizes/{prizeId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PrizeResponse> modifyPrize(
            @PathVariable String lotteryId,
            @PathVariable String prizeId,
            @Valid @RequestBody ModifyPrizeRequest request
    ) throws GlobalException {
        Prize prize = lotteryService.modifyPrize(
                lotteryId, prizeId, request.getName(), request.getQuota(), request.getWeight()
        );
        return ResponseEntity.ok(PrizeResponse.valueOf(prize));
    }

    @DeleteMapping("/{lotteryId}/prizes/{prizeId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> removePrize(
            @PathVariable String lotteryId,
            @PathVariable String prizeId
    ) {
        lotteryService.removePrize(lotteryId, prizeId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{lotteryId}/draw")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<DrawResult> draw(
            @PathVariable String lotteryId, @Valid @RequestBody DrawRequest request
    ) throws GlobalException {
        Tuple<LotteryEvent, Prize> drawResult = lotteryService.draw(request.getUserId(), lotteryId);
        LotteryEvent lotteryEvent = drawResult.getFirst();
        Prize prize = drawResult.getSecond();

        // create a draw record and put it to the queue.
        DrawResult result;
        DrawRecord drawRecord = new DrawRecord();
        drawRecord.setUserId(request.getUserId());
        drawRecord.setEvent(lotteryEvent);
        drawRecord.setCreatedAt(Instant.now());
        if (prize == null) {
            result = new DrawResult("no_prize", null, false);
            drawRecord.setPrize(null);
        } else {
            result = new DrawResult(prize.getName(), prize.getId(), true);
            drawRecord.setPrize(prize);
        }
        drawRecordService.submitTask(drawRecord);
        return ResponseEntity.ok(result);
    }
}
