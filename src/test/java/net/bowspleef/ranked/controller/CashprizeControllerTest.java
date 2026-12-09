package net.bowspleef.ranked.controller;

import net.bowspleef.ranked.dto.CashprizeDonationRequest;
import net.bowspleef.ranked.dto.CashprizeDonationResponse;
import net.bowspleef.ranked.dto.CashprizePositionResponse;
import net.bowspleef.ranked.dto.CashprizeResponse;
import net.bowspleef.ranked.dto.CashprizeSummaryResponse;
import net.bowspleef.ranked.dto.PageResponse;
import net.bowspleef.ranked.exception.CashprizeClosedException;
import net.bowspleef.ranked.exception.CashprizeHasDonationsException;
import net.bowspleef.ranked.exception.CashprizeNotFoundException;
import net.bowspleef.ranked.exception.DonationNotFoundException;
import net.bowspleef.ranked.exception.InvalidCashprizeShareException;
import net.bowspleef.ranked.exception.InvalidDonationLinkException;
import net.bowspleef.ranked.exception.PrizeNotFoundException;
import net.bowspleef.ranked.exception.SeasonNotActiveException;
import net.bowspleef.ranked.model.SeasonStatus;
import net.bowspleef.ranked.service.CashprizeService;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 048: the endpoints of the cashprize and their error codes. */
@WebMvcTest(value = CashprizeController.class, excludeAutoConfiguration = {
        DataSourceAutoConfiguration.class,
        MybatisAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,
        org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration.class
})
class CashprizeControllerTest {

    private static final String ADMIN = "111111111111111111";
    private static final UUID A = UUID.fromString("00b518d2-d4c3-467f-84c4-52d8c77759d3");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CashprizeService service;

    private static CashprizeResponse cashprize() {
        return new CashprizeResponse(7L, "Season 7", "bowspleef_1v1", true, true, 1000,
                List.of(5000, 2500), 1250, 1, SeasonStatus.ACTIVE, null);
    }

    @Test
    void listsTheEligibleSeasons_REQ_048_01_REQ_048_11() throws Exception {
        when(service.getEligible()).thenReturn(List.of(cashprize()));

        mockMvc.perform(get("/api/v1/cashprizes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].seasonId").value(7))
                .andExpect(jsonPath("$[0].open").value(true))
                .andExpect(jsonPath("$[0].fundingShareBp").value(1000))
                .andExpect(jsonPath("$[0].totalCents").value(1250));
    }

    @Test
    void summaryGivesTheFundingShareAndEachPosition_REQ_048_06_REQ_048_19() throws Exception {
        when(service.getSummary(7L)).thenReturn(new CashprizeSummaryResponse(7L, "Season 7", false,
                OffsetDateTime.now(), 10_000, 1000, 1000, 9000, 0,
                List.of(new CashprizePositionResponse(1, 5000, 4500, A, "Alice", null)), SeasonStatus.ENDED, null));

        mockMvc.perform(get("/api/v1/cashprizes/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fundingCents").value(1000))
                .andExpect(jsonPath("$.poolCents").value(9000))
                .andExpect(jsonPath("$.positions[0].amountCents").value(4500))
                .andExpect(jsonPath("$.positions[0].username").value("Alice"));
    }

