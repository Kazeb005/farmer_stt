package com.farmtracker.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DataIsolationApiTest extends ApiTestSupport {
    String tokenA;
    String tokenB;
    long fieldA;
    long cropA;
    long livestockA;

    @BeforeEach
    void seedTwoAccounts() {
        tokenA = registerAndGetToken("tester-a");
        tokenB = registerAndGetToken("tester-b");
        fieldA = createField(tokenA, "North Field", "2.50");
        cropA = createCrop(tokenA, fieldA, "Maize", "2026-03-01", "2026-07-01");
        addExpense(tokenA, cropA, "SEEDS", "125.75");
        post("/api/crops/" + cropA + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "125.50", "unit", "KG"), tokenA);
        livestockA = post("/api/livestock", Map.of("type", "Goat", "count", 5, "fieldId", fieldA), tokenA)
                .json().get("id").asLong();
    }

    @Test
    @DisplayName("TC-ISO-001 Account B sees none of Account A's records in any list or summary")
    void accountBSeesOnlyItsOwnData() {
        createField(tokenB, "Greenhouse 1", "0.50");

        JsonNode fieldsB = get("/api/fields", tokenB).json();
        assertThat(fieldsB).hasSize(1);
        assertThat(fieldsB.get(0).get("name").asText()).isEqualTo("Greenhouse 1");
        assertThat(get("/api/crops", tokenB).json()).isEmpty();
        assertThat(get("/api/livestock", tokenB).json()).isEmpty();
        JsonNode dashboardB = get("/api/dashboard", tokenB).json();
        assertThat(dashboardB.get("fieldCount").asLong()).isEqualTo(1);
        assertThat(dashboardB.get("crops")).isEmpty();
        assertThat(dashboardB.get("totalExpenses").decimalValue()).isEqualByComparingTo("0");
        assertThat(get("/api/dashboard", tokenA).json().get("totalExpenses").decimalValue())
                .isEqualByComparingTo("125.75");
    }

    @Test
    @DisplayName("TC-ISO-001 Account B cannot read Account A's records by ID")
    void accountBCannotReadAccountARecords() {
        assertThat(get("/api/fields/" + fieldA + "/crops", tokenB).status()).isEqualTo(404);
        assertThat(get("/api/crops/" + cropA + "/expenses", tokenB).status()).isEqualTo(404);
        assertThat(get("/api/crops/" + cropA + "/harvest", tokenB).status()).isEqualTo(404);
    }

    @Test
    @DisplayName("TC-ISO-002 Account B update/delete/add on Account A IDs returns 404 and A's data is unchanged")
    void crossAccountChangesAreRejected() {
        long fieldB = createField(tokenB, "Greenhouse 1", "0.50");

        assertThat(put("/api/fields/" + fieldA, Map.of("name", "Hijacked", "sizeHectares", "9"), tokenB)
                .status()).isEqualTo(404);
        assertThat(delete("/api/fields/" + fieldA, tokenB).status()).isEqualTo(404);
        assertThat(post("/api/fields/" + fieldA + "/crops", Map.of("name", "Weeds"), tokenB).status())
                .isEqualTo(404);
        assertThat(put("/api/crops/" + cropA, Map.of("name", "Hijacked"), tokenB).status()).isEqualTo(404);
        assertThat(delete("/api/crops/" + cropA, tokenB).status()).isEqualTo(404);
        assertThat(post("/api/crops/" + cropA + "/expenses",
                Map.of("category", "LABOR", "amount", "1", "expenseDate", "2026-04-01"), tokenB).status())
                .isEqualTo(404);
        assertThat(post("/api/crops/" + cropA + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "1", "unit", "KG"), tokenB).status())
                .isEqualTo(404);
        assertThat(put("/api/livestock/" + livestockA, Map.of("type", "Hijacked", "count", 1,
                "fieldId", fieldB), tokenB).status()).isEqualTo(404);
        assertThat(delete("/api/livestock/" + livestockA, tokenB).status()).isEqualTo(404);
        // B must not be able to attach its own livestock to A's field either.
        assertThat(post("/api/livestock", Map.of("type", "Cow", "count", 1, "fieldId", fieldA), tokenB)
                .status()).isEqualTo(404);

        assertThat(fields.findById(fieldA).orElseThrow().getName()).isEqualTo("North Field");
        assertThat(crops.findById(cropA).orElseThrow().getName()).isEqualTo("Maize");
        assertThat(livestock.findById(livestockA).orElseThrow().getType()).isEqualTo("Goat");
        assertThat(expenses.count()).isEqualTo(1);
        assertThat(harvests.count()).isEqualTo(1);
        assertThat(get("/api/livestock", tokenA).json()).hasSize(1);
    }

    @Test
    @DisplayName("TC-ISO-002 Account A cannot move its livestock onto Account B's field")
    void livestockCannotBeMovedToAnotherAccountsField() {
        long fieldB = createField(tokenB, "Greenhouse 1", "0.50");

        assertThat(put("/api/livestock/" + livestockA, Map.of("type", "Goat", "count", 5,
                "fieldId", fieldB), tokenA).status()).isEqualTo(404);
        assertThat(get("/api/livestock", tokenA).json().get(0).get("fieldId").asLong()).isEqualTo(fieldA);
    }
}
