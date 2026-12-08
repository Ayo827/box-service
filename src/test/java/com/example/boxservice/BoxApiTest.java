package com.example.boxservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Tests share one database, so each test that writes creates its own box
@SpringBootTest
@AutoConfigureMockMvc
class BoxApiTest {

    @Autowired
    private MockMvc mvc;

    private ResultActions create(String txref, int weightLimit, int battery) throws Exception {
        return postJson("/api/boxes", """
                {"txref": "%s", "weightLimit": %d, "batteryCapacity": %d}"""
                .formatted(txref, weightLimit, battery));
    }

    private ResultActions load(String txref, int weight) throws Exception {
        return postJson("/api/boxes/" + txref + "/items", """
                {"items": [{"name": "med-kit_1", "weight": %d, "code": "MED_1"}]}"""
                .formatted(weight));
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void servesTheWebPage() throws Exception {
        mvc.perform(get("/")).andExpect(forwardedUrl("index.html"));
        mvc.perform(get("/app.js")).andExpect(status().isOk());
        mvc.perform(get("/styles.css")).andExpect(status().isOk());
    }

    @Test
    void createsABox() throws Exception {
        create("NEW-1", 500, 90)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/boxes/NEW-1"))
                .andExpect(jsonPath("$.state").value("IDLE"))
                .andExpect(jsonPath("$.remainingCapacity").value(500));
    }

    @Test
    void rejectsADuplicateTxref() throws Exception {
        create("BOX-001", 100, 50).andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"txref\": \"123456789012345678901\", \"weightLimit\": 100, \"batteryCapacity\": 50}",
            "{\"txref\": \"BAD-1\", \"weightLimit\": 501, \"batteryCapacity\": 50}",
            "{\"txref\": \"BAD-2\", \"weightLimit\": 100, \"batteryCapacity\": 101}",
            "{\"txref\": \"BAD-3\", \"weightLimit\": 100.5, \"batteryCapacity\": 50}",
            "{\"txref\": \"BAD-4\", \"weightLimit\": 100, \"batteryCapacity\": 50, \"state\": \"LOADING\"}",
            "{\"weightLimit\": 100, \"batteryCapacity\": 50}",
            "not json"
    })
    void rejectsAnInvalidBox(String body) throws Exception {
        postJson("/api/boxes", body).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"items\": []}",
            "{\"items\": [null]}",
            "{\"items\": [{\"name\": \"has space\", \"weight\": 10, \"code\": \"OK_1\"}]}",
            "{\"items\": [{\"name\": \"ok\", \"weight\": 10, \"code\": \"lower\"}]}",
            "{\"items\": [{\"name\": \"ok\", \"weight\": 0, \"code\": \"OK_1\"}]}"
    })
    void rejectsInvalidItems(String body) throws Exception {
        postJson("/api/boxes/BOX-001/items", body).andExpect(status().isBadRequest());
    }

    @Test
    void loadsABoxAndListsItsItems() throws Exception {
        create("LOAD-1", 300, 80);

        load("LOAD-1", 120)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("LOADING"))
                .andExpect(jsonPath("$.loadedWeight").value(120));

        mvc.perform(get("/api/boxes/LOAD-1/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("med-kit_1"))
                .andExpect(jsonPath("$[0].weight").value(120))
                .andExpect(jsonPath("$[0].code").value("MED_1"));
    }

    @Test
    void refusesToOverfillABox() throws Exception {
        create("HEAVY-1", 100, 80);

        load("HEAVY-1", 101).andExpect(status().isUnprocessableContent());

        mvc.perform(get("/api/boxes/HEAVY-1"))
                .andExpect(jsonPath("$.state").value("IDLE"))
                .andExpect(jsonPath("$.loadedWeight").value(0));
    }

    @Test
    void refusesToLoadOnLowBattery() throws Exception {
        load("BOX-003", 10).andExpect(status().isUnprocessableContent());
        mvc.perform(patch("/api/boxes/BOX-003/state")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\": \"LOADING\"}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void refusesToLoadABoxThatIsOut() throws Exception {
        load("BOX-006", 10).andExpect(status().isConflict());
    }

    @Test
    void listsOnlyBoxesAvailableForLoading() throws Exception {
        mvc.perform(get("/api/boxes").param("available", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.txref == 'BOX-001')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.txref == 'BOX-004')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.txref == 'BOX-003')]").isEmpty())
                .andExpect(jsonPath("$[?(@.txref == 'BOX-005')]").isEmpty())
                .andExpect(jsonPath("$[?(@.txref == 'BOX-006')]").isEmpty());
    }

    @Test
    void reportsBatteryLevel() throws Exception {
        mvc.perform(get("/api/boxes/BOX-003/battery"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batteryCapacity").value(15));
    }

    @Test
    void returnsNotFoundForAnUnknownBox() throws Exception {
        mvc.perform(get("/api/boxes/NOPE/battery")).andExpect(status().isNotFound());
        mvc.perform(get("/api/boxes/NOPE/items")).andExpect(status().isNotFound());
        load("NOPE", 10).andExpect(status().isNotFound());
    }

    @Test
    void simultaneousLoadsCannotOverfillABox() throws Exception {
        create("RACE-1", 500, 80);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<CompletableFuture<Integer>> requests = IntStream.range(0, 10)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        return load("RACE-1", 100).andReturn().getResponse().getStatus();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }, pool))
                .toList();
        List<Integer> statuses = requests.stream().map(CompletableFuture::join).toList();
        pool.shutdown();

        // Five 100g loads fill the box; the rest are refused
        assertThat(statuses).filteredOn(code -> code == 200).hasSize(5);
        mvc.perform(get("/api/boxes/RACE-1"))
                .andExpect(jsonPath("$.loadedWeight").value(500))
                .andExpect(jsonPath("$.state").value("LOADED"));
    }
}
