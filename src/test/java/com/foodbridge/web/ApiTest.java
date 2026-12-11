package com.foodbridge.web;

import com.foodbridge.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end HTTP tests: request validation, error format and the main user journey. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestData.class)
class ApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;

    @BeforeEach
    void clean() {
        data.reset();
    }

    private static final String DONOR = """
            {"name":"Spice Route","donorType":"RESTAURANT","email":"Kitchen@Spice.example",
             "latitude":12.9784,"longitude":77.6408}""";

    private static final String RECIPIENT = """
            {"name":"Hope Shelter","orgType":"SHELTER","email":"hope@shelter.example",
             "latitude":12.9857,"longitude":77.6057,"dailyCapacity":100,"hasRefrigeration":true}""";

    @Test
    void fullJourneyFromDonationToDelivery() throws Exception {
        long donorId = idOf(mvc.perform(post("/api/donors").contentType(MediaType.APPLICATION_JSON).content(DONOR))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("kitchen@spice.example"))
                .andReturn());
        mvc.perform(post("/api/recipients").contentType(MediaType.APPLICATION_JSON).content(RECIPIENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acceptsVeg").value(true));

        long listingId = idOf(mvc.perform(post("/api/listings").contentType(MediaType.APPLICATION_JSON).content("""
                        {"donorId":%d,"title":"Veg biryani","dietType":"VEG","quantityMeals":40,
                         "shelfLifeMinutes":240}""".formatted(donorId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.remainingMeals").value(40))
                .andExpect(jsonPath("$.donorName").value("Spice Route"))
                .andReturn());

        mvc.perform(post("/api/matching/run").param("strategy", "MIN_COST_FLOW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.mealsAllocated").value(40));

        MvcResult allocations = mvc.perform(get("/api/listings/{id}/allocations", listingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andReturn();
        long allocationId = Long.parseLong(allocations.getResponse().getContentAsString()
                .replaceAll("(?s)^\\[\\{\"id\":(\\d+).*", "$1"));

        mvc.perform(post("/api/allocations/{id}/deliver", allocationId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));
        mvc.perform(post("/api/allocations/{id}/pickup", allocationId)).andExpect(status().isOk());
        mvc.perform(post("/api/allocations/{id}/deliver", allocationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        mvc.perform(get("/api/analytics/impact"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.mealsDelivered").value(40))
                .andExpect(jsonPath("$.co2eAvoidedKg").value(40.0));
    }

    @Test
    void validationErrorsUseProblemDetails() throws Exception {
        mvc.perform(post("/api/donors").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"donorType\":\"RESTAURANT\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mvc.perform(post("/api/recipients").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Picky","orgType":"NGO","email":"p@x.example","latitude":1,"longitude":1,
                         "dailyCapacity":10,"acceptsVeg":false,"acceptsNonVeg":false}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("veg")));

        mvc.perform(get("/api/matching/simulate").param("listings", "5000"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateEmailIsAConflict() throws Exception {
        mvc.perform(post("/api/donors").contentType(MediaType.APPLICATION_JSON).content(DONOR))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/donors").contentType(MediaType.APPLICATION_JSON).content(DONOR))
                .andExpect(status().isConflict());
    }

    @Test
    void listingRules() throws Exception {
        long donorId = data.donor();
        mvc.perform(post("/api/listings").contentType(MediaType.APPLICATION_JSON).content("""
                        {"donorId":%d,"title":"x","dietType":"VEG","quantityMeals":5,
                         "shelfLifeMinutes":60,"expiresAt":"2030-01-01T00:00:00Z"}""".formatted(donorId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("exactly one")));
        mvc.perform(post("/api/listings").contentType(MediaType.APPLICATION_JSON).content("""
                        {"donorId":999999,"title":"x","dietType":"VEG","quantityMeals":5,"shelfLifeMinutes":60}"""))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/listings").contentType(MediaType.APPLICATION_JSON).content("""
                        {"donorId":%d,"title":"x","dietType":"VEG","quantityMeals":5,
                         "expiresAt":"2020-01-01T00:00:00Z","preparedAt":"2019-12-31T20:00:00Z"}""".formatted(donorId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("expired")));
    }

    @Test
    void photoUploadRoundTripWithoutAws() throws Exception {
        long listingId = data.listing(data.donor(), 10, Instant.now(), Duration.ofHours(3));

        MvcResult upload = mvc.perform(post("/api/listings/{id}/photo", listingId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contentType\":\"image/png\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("PUT"))
                .andExpect(jsonPath("$.url").value(startsWith("/api/local-photos/listings/" + listingId + "/")))
                .andReturn();
        String url = upload.getResponse().getContentAsString().replaceAll("(?s).*\"url\":\"([^\"]+)\".*", "$1");

        byte[] png = {(byte) 0x89, 'P', 'N', 'G'};
        mvc.perform(put(url).contentType(MediaType.IMAGE_PNG).content(png)).andExpect(status().isOk());
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().bytes(png));
        mvc.perform(get("/api/listings/{id}", listingId)).andExpect(jsonPath("$.photoUrl").value(url));

        mvc.perform(post("/api/listings/{id}/photo", listingId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contentType\":\"text/html\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/local-photos/../../etc/passwd")).andExpect(status().is4xxClientError());
    }

    @Test
    void simulationComparesStrategies() throws Exception {
        mvc.perform(get("/api/matching/simulate").param("listings", "80").param("recipients", "40").param("seed", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategies", hasSize(2)))
                .andExpect(jsonPath("$.extraMealsSavedByOptimal").value(338));
    }

    private static long idOf(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("(?s)^\\{\"id\":(\\d+).*", "$1"));
    }
}
