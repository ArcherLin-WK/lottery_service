package io.archer.lottery.service;

import io.archer.lottery.model.DrawRecord;
import io.archer.lottery.repository.DrawRecordRepository;
import io.archer.lottery.repository.PrizeRepository;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;

@Service
public class DrawRecordService implements ApplicationRunner {

    private final DrawRecordRepository drawRecordRepository;
    private final PrizeRepository prizeRepository;
    private final BlockingQueue<DrawRecord> taskQueue;
    private final ExecutorService executorService;
    private volatile boolean running = true;

    public DrawRecordService(DrawRecordRepository drawRecordRepository, PrizeRepository prizeRepository) {
        this.drawRecordRepository = drawRecordRepository;
        this.prizeRepository = prizeRepository;
        this.taskQueue = new LinkedBlockingQueue<>();
        // Initialize a single thread executor to act as the daemon consumer
        this.executorService = Executors.newSingleThreadExecutor();
    }

    /**
     * Public method to receive tasks from other parts of the application.
     */
    public boolean submitTask(DrawRecord record) {
        return taskQueue.offer(record);
    }

    @Override
    public void run(ApplicationArguments args) {
        executorService.submit(this::processQueue);
    }

    private void save(DrawRecord record) {
        if (record.getPrize() != null) {
            prizeRepository.incrementRedemption(record.getPrize().getId());
        }
        drawRecordRepository.save(record);
    }

    private void processQueue() {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                // take() blocks until an element is available
                DrawRecord record = taskQueue.take();
                save(record);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                // Log error to prevent the loop from crashing on a single bad record
                System.err.println("Error saving draw record: " + e.getMessage());
            }
        }
    }

    @PreDestroy
    public void stopDaemon() {
        running = false;
        // Process remaining tasks before shutting down
        while (!taskQueue.isEmpty()) {
            try {
                DrawRecord record = taskQueue.poll();
                if (record != null) {
                    save(record);
                }
            } catch (Exception e) {
                System.err.println("Error saving remaining draw record: " + e.getMessage());
            }
        }
        executorService.shutdownNow();
    }
}
