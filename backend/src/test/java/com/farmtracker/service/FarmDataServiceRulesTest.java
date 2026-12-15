package com.farmtracker.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.farmtracker.dto.FarmDtos.CropRequest;
import com.farmtracker.dto.FarmDtos.Dashboard;
import com.farmtracker.dto.FarmDtos.ExpenseRequest;
import com.farmtracker.dto.FarmDtos.FieldRequest;
import com.farmtracker.dto.FarmDtos.HarvestRequest;
import com.farmtracker.dto.FarmDtos.LivestockRequest;
import com.farmtracker.model.Crop;
import com.farmtracker.model.CropStatus;
import com.farmtracker.model.Expense;
import com.farmtracker.model.ExpenseCategory;
import com.farmtracker.model.FarmField;
import com.farmtracker.model.Harvest;
import com.farmtracker.model.Livestock;
import com.farmtracker.model.User;
import com.farmtracker.model.YieldUnit;
import com.farmtracker.repository.CropRepository;
import com.farmtracker.repository.ExpenseRepository;
import com.farmtracker.repository.FarmFieldRepository;
import com.farmtracker.repository.HarvestRepository;
import com.farmtracker.repository.LivestockRepository;
import com.farmtracker.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * White-box unit tests for FarmDataService. Each test names the decision it exercises so the
 * branch coverage in the JaCoCo report can be traced back to a test case.
 */
class FarmDataServiceRulesTest {
    private static final String USER = "farmer";
    private static final LocalDate PLANTED = LocalDate.of(2026, 5, 10);

