package com.farmtracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.farmtracker.dto.AuthDtos.RegisterRequest;
import com.farmtracker.dto.FarmDtos.CropRequest;
import com.farmtracker.dto.FarmDtos.ExpenseRequest;
import com.farmtracker.dto.FarmDtos.FieldRequest;
import com.farmtracker.dto.FarmDtos.HarvestRequest;
import com.farmtracker.dto.FarmDtos.LivestockRequest;
import com.farmtracker.model.ExpenseCategory;
import com.farmtracker.model.YieldUnit;
import com.farmtracker.repository.CropRepository;
import com.farmtracker.repository.ExpenseRepository;
import com.farmtracker.repository.FarmFieldRepository;
import com.farmtracker.repository.HarvestRepository;
import com.farmtracker.repository.LivestockRepository;
import com.farmtracker.repository.UserRepository;
import com.farmtracker.service.AuthService;
import com.farmtracker.service.FarmDataService;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * Integration tests: real Spring context, real repositories and the PostgreSQL test database
 * (farm_tracker_test). Stop the normal backend before running, because the schema is recreated.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FarmTrackerIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired AuthService authService;
    @Autowired FarmDataService service;
    @Autowired UserRepository users;
    @Autowired FarmFieldRepository fields;
    @Autowired CropRepository crops;
    @Autowired HarvestRepository harvests;
    @Autowired ExpenseRepository expenses;
    @Autowired LivestockRepository livestock;

    private String tokenA;

    @BeforeEach
    void cleanDatabase() {
        expenses.deleteAll();
        harvests.deleteAll();
        livestock.deleteAll();
        crops.deleteAll();
        fields.deleteAll();
        users.deleteAll();
        tokenA = authService.register(new RegisterRequest("tester-a", "tester-a@test.com", "password123")).token();
        authService.register(new RegisterRequest("tester-b", "tester-b@test.com", "password123"));
    }

    private Long addField(String user, String name) {
        return service.createField(new FieldRequest(name, "Hill side", new BigDecimal("2.50"), "Loam"), user).getId();
    }

    private Long addCrop(Long fieldId) {
        return service.createCrop(fieldId, new CropRequest("Maize", "Cereal",
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 7, 1), null), "tester-a").getId();
    }

    // IT-AUTH-01 AuthService -> UserRepository -> PostgreSQL: password stored as BCrypt hash
    @Test
    void registrationStoresHashedPassword() {
        var user = users.findByUsername("tester-a").orElseThrow();
        assertThat(user.getPasswordHash()).startsWith("$2a$").doesNotContain("password123");
    }

    // IT-DATA-01 crop and livestock are stored with the correct field; expense and harvest with the correct crop
    @Test
    void recordsAreLinkedToTheirParents() {
        Long fieldId = addField("tester-a", "North Field");
        Long cropId = addCrop(fieldId);
        service.recordHarvest(cropId, new HarvestRequest(LocalDate.of(2026, 7, 2),
                new BigDecimal("125.50"), YieldUnit.KG), "tester-a");
        service.addExpense(cropId, new ExpenseRequest(ExpenseCategory.SEEDS,
                new BigDecimal("10.00"), LocalDate.of(2026, 3, 1)), "tester-a");
        Long animalId = service.createLivestock(new LivestockRequest("Goats", 25, "Healthy",
                LocalDate.of(2026, 1, 10), fieldId), "tester-a").getId();

        assertThat(crops.findById(cropId).orElseThrow().getFieldId()).isEqualTo(fieldId);
        assertThat(livestock.findById(animalId).orElseThrow().getFieldId()).isEqualTo(fieldId);
        assertThat(harvests.findByCropIdAndCropFieldOwnerUsername(cropId, "tester-a")).isPresent();
        assertThat(expenses.totalForCrop(cropId, "tester-a")).isEqualByComparingTo("10.00");
    }

    // IT-DATA-02 deleting a crop removes its harvest and expenses from the database
    @Test
    void deletingCropRemovesHarvestAndExpenses() {
        Long cropId = addCrop(addField("tester-a", "North Field"));
        service.recordHarvest(cropId, new HarvestRequest(LocalDate.of(2026, 7, 2),
                new BigDecimal("10"), YieldUnit.BAGS), "tester-a");
        service.addExpense(cropId, new ExpenseRequest(ExpenseCategory.LABOR,
                new BigDecimal("50.00"), LocalDate.of(2026, 4, 1)), "tester-a");

        service.deleteCrop(cropId, "tester-a");

        assertThat(crops.count()).isZero();
        assertThat(harvests.count()).isZero();
        assertThat(expenses.count()).isZero();
    }

    // IT-DATA-03 field with crops is kept in the database when delete is attempted
    @Test
    void fieldWithCropsIsNotDeleted() {
        Long fieldId = addField("tester-a", "North Field");
        addCrop(fieldId);

        try {
            service.deleteField(fieldId, "tester-a");
        } catch (ResponseStatusException expected) {
            // 409 expected
        }

        assertThat(fields.findById(fieldId)).isPresent();
    }

    // IT-ISO-01 repository queries only return the records of the signed-in account
    @Test
    void accountsCannotSeeEachOthersRecords() {
        addCrop(addField("tester-a", "North Field"));

        assertThat(service.listFields("tester-b")).isEmpty();
        assertThat(service.listCrops("tester-b")).isEmpty();
        assertThat(service.dashboard("tester-b").noData()).isTrue();
        assertThat(service.listFields("tester-a")).hasSize(1);
    }

    // IT-SEC-01 security filter -> controller: request without token is rejected with 401
    @Test
    void requestWithoutTokenIsRejected() throws Exception {
        mvc.perform(get("/api/fields")).andExpect(status().isUnauthorized());
    }

    // IT-SEC-02 security filter -> controller -> service -> database with a valid token
    @Test
    void requestWithValidTokenReachesDatabase() throws Exception {
        mvc.perform(post("/api/fields").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"North Field\",\"sizeHectares\":2.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("North Field"));
        mvc.perform(get("/api/fields").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("North Field"));
        assertThat(fields.count()).isEqualTo(1);
    }

    // IT-ERR-01 controller validation -> error response: the client receives a readable message
    @Test
    void validationErrorReturnsReadableMessage() throws Exception {
        mvc.perform(post("/api/fields").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"sizeHectares\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        assertThat(fields.count()).isZero();
    }
}