    @Test
    void aSeasonNotEligibleIs404_REQ_048_01() throws Exception {
        when(service.getSummary(8L)).thenThrow(new CashprizeNotFoundException("not eligible"));

        mockMvc.perform(get("/api/v1/cashprizes/8"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CASHPRIZE_NOT_FOUND"));
    }

    @Test
    void eligibilityOfAnEndedSeasonIsRefused() throws Exception {
        when(service.setEligible(eq(7L), anyBoolean(), anyString())).thenThrow(new SeasonNotActiveException("ended"));

        mockMvc.perform(put("/api/v1/cashprizes/7/eligibility").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eligible\": true, \"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEASON_NOT_ACTIVE"));
    }

    @Test
    void splitAndFundingShareErrors_REQ_048_08_REQ_048_16() throws Exception {
        when(service.setSplit(eq(7L), any(), anyString())).thenThrow(new InvalidCashprizeShareException("101 %"));
        when(service.setFundingShare(eq(7L), anyInt(), anyString()))
                .thenThrow(new CashprizeHasDonationsException("donations"));

        mockMvc.perform(put("/api/v1/cashprizes/7/split").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sharesBp\": [9000, 2000], \"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CASHPRIZE_SHARE"));
        mockMvc.perform(put("/api/v1/cashprizes/7/funding-share").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fundingShareBp\": 500, \"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASHPRIZE_HAS_DONATIONS"));
    }

    @Test
    void recordsADonation_REQ_048_04() throws Exception {
        when(service.recordDonation(eq(7L), any())).thenReturn(
                new CashprizeDonationResponse(3L, 7L, null, "Bob", false, 1250, OffsetDateTime.now()));

        mockMvc.perform(post("/api/v1/cashprizes/7/donations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"donorName\": \"Bob\", \"amountCents\": 1250, \"anonymous\": false, "
                                + "\"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.amountCents").value(1250));
        verify(service).recordDonation(7L, new CashprizeDonationRequest(null, "Bob", 1250L, false, ADMIN));
    }

    @Test
    void aBadDonationIsRefusedBeforeTheService_REQ_048_04() throws Exception {
        for (String body : List.of(
                "{\"donorName\": \"Bob\", \"amountCents\": 0, \"actorDiscordId\": \"" + ADMIN + "\"}",
                "{\"donorName\": \"Bob\", \"amountCents\": -5, \"actorDiscordId\": \"" + ADMIN + "\"}",
                "{\"donorName\": \" \", \"amountCents\": 100, \"actorDiscordId\": \"" + ADMIN + "\"}",
                "{\"donorName\": \"Bob\", \"amountCents\": 100, \"actorDiscordId\": \"admin\"}",
                "{\"donorName\": \"Bob\", \"donorDiscordId\": \"x\", \"amountCents\": 100, \"actorDiscordId\": \""
                        + ADMIN + "\"}")) {
            mockMvc.perform(post("/api/v1/cashprizes/7/donations").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void aClosedSeasonRefusesDonations_REQ_048_18() throws Exception {
        when(service.recordDonation(eq(7L), any())).thenThrow(new CashprizeClosedException("closed"));

        mockMvc.perform(post("/api/v1/cashprizes/7/donations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"donorName\": \"Bob\", \"amountCents\": 100, \"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASHPRIZE_CLOSED"));
    }

    @Test
    void listsDonationsPaged_REQ_048_07() throws Exception {
        when(service.getDonations(7L, 1, 5)).thenReturn(PageResponse.of(List.of(
                new CashprizeDonationResponse(3L, 7L, "222", "Carol", true, 500, OffsetDateTime.now())), 1, 5, 6));

        mockMvc.perform(get("/api/v1/cashprizes/7/donations").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].anonymous").value(true))
                .andExpect(jsonPath("$.total").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void correctsAndDeletesADonation_REQ_048_17() throws Exception {
        when(service.correctDonation(eq(3L), any())).thenReturn(
                new CashprizeDonationResponse(3L, 7L, null, "Bob", false, 2000, OffsetDateTime.now()));
        doThrow(new DonationNotFoundException("none")).when(service).deleteDonation(9L, ADMIN);

        mockMvc.perform(patch("/api/v1/cashprize-donations/3").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountCents\": 2000, \"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountCents").value(2000));
        mockMvc.perform(delete("/api/v1/cashprize-donations/3").param("actorDiscordId", ADMIN))
                .andExpect(status().isNoContent());
        verify(service).deleteDonation(3L, ADMIN);
        mockMvc.perform(delete("/api/v1/cashprize-donations/9").param("actorDiscordId", ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DONATION_NOT_FOUND"));
    }

    @Test
    void marksAPrizePaid_REQ_048_13() throws Exception {
        when(service.markPaid(7L, 1, ADMIN)).thenReturn(
                new CashprizePositionResponse(1, 5000, 4500, A, "Alice", OffsetDateTime.now()));
        when(service.markPaid(7L, 2, ADMIN)).thenThrow(new PrizeNotFoundException("running"));

        mockMvc.perform(post("/api/v1/cashprizes/7/prizes/1/paid").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidAt").isNotEmpty());
        mockMvc.perform(post("/api/v1/cashprizes/7/prizes/2/paid").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRIZE_NOT_FOUND"));
    }

    @Test
    void readsAndSetsTheDonationLink_REQ_048_03() throws Exception {
        when(service.getDonationLink()).thenReturn(null);
        when(service.setDonationLink("ftp://x", ADMIN)).thenThrow(new InvalidDonationLinkException("https"));
        when(service.setDonationLink("https://paypal.me/x", ADMIN)).thenReturn("https://paypal.me/x");

        mockMvc.perform(get("/api/v1/cashprize-link"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.link").doesNotExist());
        mockMvc.perform(put("/api/v1/cashprize-link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"link\": \"ftp://x\", \"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DONATION_LINK"));
        mockMvc.perform(put("/api/v1/cashprize-link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"link\": \"https://paypal.me/x\", \"actorDiscordId\": \"" + ADMIN + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.link").value("https://paypal.me/x"));
    }
}
