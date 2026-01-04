package io.archer.lottery.controller;

import io.archer.lottery.dto.CreateLotteryRequest;
import io.archer.lottery.model.LotteryEvent;
import io.archer.lottery.model.Prize;
import io.archer.lottery.service.DrawRecordService;
import io.archer.lottery.service.LotteryService;
import io.archer.lottery.util.Tuple;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class LotteryControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LotteryService lotteryService;

    @MockitoBean
    private DrawRecordService drawRecordService;

    @MockitoBean
    private ClientRegistrationRepository clientRegistrationRepository;

    @Test
    @WithMockUser(roles = "ADMIN")
    public void createLottery_WithAdminRole_ShouldBeAllowed() throws Exception {
        CreateLotteryRequest request = new CreateLotteryRequest();
        request.setName("Test Lottery");
        request.setMaxDrawsPerUser(5);
        request.setStartAt(Instant.now().plus(1, ChronoUnit.DAYS));
        request.setEndAt(Instant.now().plus(2, ChronoUnit.DAYS));

        LotteryEvent event = new LotteryEvent();
        event.setId("event-1");
        event.setName("Test Lottery");
        event.setMaxDrawsPerUser(5);
        event.setStartAt(request.getStartAt());
        event.setEndAt(request.getEndAt());
        
        when(lotteryService.createEvent(any(), any(), any(), any())).thenReturn(event);

        mockMvc.perform(post("/api/v1/lotteries")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test Lottery\",\"max_draws_per_user\":5,\"start_at\":\"" + request.getStartAt() + "\",\"end_at\":\"" + request.getEndAt() + "\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(roles = "USER")
    public void createLottery_WithUserRole_ShouldBeForbidden() throws Exception {
        CreateLotteryRequest request = new CreateLotteryRequest();
        request.setName("Test Lottery");
        request.setMaxDrawsPerUser(5);
        request.setStartAt(Instant.now().plus(1, ChronoUnit.DAYS));
        request.setEndAt(Instant.now().plus(2, ChronoUnit.DAYS));

        mockMvc.perform(post("/api/v1/lotteries")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test Lottery\",\"max_draws_per_user\":5,\"start_at\":\"" + request.getStartAt() + "\",\"end_at\":\"" + request.getEndAt() + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    public void draw_WithUserRole_ShouldBeAllowed() throws Exception {
        LotteryEvent event = new LotteryEvent();
        event.setId("event-1");
        Prize prize = new Prize();
        prize.setId("prize-1");
        prize.setName("Test Prize");
        prize.setEvent(event);

        when(lotteryService.draw("user-1", "event-1")).thenReturn(new Tuple<>(event, prize));
        when(drawRecordService.submitTask(any())).thenReturn(true);

        mockMvc.perform(post("/api/v1/lotteries/event-1/draw")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"user_id\":\"user-1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void draw_WithAdminRole_ShouldBeForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/lotteries/event-1/draw")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"user_id\":\"user-1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    public void getLotteries_Unauthenticated_ShouldBeUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/lotteries"))
                .andExpect(status().isUnauthorized());
    }
}
