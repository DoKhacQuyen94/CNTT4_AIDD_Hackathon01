package com.pawcare;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Transactional
class PawCareIntegrationTest {

  @Autowired private MockMvc mockMvc;

  @Test
  void healthReturnsConfiguredToday() throws Exception {
    mockMvc
        .perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ok", is(true)))
        .andExpect(jsonPath("$.today", is("2026-12-20")));
  }

  @Test
  void listAndFilterStays() throws Exception {
    // All 9 sample stays ordered by id ASC
    mockMvc
        .perform(get("/api/stays"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(9)))
        .andExpect(jsonPath("$[0].id", is(1)))
        .andExpect(jsonPath("$[0].petName", is("Milo")));

    // Filter with leading/trailing spaces and lowercase
    mockMvc
        .perform(get("/api/stays").param("petName", "  milo  "))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].petName", is("Milo")));

    // Filter by status
    mockMvc
        .perform(get("/api/stays").param("status", "CANCELLED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].petName", is("Kiki")));

    // Invalid status -> 400
    mockMvc
        .perform(get("/api/stays").param("status", "INVALID"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void createStaySuccessAndValidations() throws Exception {
    // Create valid LARGE stay
    mockMvc
        .perform(
            post("/api/stays")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "petName": "Coco",
                      "ownerName": "Nguyen Van A",
                      "kennelType": "LARGE",
                      "checkInDate": "2026-12-26",
                      "nights": 3
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.totalPrice", is(750000)))
        .andExpect(jsonPath("$.status", is("BOOKED")));

    // Invalid calendar date 2026-02-31 -> 400
    mockMvc
        .perform(
            post("/api/stays")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "petName": "Coco",
                      "ownerName": "Nguyen Van A",
                      "kennelType": "SMALL",
                      "checkInDate": "2026-02-31",
                      "nights": 2
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());

    // Date before TODAY -> 400
    mockMvc
        .perform(
            post("/api/stays")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "petName": "Coco",
                      "ownerName": "Nguyen Van A",
                      "kennelType": "SMALL",
                      "checkInDate": "2026-12-19",
                      "nights": 2
                    }
                    """))
        .andExpect(status().isBadRequest());

    // Nights > 30 -> 400
    mockMvc
        .perform(
            post("/api/stays")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "petName": "Coco",
                      "ownerName": "Nguyen Van A",
                      "kennelType": "SMALL",
                      "checkInDate": "2026-12-24",
                      "nights": 31
                    }
                    """))
        .andExpect(status().isBadRequest());

    // 2026-12-26 already has 4 SMALL stays -> 409
    mockMvc
        .perform(
            post("/api/stays")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "petName": "FullPet",
                      "ownerName": "Test",
                      "kennelType": "SMALL",
                      "checkInDate": "2026-12-26",
                      "nights": 1
                    }
                    """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void cancelStayRules() throws Exception {
    // Cancel stay #1 (BOOKED) -> 200
    mockMvc
        .perform(post("/api/stays/1/cancel"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("CANCELLED")));

    // Cancel again (already CANCELLED) -> 409
    mockMvc.perform(post("/api/stays/1/cancel")).andExpect(status().isConflict());

    // Cancel COMPLETED stay #5 -> 409
    mockMvc.perform(post("/api/stays/5/cancel")).andExpect(status().isConflict());

    // Cancel non-existent -> 404
    mockMvc.perform(post("/api/stays/999/cancel")).andExpect(status().isNotFound());
  }

  @Test
  void rescheduleFeeTiersCapacityAndLimit() throws Exception {
    // Stay #1 (Milo, 2026-12-25, 400000): 5 days before -> 0 fee
    mockMvc
        .perform(
            post("/api/stays/1/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-27\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee", is(0)))
        .andExpect(jsonPath("$.stay.rescheduleCount", is(1)))
        .andExpect(jsonPath("$.history", hasSize(1)));

    // Stay #2 (Bong, 2026-12-22, 600000): 2 days before -> 15% = 90000
    mockMvc
        .perform(
            post("/api/stays/2/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-28\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee", is(90000)))
        .andExpect(jsonPath("$.stay.totalFee", is(90000)));

    // 2nd reschedule on Stay #2 (now 2026-12-28, 8 days before -> 0 fee)
    mockMvc
        .perform(
            post("/api/stays/2/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-29\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stay.rescheduleCount", is(2)))
        .andExpect(jsonPath("$.history", hasSize(2)));

    // 3rd reschedule on Stay #2 -> 409
    mockMvc
        .perform(
            post("/api/stays/2/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-30\"}"))
        .andExpect(status().isConflict());

    // Stay #3 (Lucky, LARGE, 2026-12-20, 500000): 0 days before -> 30% = 150000
    // Also tests LARGE capacity on 2026-12-26 is separate from SMALL (4/4 SMALL, 0/4 LARGE)
    mockMvc
        .perform(
            post("/api/stays/3/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-26\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee", is(150000)))
        .andExpect(jsonPath("$.stay.checkInDate", is("2026-12-26")));

    // SMALL stay #1 trying to move to full SMALL date 2026-12-26 -> 409
    mockMvc
        .perform(
            post("/api/stays/1/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-26\"}"))
        .andExpect(status().isConflict());

    // Same date -> 400
    mockMvc
        .perform(
            post("/api/stays/1/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-27\"}"))
        .andExpect(status().isBadRequest());

    // Past date -> 400
    mockMvc
        .perform(
            post("/api/stays/1/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-19\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void completeStayWithPaw10AndDailyReport() throws Exception {
    // Reschedule stay #2 first (fee 90000, newDate 2026-12-29)
    mockMvc
        .perform(
            post("/api/stays/2/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-29\"}"))
        .andExpect(status().isOk());

    // Complete stay #2 with PAW10 (3 nights >= 2, 10% of 600000 = 60000)
    // finalAmount = 600000 + 90000 - 60000 = 630000
    mockMvc
        .perform(
            post("/api/stays/2/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("COMPLETED")))
        .andExpect(jsonPath("$.discount", is(60000)))
        .andExpect(jsonPath("$.finalAmount", is(630000)));

    // After COMPLETED, cannot cancel or reschedule -> 409
    mockMvc.perform(post("/api/stays/2/cancel")).andExpect(status().isConflict());
    mockMvc
        .perform(
            post("/api/stays/2/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-30\"}"))
        .andExpect(status().isConflict());

    // Stay #6 has 1 night -> PAW10 rejected with 400
    mockMvc
        .perform(
            post("/api/stays/6/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isBadRequest());

    // Invalid loyalty code -> 400
    mockMvc
        .perform(
            post("/api/stays/6/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loyaltyCode\":\"BADCODE\"}"))
        .andExpect(status().isBadRequest());

    // Daily report for 2026-12-29
    mockMvc
        .perform(get("/api/reports/daily").param("date", "2026-12-29"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedCount", is(1)))
        .andExpect(jsonPath("$.baseRevenue", is(600000)))
        .andExpect(jsonPath("$.totalRescheduleFee", is(90000)))
        .andExpect(jsonPath("$.totalDiscount", is(60000)))
        .andExpect(jsonPath("$.netRevenue", is(630000)));

    // Daily report for 2026-12-26 (4 SMALL BOOKED, 0 LARGE BOOKED)
    mockMvc
        .perform(get("/api/reports/daily").param("date", "2026-12-26"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.smallCapacity.used", is(4)))
        .andExpect(jsonPath("$.smallCapacity.remaining", is(0)))
        .andExpect(jsonPath("$.largeCapacity.used", is(0)))
        .andExpect(jsonPath("$.largeCapacity.remaining", is(4)));

    // Missing/invalid report date -> 400
    mockMvc.perform(get("/api/reports/daily")).andExpect(status().isBadRequest());
    mockMvc
        .perform(get("/api/reports/daily").param("date", "2026-02-31"))
        .andExpect(status().isBadRequest());
  }
}