    private final FarmFieldRepository fields = mock(FarmFieldRepository.class);
    private final CropRepository crops = mock(CropRepository.class);
    private final HarvestRepository harvests = mock(HarvestRepository.class);
    private final ExpenseRepository expenses = mock(ExpenseRepository.class);
    private final LivestockRepository livestock = mock(LivestockRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private FarmDataService service;
    private FarmField field;

    @BeforeEach
    void setUp() {
        service = new FarmDataService(fields, crops, harvests, expenses, livestock, users);
        field = new FarmField();
        field.setId(1L);
        field.setName("North Field");
        when(fields.findByIdAndOwnerUsername(1L, USER)).thenReturn(Optional.of(field));
        when(fields.findByIdAndOwnerUsername(99L, USER)).thenReturn(Optional.empty());
        when(crops.save(any(Crop.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fields.save(any(FarmField.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(harvests.save(any(Harvest.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(livestock.save(any(Livestock.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(expenses.save(any(Expense.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Crop existingCrop(Long id, LocalDate plantingDate) {
        var crop = new Crop();
        crop.setId(id);
        crop.setName("Maize");
        crop.setPlantingDate(plantingDate);
        crop.setField(field);
        when(crops.findByIdAndFieldOwnerUsername(id, USER)).thenReturn(Optional.of(crop));
        return crop;
    }

    // ------------------------------------------------- applyCrop date decision

    @ParameterizedTest(name = "UT crop dates planting={0} expected={1} -> accepted")
    @CsvSource({"2026-05-10, 2026-05-10", "2026-05-10, 2026-09-01", ", 2026-09-01", "2026-05-10,", ","})
    @DisplayName("UT applyCrop accepts equal, later, or partially missing dates")
    void cropDateRuleAcceptsValidCombinations(LocalDate planting, LocalDate expected) {
        Crop crop = service.createCrop(1L, new CropRequest("  Maize  ", "Hybrid", planting, expected, null), USER);

        assertThat(crop.getName()).isEqualTo("Maize");
        assertThat(crop.getStatus()).isEqualTo(CropStatus.PLANTED);
        assertThat(crop.getField()).isSameAs(field);
    }

    @Test
    @DisplayName("UT applyCrop rejects expected harvest one day before planting (400)")
    void cropDateRuleRejectsReversedDates() {
        var request = new CropRequest("Maize", null, PLANTED, PLANTED.minusDays(1), CropStatus.GROWING);

        assertThatThrownBy(() -> service.createCrop(1L, request, USER))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(crops, never()).save(any());
    }

    @Test
    @DisplayName("UT applyCrop keeps an explicitly supplied status")
    void cropKeepsExplicitStatus() {
        Crop crop = service.createCrop(1L, new CropRequest("Maize", null, null, null, CropStatus.GROWING), USER);

        assertThat(crop.getStatus()).isEqualTo(CropStatus.GROWING);
    }

    @Test
    @DisplayName("UT updateCrop on an unknown or foreign crop returns 404")
    void updateUnknownCrop() {
        when(crops.findByIdAndFieldOwnerUsername(5L, USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateCrop(5L, new CropRequest("x", null, null, null, null), USER))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    @DisplayName("UT updateCrop on a harvested crop with no status supplied keeps HARVESTED")
    void updatingHarvestedCropWithoutStatusKeepsHarvested() {
        Crop crop = existingCrop(7L, PLANTED);
        crop.setStatus(CropStatus.HARVESTED);
        var harvest = new Harvest();
        harvest.setHarvestDate(PLANTED.plusDays(90));
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.of(harvest));

        Crop updated = service.updateCrop(7L, new CropRequest("Maize", "Hybrid", PLANTED, null, null), USER);

        assertThat(updated.getStatus()).isEqualTo(CropStatus.HARVESTED);
    }

    @Test
    @DisplayName("UT updateCrop cannot move planting date after an already recorded harvest")
    void plantingDateCannotPassRecordedHarvest() {
        existingCrop(7L, PLANTED);
        var harvest = new Harvest();
        harvest.setHarvestDate(PLANTED.plusDays(30));
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.of(harvest));

        assertThatThrownBy(() -> service.updateCrop(7L,
                new CropRequest("Maize", null, PLANTED.plusDays(31), null, CropStatus.HARVESTED), USER))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("UT updateCrop without a harvest applies the requested status")
    void updateCropWithoutHarvestUsesRequestedStatus() {
        existingCrop(7L, PLANTED);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.empty());

        Crop updated = service.updateCrop(7L, new CropRequest("Beans", null, PLANTED, null, CropStatus.GROWING), USER);

        assertThat(updated.getName()).isEqualTo("Beans");
        assertThat(updated.getStatus()).isEqualTo(CropStatus.GROWING);
    }

    @Test
    @DisplayName("UT updateCrop with a harvest and no planting date keeps HARVESTED")
    void updateHarvestedCropWithoutPlantingDate() {
        existingCrop(7L, PLANTED);
        var harvest = new Harvest();
        harvest.setHarvestDate(PLANTED);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.of(harvest));

        Crop updated = service.updateCrop(7L, new CropRequest("Maize", null, null, null, CropStatus.PLANTED), USER);

        assertThat(updated.getPlantingDate()).isNull();
        assertThat(updated.getStatus()).isEqualTo(CropStatus.HARVESTED);
    }

    // -------------------------------------------------- recordHarvest decisions

    @Test
    @DisplayName("UT recordHarvest rejects a harvest date before planting (400) and leaves status unchanged")
    void harvestBeforePlantingIsRejected() {
        Crop crop = existingCrop(7L, PLANTED);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordHarvest(7L,
                new HarvestRequest(PLANTED.minusDays(1), BigDecimal.TEN, YieldUnit.KG), USER))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(crop.getStatus()).isEqualTo(CropStatus.PLANTED);
        verify(harvests, never()).save(any());
    }

    @Test
    @DisplayName("UT recordHarvest accepts a harvest on the planting date (boundary)")
    void harvestOnPlantingDateIsAccepted() {
        Crop crop = existingCrop(7L, PLANTED);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.empty());

        Harvest result = service.recordHarvest(7L, new HarvestRequest(PLANTED, new BigDecimal("0.01"),
                YieldUnit.TONS), USER);

        assertThat(result.getCrop()).isSameAs(crop);
        assertThat(crop.getStatus()).isEqualTo(CropStatus.HARVESTED);
    }

    @Test
    @DisplayName("UT recordHarvest skips the date rule when the crop has no planting date")
    void harvestWithoutPlantingDateSkipsDateRule() {
        Crop crop = existingCrop(7L, null);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.empty());

        service.recordHarvest(7L, new HarvestRequest(LocalDate.of(2000, 1, 1), BigDecimal.ONE, YieldUnit.BAGS), USER);

        assertThat(crop.getStatus()).isEqualTo(CropStatus.HARVESTED);
    }

    @Test
    @DisplayName("UT recordHarvest returns 409 when a harvest already exists")
    void secondHarvestReturnsConflict() {
        existingCrop(7L, PLANTED);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.of(new Harvest()));

        assertThatThrownBy(() -> service.recordHarvest(7L,
                new HarvestRequest(PLANTED, BigDecimal.ONE, YieldUnit.KG), USER))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("UT getHarvest returns null when no harvest exists")
    void getHarvestWithoutRecord() {
        existingCrop(7L, PLANTED);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.empty());

        assertThat(service.getHarvest(7L, USER)).isNull();
    }

    // ------------------------------------------------------- field decisions

    @Test
    @DisplayName("UT createField trims the name and assigns the current owner")
    void createFieldTrimsAndAssignsOwner() {
        var owner = new User();
        owner.setUsername(USER);
        when(users.findByUsername(USER)).thenReturn(Optional.of(owner));

        FarmField created = service.createField(new FieldRequest("  North Field ", "East", new BigDecimal("2.50"),
                "Loam"), USER);

        assertThat(created.getName()).isEqualTo("North Field");
        assertThat(created.getOwner()).isSameAs(owner);
        assertThat(created.getSizeHectares()).isEqualByComparingTo("2.50");
    }

    @Test
    @DisplayName("UT updateField applies all values to the owned field")
    void updateOwnedField() {
        FarmField updated = service.updateField(1L, new FieldRequest("Greenhouse 1", "East",
                new BigDecimal("0.75"), "Clay"), USER);

        assertThat(updated.getName()).isEqualTo("Greenhouse 1");
        assertThat(updated.getLocation()).isEqualTo("East");
        assertThat(updated.getSoilType()).isEqualTo("Clay");
    }

    @Test
    @DisplayName("UT list queries are always scoped to the signed-in username")
    void listQueriesAreScopedToOwner() {
        var crop = new Crop();
        when(fields.findAllByOwnerUsernameOrderByIdDesc(USER)).thenReturn(List.of(field));
        when(crops.findAllByFieldOwnerUsernameOrderByIdDesc(USER)).thenReturn(List.of(crop));
        when(crops.findAllByField_IdAndField_Owner_UsernameOrderByIdDesc(1L, USER)).thenReturn(List.of(crop));
        when(livestock.findAllByFieldOwnerUsernameOrderByIdDesc(USER)).thenReturn(List.of());

        assertThat(service.listFields(USER)).containsExactly(field);
        assertThat(service.listCrops(USER)).containsExactly(crop);
        assertThat(service.listFieldCrops(1L, USER)).containsExactly(crop);
        assertThat(service.listLivestock(USER)).isEmpty();
    }

    @Test
    @DisplayName("UT updateField on an unknown or foreign field returns 404")
    void updateUnknownField() {
        assertThatThrownBy(() -> service.updateField(99L,
                new FieldRequest("X", null, BigDecimal.ONE, null), USER))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(fields, never()).save(any());
    }

    @Test
    @DisplayName("UT deleteField with crops returns 409 and deletes nothing")
    void deleteFieldWithCropsIsBlocked() {
        when(crops.countByField_IdAndField_Owner_Username(1L, USER)).thenReturn(2L);

        assertThatThrownBy(() -> service.deleteField(1L, USER))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).contains("Remove its crops");
                });
        verify(fields, never()).delete(any());
        verify(livestock, never()).delete(any());
    }

    @Test
    @DisplayName("UT deleteField without crops removes its livestock and then the field")
    void deleteFieldRemovesLivestockFirst() {
        var goat = new Livestock();
        when(crops.countByField_IdAndField_Owner_Username(1L, USER)).thenReturn(0L);
        when(livestock.findAllByField_IdAndField_Owner_UsernameOrderByIdDesc(1L, USER)).thenReturn(List.of(goat));

        service.deleteField(1L, USER);

        var order = inOrder(livestock, fields);
        order.verify(livestock).delete(goat);
        order.verify(fields).delete(field);
    }

    @Test
    @DisplayName("UT listFieldCrops on a foreign field returns 404")
    void listCropsOfForeignField() {
        assertThatThrownBy(() -> service.listFieldCrops(99L, USER)).isInstanceOf(ResponseStatusException.class);
    }

    // -------------------------------------------------- crop delete / expenses

    @Test
    @DisplayName("UT deleteCrop removes harvest and expenses before the crop")
    void deleteCropRemovesChildrenFirst() {
        Crop crop = existingCrop(7L, PLANTED);

        service.deleteCrop(7L, USER);

        var order = inOrder(harvests, expenses, crops);
        order.verify(harvests).deleteByCropId(7L);
        order.verify(expenses).deleteAllByCropId(7L);
        order.verify(crops).delete(crop);
    }

    @Test
    @DisplayName("UT addExpense links the expense to the owned crop")
    void addExpenseLinksCrop() {
        Crop crop = existingCrop(7L, PLANTED);

        Expense expense = service.addExpense(7L, new ExpenseRequest(ExpenseCategory.LABOR,
                new BigDecimal("125.75"), PLANTED), USER);

        assertThat(expense.getCrop()).isSameAs(crop);
        assertThat(expense.getCategory()).isEqualTo(ExpenseCategory.LABOR);
        assertThat(expense.getAmount()).isEqualByComparingTo("125.75");
    }

    @Test
    @DisplayName("UT listExpenses returns items with the repository total")
    void listExpensesReturnsTotal() {
        existingCrop(7L, PLANTED);
        when(expenses.findAllByCropIdAndCropFieldOwnerUsernameOrderByExpenseDateDesc(7L, USER))
                .thenReturn(List.of(new Expense(), new Expense()));
        when(expenses.totalForCrop(7L, USER)).thenReturn(new BigDecimal("135.75"));

        var list = service.listExpenses(7L, USER);

        assertThat(list.items()).hasSize(2);
        assertThat(list.total()).isEqualByComparingTo("135.75");
    }

    // ------------------------------------------------------------- livestock

    @Test
    @DisplayName("UT createLivestock trims the type and links the owned field")
    void createLivestockLinksField() {
        Livestock animal = service.createLivestock(new LivestockRequest(" Goat ", 25, "Healthy", PLANTED, 1L), USER);

        assertThat(animal.getType()).isEqualTo("Goat");
        assertThat(animal.getField()).isSameAs(field);
        assertThat(animal.getCount()).isEqualTo(25);
    }

    @Test
    @DisplayName("UT createLivestock on a foreign field returns 404")
    void createLivestockOnForeignField() {
        assertThatThrownBy(() -> service.createLivestock(new LivestockRequest("Goat", 1, null, null, 99L), USER))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(livestock, never()).save(any());
    }

    @Test
    @DisplayName("UT update/delete of unknown livestock returns 404")
    void unknownLivestock() {
        when(livestock.findByIdAndFieldOwnerUsername(3L, USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteLivestock(3L, USER)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.updateLivestock(3L,
                new LivestockRequest("Goat", 1, null, null, 1L), USER)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("UT deleteLivestock removes the owned record")
    void deleteOwnedLivestock() {
        var animal = new Livestock();
        when(livestock.findByIdAndFieldOwnerUsername(3L, USER)).thenReturn(Optional.of(animal));

        service.deleteLivestock(3L, USER);

        verify(livestock).delete(animal);
    }

    @Test
    @DisplayName("UT updateLivestock changes values and field")
    void updateLivestock() {
        var animal = new Livestock();
        when(livestock.findByIdAndFieldOwnerUsername(3L, USER)).thenReturn(Optional.of(animal));

        service.updateLivestock(3L, new LivestockRequest("Sheep", 4, "Sick", null, 1L), USER);

        assertThat(animal.getType()).isEqualTo("Sheep");
        assertThat(animal.getHealthStatus()).isEqualTo("Sick");
        assertThat(animal.getField()).isSameAs(field);
    }

    // ------------------------------------------------------------- dashboard

    @Test
    @DisplayName("UT dashboard with no fields and no crops reports noData")
    void dashboardEmpty() {
        when(crops.findAllByFieldOwnerUsernameOrderByIdDesc(USER)).thenReturn(List.of());
        when(fields.countByOwnerUsername(USER)).thenReturn(0L);
        when(expenses.totalForUser(USER)).thenReturn(BigDecimal.ZERO);

        Dashboard dashboard = service.dashboard(USER);

        assertThat(dashboard.noData()).isTrue();
        assertThat(dashboard.crops()).isEmpty();
    }

    @Test
    @DisplayName("UT dashboard with a field but no crops is not empty")
    void dashboardFieldOnly() {
        when(crops.findAllByFieldOwnerUsernameOrderByIdDesc(USER)).thenReturn(List.of());
        when(fields.countByOwnerUsername(USER)).thenReturn(1L);

        assertThat(service.dashboard(USER).noData()).isFalse();
    }

    @Test
    @DisplayName("UT dashboard counts PLANTED+GROWING as active and summarises yield per crop")
    void dashboardCalculations() {
        Crop harvested = existingCrop(7L, PLANTED);
        harvested.setStatus(CropStatus.HARVESTED);
        Crop growing = existingCrop(8L, PLANTED);
        growing.setStatus(CropStatus.GROWING);
        var harvest = new Harvest();
        harvest.setYieldQuantity(new BigDecimal("125.50"));
        harvest.setUnit(YieldUnit.KG);
        when(crops.findAllByFieldOwnerUsernameOrderByIdDesc(USER)).thenReturn(List.of(harvested, growing));
        when(harvests.findByCropIdAndCropFieldOwnerUsername(7L, USER)).thenReturn(Optional.of(harvest));
        when(harvests.findByCropIdAndCropFieldOwnerUsername(8L, USER)).thenReturn(Optional.empty());
        when(expenses.totalForCrop(7L, USER)).thenReturn(new BigDecimal("10.00"));
        when(expenses.totalForCrop(8L, USER)).thenReturn(new BigDecimal("125.75"));
        when(expenses.totalForUser(USER)).thenReturn(new BigDecimal("135.75"));
        when(fields.countByOwnerUsername(USER)).thenReturn(1L);
        when(crops.countByFieldOwnerUsernameAndStatus(USER, CropStatus.PLANTED)).thenReturn(1L);
        when(crops.countByFieldOwnerUsernameAndStatus(USER, CropStatus.GROWING)).thenReturn(1L);
        when(crops.countByFieldOwnerUsernameAndStatus(USER, CropStatus.HARVESTED)).thenReturn(1L);

        Dashboard dashboard = service.dashboard(USER);

        assertThat(dashboard.activeCropCount()).isEqualTo(2);
        assertThat(dashboard.harvestedCropCount()).isEqualTo(1);
        assertThat(dashboard.fieldCount()).isEqualTo(1);
        assertThat(dashboard.totalExpenses()).isEqualByComparingTo("135.75");
        assertThat(dashboard.noData()).isFalse();
        assertThat(dashboard.crops().get(0).totalYield()).isEqualByComparingTo("125.50");
        assertThat(dashboard.crops().get(0).yieldUnit()).isEqualTo(YieldUnit.KG);
        assertThat(dashboard.crops().get(0).fieldName()).isEqualTo("North Field");
        assertThat(dashboard.crops().get(1).totalYield()).isNull();
        assertThat(dashboard.crops().get(1).yieldUnit()).isNull();
        assertThat(dashboard.crops().get(1).totalExpenses()).isEqualByComparingTo("125.75");
    }
}
