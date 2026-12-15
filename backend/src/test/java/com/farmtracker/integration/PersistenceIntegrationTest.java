package com.farmtracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.farmtracker.model.Crop;
import com.farmtracker.model.Harvest;
import com.farmtracker.model.User;
import com.farmtracker.model.YieldUnit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Repository → PostgreSQL integration: what actually lands in the tables. */
class PersistenceIntegrationTest extends ApiTestSupport {
    @Autowired DataSource dataSource;

    JdbcTemplate jdbc() {
        return new JdbcTemplate(dataSource);
    }

    @Test
    @DisplayName("IT-DB connects to the isolated farm_tracker_test PostgreSQL database")
    void usesIsolatedPostgresDatabase() {
        assertThat(jdbc().queryForObject("select current_database()", String.class))
                .isEqualTo("farm_tracker_test");
        assertThat(jdbc().queryForObject("select version()", String.class)).startsWith("PostgreSQL");
    }

    @Test
    @DisplayName("IT-DB registration stores a BCrypt hash, never the plaintext password")
    void passwordColumnHoldsHashOnly() {
        registerAndGetToken("tester-a");

        String stored = jdbc().queryForObject(
                "select password_hash from app_user where username = 'tester-a'", String.class);
        Integer plaintextRows = jdbc().queryForObject(
                "select count(*) from app_user where password_hash = ?", Integer.class, PASSWORD);

        assertThat(stored).matches("^\\$2[aby]\\$10\\$.{53}$");
        assertThat(plaintextRows).isZero();
    }

    @Test
    @DisplayName("IT-DB records survive a fresh read through a new request and the database")
    void dataPersistsAcrossRequests() {
        String token = registerAndGetToken("tester-a");
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");

        String relogin = post("/api/auth/login", Map.of("identifier", "tester-a", "password", PASSWORD), null)
                .json().get("token").asText();

        assertThat(get("/api/crops", relogin).json().get(0).get("id").asLong()).isEqualTo(cropId);
        assertThat(jdbc().queryForObject("select field_id from crop where id = ?", Long.class, cropId))
                .isEqualTo(fieldId);
        assertThat(jdbc().queryForObject("select size_hectares from farm_field where id = ?",
                BigDecimal.class, fieldId)).isEqualByComparingTo("2.50");
    }

    @Test
    @DisplayName("IT-DB crops/livestock link to the right field; expenses/harvests link to the right crop")
    void foreignKeysPointAtTheRightParents() {
        String token = registerAndGetToken("tester-a");
        long north = createField(token, "North Field", "2.50");
        long greenhouse = createField(token, "Greenhouse 1", "0.50");
        long maize = createCrop(token, north, "Maize", "2026-03-01", "2026-07-01");
        long beans = createCrop(token, greenhouse, "Beans", "2026-03-01", "2026-07-01");
        long expense = addExpense(token, beans, "SEEDS", "10.00");
        long harvest = post("/api/crops/" + maize + "/harvest",
                Map.of("harvestDate", "2026-07-02", "yieldQuantity", "125.50", "unit", "KG"), token)
                .json().get("id").asLong();
        long animal = post("/api/livestock", Map.of("type", "Goat", "count", 2, "fieldId", greenhouse), token)
                .json().get("id").asLong();

        assertThat(jdbc().queryForObject("select field_id from crop where id = ?", Long.class, beans))
                .isEqualTo(greenhouse);
        assertThat(jdbc().queryForObject("select field_id from livestock where id = ?", Long.class, animal))
                .isEqualTo(greenhouse);
        assertThat(jdbc().queryForObject("select crop_id from expense where id = ?", Long.class, expense))
                .isEqualTo(beans);
        assertThat(jdbc().queryForObject("select crop_id from harvest where id = ?", Long.class, harvest))
                .isEqualTo(maize);
        Long ownerId = jdbc().queryForObject("select id from app_user where username = 'tester-a'", Long.class);
        assertThat(jdbc().queryForList("select owner_id from farm_field", Long.class)).containsOnly(ownerId);
    }

    @Test
    @DisplayName("IT-DB the harvest table enforces one harvest per crop even if the service check is bypassed")
    void databaseEnforcesOneHarvestPerCrop() {
        String token = registerAndGetToken("tester-a");
        long fieldId = createField(token, "North Field", "2.50");
        long cropId = createCrop(token, fieldId, "Maize", "2026-03-01", "2026-07-01");
        Crop crop = crops.findById(cropId).orElseThrow();
        harvests.saveAndFlush(harvest(crop));

        assertThatThrownBy(() -> harvests.saveAndFlush(harvest(crop)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(harvests.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("IT-DB username and email are unique at the database level")
    void databaseEnforcesUniqueAccounts() {
        registerAndGetToken("tester-a");
        var duplicate = new User();
        duplicate.setUsername("tester-a");
        duplicate.setEmail("other@example.com");
        duplicate.setPasswordHash("x");

        assertThatThrownBy(() -> users.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("IT-DB deleting a field also removes its livestock")
    void fieldDeleteRemovesLivestock() {
        String token = registerAndGetToken("tester-a");
        long fieldId = createField(token, "North Field", "2.50");
        post("/api/livestock", Map.of("type", "Goat", "count", 2, "fieldId", fieldId), token);

        assertThat(delete("/api/fields/" + fieldId, token).status()).isEqualTo(200);
        assertThat(livestock.count()).isZero();
        assertThat(fields.count()).isZero();
    }

    private static Harvest harvest(Crop crop) {
        var harvest = new Harvest();
        harvest.setCrop(crop);
        harvest.setHarvestDate(LocalDate.of(2026, 7, 2));
        harvest.setYieldQuantity(new BigDecimal("1"));
        harvest.setUnit(YieldUnit.KG);
        return harvest;
    }
}
