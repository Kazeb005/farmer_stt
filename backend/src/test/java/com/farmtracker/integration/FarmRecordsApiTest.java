package com.farmtracker.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.farmtracker.model.CropStatus;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FarmRecordsApiTest extends ApiTestSupport {
    String token;

    @BeforeEach
    void signIn() {
        token = registerAndGetToken("tester-a");
    }

    // ---------------------------------------------------------------- fields

    @ParameterizedTest(name = "TC-FIELD-001 field with size {0} is saved and listed once")
    @ValueSource(strings = {"0.01", "2.50"})
    void fieldIsCreatedAndListed(String size) {
        long id = createField(token, "North Field", size);

        JsonNode list = get("/api/fields", token).json();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("id").asLong()).isEqualTo(id);
        assertThat(list.get(0).get("name").asText()).isEqualTo("North Field");
        assertThat(list.get(0).get("location").asText()).isEqualTo("North");
        assertThat(list.get(0).get("soilType").asText()).isEqualTo("Loam");
        assertThat(new BigDecimal(list.get(0).get("sizeHectares").asText())).isEqualByComparingTo(size);
        assertThat(list.get(0).has("owner")).isFalse();
    }

    @ParameterizedTest(name = "TC-FIELD-002 field [{0}] is rejected")
    @CsvSource(delimiter = '|', value = {
            "empty name     | ''          | 2.50",
            "blank name     | '   '       | 2.50",
            "zero size      | Greenhouse 1 | 0",
            "negative size  | Greenhouse 1 | -1"})
    void invalidFieldIsRejected(String label, String name, String size) {
        Response response = post("/api/fields", Map.of("name", name, "sizeHectares", size), token);

        assertThat(response.status()).isEqualTo(400);
        assertThat(fields.count()).isZero();
        assertNoInternalDetails(response);
    }

    @Test
    @DisplayName("TC-FIELD-002 missing size is rejected")
    void missingFieldSizeIsRejected() {
        assertThat(post("/api/fields", Map.of("name", "North Field"), token).status()).isEqualTo(400);
        assertThat(fields.count()).isZero();
    }

    @Test
    @DisplayName("TC-FIELD-002 boundary: size below the 0.01 storage precision is not silently stored as 0")
    void subPrecisionSizeIsNotStoredAsZero() {
        Response response = post("/api/fields", Map.of("name", "Tiny", "sizeHectares", "0.001"), token);

        if (response.status() == 200) {
            var stored = fields.findById(response.json().get("id").asLong()).orElseThrow();
            assertThat(stored.getSizeHectares()).as("stored size").isGreaterThan(BigDecimal.ZERO);
        } else {
            assertThat(response.status()).isEqualTo(400);
        }
    }

    @Test
    @DisplayName("TC-FIELD-002 error guessing: over-long field name is rejected with 400, not a server error")
    void overLongFieldNameIsRejected() {
        Response response = post("/api/fields", Map.of("name", "N".repeat(300), "sizeHectares", "1"), token);

        assertThat(response.status()).isEqualTo(400);
        assertNoInternalDetails(response);
    }

    @Test
    @DisplayName("TC-FIELD-003 every editable field value is updated and persisted")
    void fieldIsUpdated() {
        long id = createField(token, "North Field", "2.50");

        Response response = put("/api/fields/" + id, Map.of("name", "Greenhouse 1", "location", "East",
                "sizeHectares", "0.75", "soilType", "Clay"), token);

        assertThat(response.status()).isEqualTo(200);
        var reloaded = fields.findById(id).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("Greenhouse 1");
        assertThat(reloaded.getLocation()).isEqualTo("East");
        assertThat(reloaded.getSizeHectares()).isEqualByComparingTo("0.75");
        assertThat(reloaded.getSoilType()).isEqualTo("Clay");
    }

    @Test
    @DisplayName("TC-FIELD-003 update with invalid size is rejected and original values remain")
    void invalidFieldUpdateIsRejected() {
        long id = createField(token, "North Field", "2.50");

        assertThat(put("/api/fields/" + id, Map.of("name", "X", "sizeHectares", "0"), token).status())
                .isEqualTo(400);
        assertThat(fields.findById(id).orElseThrow().getName()).isEqualTo("North Field");
    }

    @Test
    @DisplayName("TC-FIELD-004 field without crops or livestock is deleted")
    void emptyFieldIsDeleted() {
        long id = createField(token, "North Field", "2.50");

        assertThat(delete("/api/fields/" + id, token).status()).isEqualTo(200);
        assertThat(get("/api/fields", token).json()).isEmpty();
        assertThat(fields.existsById(id)).isFalse();
    }

    @Test
    @DisplayName("TC-FIELD-005 field containing crops is not deleted and a clear message is returned")
    void fieldWithCropsIsNotDeleted() {
        long fieldId = createField(token, "North Field", "2.50");
        createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        Response response = delete("/api/fields/" + fieldId, token);

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body()).contains("Remove its crops");
        assertThat(fields.existsById(fieldId)).isTrue();
    }

    @Test
    @DisplayName("TC-FIELD invalid record id returns 404 and a non-numeric id returns 400")
    void invalidFieldIds() {
        assertThat(put("/api/fields/999999", Map.of("name", "X", "sizeHectares", "1"), token).status())
                .isEqualTo(404);
        assertThat(delete("/api/fields/999999", token).status()).isEqualTo(404);
        Response nonNumeric = delete("/api/fields/abc", token);
        assertThat(nonNumeric.status()).isEqualTo(400);
        assertNoInternalDetails(nonNumeric);
    }

    // ----------------------------------------------------------------- crops

    @Test
    @DisplayName("TC-CROP-001 crop is saved under the selected field with default PLANTED status")
    void cropIsCreatedUnderField() {
        long fieldId = createField(token, "North Field", "2.50");
        long otherField = createField(token, "Greenhouse 1", "0.50");
        var body = new HashMap<String, Object>(Map.of("name", "Maize", "type", "Hybrid",
                "plantingDate", "2026-03-01", "expectedHarvestDate", "2026-07-01"));

        Response response = post("/api/fields/" + fieldId + "/crops", body, token);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.json().get("fieldId").asLong()).isEqualTo(fieldId);
        assertThat(response.json().get("status").asText()).isEqualTo("PLANTED");
        assertThat(response.json().has("field")).isFalse();
        assertThat(get("/api/fields/" + fieldId + "/crops", token).json()).hasSize(1);
        assertThat(get("/api/fields/" + otherField + "/crops", token).json()).isEmpty();
        assertThat(get("/api/crops", token).json()).hasSize(1);
    }

    @Test
    @DisplayName("TC-CROP-001 boundary: equal planting and expected harvest dates are accepted")
    void equalCropDatesAreAccepted() {
        long fieldId = createField(token, "North Field", "2.50");

        createCrop(token, fieldId, "Beans", "2026-05-10", "2026-05-10");
    }

    @Test
    @DisplayName("TC-CROP-002 expected harvest before planting is rejected with a clear message")
    void reversedCropDatesAreRejected() {
        long fieldId = createField(token, "North Field", "2.50");
        var body = Map.of("name", "Maize", "plantingDate", "2026-05-10", "expectedHarvestDate", "2026-05-09");

        Response response = post("/api/fields/" + fieldId + "/crops", body, token);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body()).contains("earlier than the planting date");
        assertThat(crops.count()).isZero();
    }

    @ParameterizedTest(name = "TC-CROP-002 invalid crop input [{0}] is rejected")
    @CsvSource(delimiter = '|', value = {
            "blank name     | {\"name\":\" \"}",
            "unknown status | {\"name\":\"Maize\",\"status\":\"ROTTEN\"}",
            "bad date       | {\"name\":\"Maize\",\"plantingDate\":\"2026-13-40\"}"})
    void invalidCropInputIsRejected(String label, String json) {
        long fieldId = createField(token, "North Field", "2.50");

        Response response = post("/api/fields/" + fieldId + "/crops", json, token);

        assertThat(response.status()).isEqualTo(400);
        assertThat(crops.count()).isZero();
        assertNoInternalDetails(response);
    }

    @Test
    @DisplayName("TC-CROP-002 crop for an unknown field returns 404")
    void cropForUnknownFieldIsRejected() {
        assertThat(post("/api/fields/999999/crops", Map.of("name", "Maize"), token).status()).isEqualTo(404);
    }

    @Test
    @DisplayName("TC-CROP-003 crop details and status are updated")
    void cropIsUpdated() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        Response response = put("/api/crops/" + cropId, Map.of("name", "Sweet Maize", "type", "Open",
                "plantingDate", "2026-03-05", "expectedHarvestDate", "2026-08-01", "status", "GROWING"), token);

        assertThat(response.status()).isEqualTo(200);
        var reloaded = crops.findById(cropId).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("Sweet Maize");
        assertThat(reloaded.getType()).isEqualTo("Open");
        assertThat(reloaded.getPlantingDate()).hasToString("2026-03-05");
        assertThat(reloaded.getExpectedHarvestDate()).hasToString("2026-08-01");
        assertThat(reloaded.getStatus()).isEqualTo(CropStatus.GROWING);
    }

    @Test
    @DisplayName("TC-CROP-003 update with reversed dates is rejected and stored crop is unchanged")
    void reversedDatesOnUpdateAreRejected() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        assertThat(put("/api/crops/" + cropId, Map.of("name", "Maize", "plantingDate", "2026-07-01",
                "expectedHarvestDate", "2026-03-01"), token).status()).isEqualTo(400);
        assertThat(crops.findById(cropId).orElseThrow().getPlantingDate()).hasToString("2026-03-01");
    }

    @Test
    @DisplayName("TC-CROP-003 editing a harvested crop back to PLANTED keeps it HARVESTED on the dashboard")
    void harvestedCropCannotRevertStatus() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");
        post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "125.50", "unit", "KG"), token);

        Response response = put("/api/crops/" + cropId, Map.of("name", "Maize", "plantingDate", "2026-03-01",
                "status", "PLANTED"), token);

        assertThat(response.status()).isEqualTo(200);
        JsonNode dashboard = get("/api/dashboard", token).json();
        assertThat(dashboard.get("harvestedCropCount").asLong()).isEqualTo(1);
        assertThat(dashboard.get("activeCropCount").asLong()).isZero();
    }

    @Test
    @DisplayName("TC-CROP-003 planting date cannot be moved after the recorded harvest date")
    void plantingDateCannotPassHarvest() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");
        post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "125.50", "unit", "KG"), token);

        Response response = put("/api/crops/" + cropId, Map.of("name", "Maize", "plantingDate", "2026-07-03",
                "status", "HARVESTED"), token);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body()).contains("recorded harvest date");
        assertThat(crops.findById(cropId).orElseThrow().getPlantingDate()).hasToString("2026-03-01");
    }

    @Test
    @DisplayName("TC-CROP-004 deleting a crop removes its harvest and expenses")
    void cropDeleteCascades() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");
        addExpense(token, cropId, "SEEDS", "10.00");
        post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "125.50", "unit", "KG"), token);

        assertThat(delete("/api/crops/" + cropId, token).status()).isEqualTo(200);

        assertThat(crops.existsById(cropId)).isFalse();
        assertThat(harvests.count()).isZero();
        assertThat(expenses.count()).isZero();
        assertThat(get("/api/crops", token).json()).isEmpty();
        assertThat(get("/api/dashboard", token).json().get("totalExpenses").decimalValue())
                .isEqualByComparingTo("0");
        assertThat(get("/api/crops/" + cropId + "/expenses", token).status()).isEqualTo(404);
    }

    // -------------------------------------------------------------- harvests

    @ParameterizedTest(name = "TC-HRV-001 harvest of {0} {1} is saved and crop becomes HARVESTED")
    @CsvSource({"125.50, KG", "0.01, TONS", "40, BAGS"})
    void harvestIsRecorded(String quantity, String unit) {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        Response response = post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", quantity, "unit", unit), token);

        assertThat(response.status()).isEqualTo(200);
        JsonNode harvest = get("/api/crops/" + cropId + "/harvest", token).json();
        assertThat(new BigDecimal(harvest.get("yieldQuantity").asText())).isEqualByComparingTo(quantity);
        assertThat(harvest.get("unit").asText()).isEqualTo(unit);
        assertThat(harvest.get("harvestDate").asText()).isEqualTo("2026-07-02");
        assertThat(crops.findById(cropId).orElseThrow().getStatus()).isEqualTo(CropStatus.HARVESTED);
    }

    @Test
    @DisplayName("TC-HRV-001 boundary: harvest on the planting date is accepted")
    void harvestOnPlantingDateIsAccepted() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        assertThat(post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-03-01", "yieldQuantity", "1", "unit", "KG"), token).status())
                .isEqualTo(200);
    }

    @Test
    @DisplayName("TC-HRV-002 harvest dated before planting is rejected")
    void harvestBeforePlantingIsRejected() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        Response response = post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-02-28", "yieldQuantity", "10", "unit", "KG"), token);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body()).contains("earlier than the planting date");
        assertThat(harvests.count()).isZero();
        assertThat(crops.findById(cropId).orElseThrow().getStatus()).isEqualTo(CropStatus.PLANTED);
    }

    @ParameterizedTest(name = "TC-HRV-003 harvest yield {0} is rejected")
    @ValueSource(strings = {"0", "-10"})
    void nonPositiveYieldIsRejected(String quantity) {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        Response response = post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", quantity, "unit", "KG"), token);

        assertThat(response.status()).isEqualTo(400);
        assertThat(harvests.count()).isZero();
    }

    @Test
    @DisplayName("TC-HRV-003 unknown yield unit is rejected")
    void unknownYieldUnitIsRejected() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        assertThat(post("/api/crops/" + cropId + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "5", "unit", "LITRES"), token).status())
                .isEqualTo(400);
        assertThat(harvests.count()).isZero();
    }

    @Test
    @DisplayName("TC-HRV-004 a second harvest for the same crop is rejected")
    void secondHarvestIsRejected() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");
        var harvest = Map.of("harvestDate", "2026-07-02", "yieldQuantity", "125.50", "unit", "KG");
        assertThat(post("/api/crops/" + cropId + "/harvest", harvest, token).status()).isEqualTo(200);

        Response second = post("/api/crops/" + cropId + "/harvest", harvest, token);

        assertThat(second.status()).isEqualTo(409);
        assertThat(second.body()).contains("already recorded");
        assertThat(harvests.count()).isEqualTo(1);
    }

    // -------------------------------------------------------------- expenses

    @Test
    @DisplayName("TC-EXP-001 expense of every supported category is saved and totalled")
    void expensesOfEachCategoryAreSaved() {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        addExpense(token, cropId, "SEEDS", "10.00");
        addExpense(token, cropId, "FERTILIZER", "125.75");
        addExpense(token, cropId, "LABOR", "0.01");
        addExpense(token, cropId, "EQUIPMENT", "64.24");

        JsonNode ledger = get("/api/crops/" + cropId + "/expenses", token).json();
        assertThat(ledger.get("items")).hasSize(4);
        assertThat(ledger.get("items").findValuesAsText("category"))
                .containsExactlyInAnyOrder("SEEDS", "FERTILIZER", "LABOR", "EQUIPMENT");
        assertThat(ledger.get("total").decimalValue()).isEqualByComparingTo("200.00");
    }

    @ParameterizedTest(name = "TC-EXP-002 expense [{0}] is rejected")
    @CsvSource(delimiter = '|', value = {
            "zero amount      | {\"category\":\"SEEDS\",\"amount\":0,\"expenseDate\":\"2026-04-01\"}",
            "negative amount  | {\"category\":\"SEEDS\",\"amount\":-5,\"expenseDate\":\"2026-04-01\"}",
            "missing amount   | {\"category\":\"SEEDS\",\"expenseDate\":\"2026-04-01\"}",
            "missing date     | {\"category\":\"SEEDS\",\"amount\":10}",
            "unknown category | {\"category\":\"FUEL\",\"amount\":10,\"expenseDate\":\"2026-04-01\"}"})
    void invalidExpenseIsRejected(String label, String json) {
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        Response response = post("/api/crops/" + cropId + "/expenses", json, token);

        assertThat(response.status()).isEqualTo(400);
        assertThat(expenses.count()).isZero();
        assertNoInternalDetails(response);
    }

    @Test
    @DisplayName("TC-EXP-003 ledger, crop summary, and dashboard totals agree with stored amounts")
    void expenseTotalsAgree() {
        long fieldId = createField(token, "North Field", "2.50");
        long maize = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");
        long beans = createCrop(token, fieldId, "Beans", "2026-03-01", "2026-07-01");
        addExpense(token, maize, "SEEDS", "10.00");
        addExpense(token, maize, "LABOR", "125.75");
        addExpense(token, beans, "FERTILIZER", "64.25");

        BigDecimal maizeLedger = get("/api/crops/" + maize + "/expenses", token).json().get("total").decimalValue();
        JsonNode dashboard = get("/api/dashboard", token).json();

        assertThat(maizeLedger).isEqualByComparingTo("135.75");
        assertThat(dashboard.get("totalExpenses").decimalValue()).isEqualByComparingTo("200.00");
        for (JsonNode crop : dashboard.get("crops")) {
            String expected = crop.get("cropId").asLong() == maize ? "135.75" : "64.25";
            assertThat(crop.get("totalExpenses").decimalValue()).isEqualByComparingTo(expected);
        }
    }

    // ------------------------------------------------------------- livestock

    @ParameterizedTest(name = "TC-LIV-001 livestock with count {0} is saved under the field")
    @ValueSource(ints = {0, 1, 25})
    void livestockIsCreated(int count) {
        long fieldId = createField(token, "North Field", "2.50");
        var body = new HashMap<String, Object>(Map.of("type", "Goat", "count", count,
                "healthStatus", "Healthy", "acquisitionDate", "2026-01-15", "fieldId", fieldId));

        Response response = post("/api/livestock", body, token);

        assertThat(response.status()).isEqualTo(200);
        JsonNode list = get("/api/livestock", token).json();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("fieldId").asLong()).isEqualTo(fieldId);
        assertThat(list.get(0).get("count").asInt()).isEqualTo(count);
        assertThat(list.get(0).get("healthStatus").asText()).isEqualTo("Healthy");
        assertThat(list.get(0).has("field")).isFalse();
    }

    @ParameterizedTest(name = "TC-LIV-002 livestock [{0}] is rejected")
    @CsvSource(delimiter = '|', value = {
            "empty type      | {\"type\":\"\",\"count\":1,\"fieldId\":FIELD}",
            "negative count  | {\"type\":\"Goat\",\"count\":-1,\"fieldId\":FIELD}",
            "missing field   | {\"type\":\"Goat\",\"count\":1}",
            "unknown field   | {\"type\":\"Goat\",\"count\":1,\"fieldId\":999999}"})
    void invalidLivestockIsRejected(String label, String json) {
        long fieldId = createField(token, "North Field", "2.50");

        Response response = post("/api/livestock", json.replace("FIELD", String.valueOf(fieldId)), token);

        assertThat(response.status()).isIn(400, 404);
        assertThat(livestock.count()).isZero();
        assertNoInternalDetails(response);
    }

    @Test
    @DisplayName("TC-LIV-003 livestock count, field, type, and health status are updated")
    void livestockIsUpdated() {
        long north = createField(token, "North Field", "2.50");
        long greenhouse = createField(token, "Greenhouse 1", "0.50");
        long id = post("/api/livestock", Map.of("type", "Goat", "count", 3, "fieldId", north), token)
                .json().get("id").asLong();

        Response response = put("/api/livestock/" + id, Map.of("type", "Sheep", "count", 25,
                "healthStatus", "Under treatment", "fieldId", greenhouse), token);

        assertThat(response.status()).isEqualTo(200);
        var reloaded = livestock.findById(id).orElseThrow();
        assertThat(reloaded.getType()).isEqualTo("Sheep");
        assertThat(reloaded.getCount()).isEqualTo(25);
        assertThat(reloaded.getHealthStatus()).isEqualTo("Under treatment");
        assertThat(get("/api/livestock", token).json().get(0).get("fieldId").asLong()).isEqualTo(greenhouse);
    }

    @Test
    @DisplayName("TC-LIV-004 livestock record is deleted")
    void livestockIsDeleted() {
        long fieldId = createField(token, "North Field", "2.50");
        long id = post("/api/livestock", Map.of("type", "Goat", "count", 3, "fieldId", fieldId), token)
                .json().get("id").asLong();

        assertThat(delete("/api/livestock/" + id, token).status()).isEqualTo(200);
        assertThat(get("/api/livestock", token).json()).isEmpty();
        assertThat(delete("/api/livestock/" + id, token).status()).isEqualTo(404);
    }

    // ------------------------------------------------------------- dashboard

    @Test
    @DisplayName("TC-DASH-001 new account dashboard reports the empty state")
    void emptyDashboard() {
        JsonNode dashboard = get("/api/dashboard", token).json();

        assertThat(dashboard.get("noData").asBoolean()).isTrue();
        assertThat(dashboard.get("fieldCount").asLong()).isZero();
        assertThat(dashboard.get("activeCropCount").asLong()).isZero();
        assertThat(dashboard.get("harvestedCropCount").asLong()).isZero();
        assertThat(dashboard.get("totalExpenses").decimalValue()).isEqualByComparingTo("0");
        assertThat(dashboard.get("crops")).isEmpty();
    }

    @Test
    @DisplayName("TC-DASH-002 dashboard counts and totals match known test data")
    void dashboardTotalsMatchData() {
        long north = createField(token, "North Field", "2.50");
        createField(token, "Greenhouse 1", "0.01");
        long maize = createCrop(token, north, "Maize", "2026-03-01", "2026-07-01");
        long beans = createCrop(token, north, "Beans", "2026-03-01", "2026-07-01");
        long peas = createCrop(token, north, "Peas", "2026-03-01", "2026-07-01");
        put("/api/crops/" + beans, Map.of("name", "Beans", "status", "GROWING"), token);
        post("/api/crops/" + maize + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "125.50", "unit", "KG"), token);
        addExpense(token, maize, "SEEDS", "10.00");
        addExpense(token, peas, "EQUIPMENT", "125.75");

        JsonNode dashboard = get("/api/dashboard", token).json();

        assertThat(dashboard.get("noData").asBoolean()).isFalse();
        assertThat(dashboard.get("fieldCount").asLong()).isEqualTo(2);
        assertThat(dashboard.get("activeCropCount").asLong()).isEqualTo(2);
        assertThat(dashboard.get("harvestedCropCount").asLong()).isEqualTo(1);
        assertThat(dashboard.get("totalExpenses").decimalValue()).isEqualByComparingTo("135.75");
        assertThat(dashboard.get("crops")).hasSize(3);
        for (JsonNode crop : dashboard.get("crops")) {
            if (crop.get("cropId").asLong() == maize) {
                assertThat(crop.get("totalYield").decimalValue()).isEqualByComparingTo("125.50");
                assertThat(crop.get("yieldUnit").asText()).isEqualTo("KG");
                assertThat(crop.get("status").asText()).isEqualTo("HARVESTED");
                assertThat(crop.get("fieldName").asText()).isEqualTo("North Field");
            } else {
                assertThat(crop.get("totalYield").isNull()).isTrue();
            }
        }
    }

    @Test
    @DisplayName("TC-DASH-001 account with a field but no crops is no longer empty")
    void dashboardWithFieldOnly() {
        createField(token, "North Field", "2.50");

        JsonNode dashboard = get("/api/dashboard", token).json();

        assertThat(dashboard.get("noData").asBoolean()).isFalse();
        assertThat(dashboard.get("fieldCount").asLong()).isEqualTo(1);
    }
}
