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
import com.farmtracker.dto.FarmDtos.HarvestRequest;
import com.farmtracker.model.Crop;
import com.farmtracker.model.CropStatus;
import com.farmtracker.model.FarmField;
import com.farmtracker.model.Harvest;
import com.farmtracker.model.Livestock;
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
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** White-box unit tests for the decisions in FarmDataService. Repositories are mocked. */
class FarmDataServiceRulesTest {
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
        when(fields.findByIdAndOwnerUsername(1L, "farmer")).thenReturn(Optional.of(field));
        when(crops.save(any(Crop.class))).thenAnswer(call -> call.getArgument(0));
        when(harvests.save(any(Harvest.class))).thenAnswer(call -> call.getArgument(0));
    }

    private Crop crop(long id, LocalDate plantingDate, CropStatus status) {
        var crop = new Crop();
        crop.setId(id);
        crop.setName("Maize");
        crop.setPlantingDate(plantingDate);
        crop.setStatus(status);
        crop.setField(field);
        when(crops.findByIdAndFieldOwnerUsername(id, "farmer")).thenReturn(Optional.of(crop));
        return crop;
    }

    // UT-CROP-02: equal planting and expected harvest dates are allowed (boundary), default status PLANTED
    @Test
    void acceptsEqualDatesAndSetsStatusPlanted() {
        var request = new CropRequest(" Maize ", "Cereal",
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 1), null);

        Crop result = service.createCrop(1L, request, "farmer");

        assertThat(result.getName()).isEqualTo("Maize");
        assertThat(result.getStatus()).isEqualTo(CropStatus.PLANTED);
        assertThat(result.getField()).isSameAs(field);
    }

    // UT-CROP-03: date rule is skipped when the planting date is missing
    @Test
    void acceptsCropWithoutPlantingDate() {
        var request = new CropRequest("Beans", null, null, LocalDate.of(2026, 4, 1), CropStatus.GROWING);

        Crop result = service.createCrop(1L, request, "farmer");

        assertThat(result.getStatus()).isEqualTo(CropStatus.GROWING);
    }

    // UT-HRV-01: harvest date one day before planting is rejected
    @Test
    void rejectsHarvestBeforePlanting() {
        var crop = crop(5L, LocalDate.of(2026, 3, 1), CropStatus.GROWING);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(5L, "farmer")).thenReturn(Optional.empty());
        var request = new HarvestRequest(LocalDate.of(2026, 2, 28), new BigDecimal("100"), YieldUnit.KG);

        assertThatThrownBy(() -> service.recordHarvest(5L, request, "farmer"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("earlier than the planting date");
        assertThat(crop.getStatus()).isEqualTo(CropStatus.GROWING);
        verify(harvests, never()).save(any());
    }

    // UT-HRV-02: harvest on the planting date is accepted (boundary)
    @Test
    void acceptsHarvestOnPlantingDate() {
        var crop = crop(5L, LocalDate.of(2026, 3, 1), CropStatus.GROWING);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(5L, "farmer")).thenReturn(Optional.empty());
        var request = new HarvestRequest(LocalDate.of(2026, 3, 1), new BigDecimal("0.01"), YieldUnit.TONS);

        service.recordHarvest(5L, request, "farmer");

        assertThat(crop.getStatus()).isEqualTo(CropStatus.HARVESTED);
    }

    // UT-HRV-03: harvest for a crop without planting date skips the date check
    @Test
    void acceptsHarvestWhenCropHasNoPlantingDate() {
        crop(5L, null, CropStatus.PLANTED);
        when(harvests.findByCropIdAndCropFieldOwnerUsername(5L, "farmer")).thenReturn(Optional.empty());
        var request = new HarvestRequest(LocalDate.of(2026, 1, 1), new BigDecimal("3"), YieldUnit.BAGS);

        Harvest result = service.recordHarvest(5L, request, "farmer");

        assertThat(result.getUnit()).isEqualTo(YieldUnit.BAGS);
    }

    // UT-FIELD-01: a field that still has crops cannot be deleted
    @Test
    void blocksDeletingFieldWithCrops() {
        when(crops.countByField_IdAndField_Owner_Username(1L, "farmer")).thenReturn(2L);

        assertThatThrownBy(() -> service.deleteField(1L, "farmer"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Remove its crops");
        verify(fields, never()).delete(any());
    }

    // UT-FIELD-02: a field without crops is deleted together with its livestock
    @Test
    void deletesFieldWithoutCropsAndItsLivestock() {
        var goats = new Livestock();
        when(crops.countByField_IdAndField_Owner_Username(1L, "farmer")).thenReturn(0L);
        when(livestock.findAllByField_IdAndField_Owner_UsernameOrderByIdDesc(1L, "farmer"))
                .thenReturn(List.of(goats));

        service.deleteField(1L, "farmer");

        var order = inOrder(livestock, fields);
        order.verify(livestock).delete(goats);
        order.verify(fields).delete(field);
    }

    // UT-CROP-05: deleting a crop also removes its harvest and expenses
    @Test
    void deletesCropWithHarvestAndExpenses() {
        var crop = crop(5L, null, CropStatus.HARVESTED);

        service.deleteCrop(5L, "farmer");

        verify(harvests).deleteByCropId(5L);
        verify(expenses).deleteAllByCropId(5L);
        verify(crops).delete(crop);
    }

    // UT-ISO-01: a field of another account is reported as not found
    @Test
    void returnsNotFoundForFieldOfAnotherAccount() {
        when(fields.findByIdAndOwnerUsername(99L, "farmer")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateField(99L, null, "farmer"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Field not found");
    }

    // UT-DASH-01: empty account shows "No data yet"
    @Test
    void dashboardReportsNoDataForEmptyAccount() {
        when(crops.findAllByFieldOwnerUsernameOrderByIdDesc("farmer")).thenReturn(List.of());
        when(fields.countByOwnerUsername("farmer")).thenReturn(0L);
        when(expenses.totalForUser("farmer")).thenReturn(BigDecimal.ZERO);

        Dashboard result = service.dashboard("farmer");

        assertThat(result.noData()).isTrue();
        assertThat(result.fieldCount()).isZero();
    }

    // UT-DASH-02: active crops = PLANTED + GROWING; yield shown only for harvested crops
    @Test
    void dashboardCountsActiveAndHarvestedCrops() {
        var maize = crop(5L, null, CropStatus.HARVESTED);
        var beans = crop(6L, null, CropStatus.GROWING);
        var harvest = new Harvest();
        harvest.setYieldQuantity(new BigDecimal("125.50"));
        harvest.setUnit(YieldUnit.KG);
        when(crops.findAllByFieldOwnerUsernameOrderByIdDesc("farmer")).thenReturn(List.of(beans, maize));
        when(harvests.findByCropIdAndCropFieldOwnerUsername(5L, "farmer")).thenReturn(Optional.of(harvest));
        when(harvests.findByCropIdAndCropFieldOwnerUsername(6L, "farmer")).thenReturn(Optional.empty());
        when(expenses.totalForCrop(5L, "farmer")).thenReturn(new BigDecimal("200.00"));
        when(expenses.totalForCrop(6L, "farmer")).thenReturn(BigDecimal.ZERO);
        when(expenses.totalForUser("farmer")).thenReturn(new BigDecimal("200.00"));
        when(fields.countByOwnerUsername("farmer")).thenReturn(1L);
        when(crops.countByFieldOwnerUsernameAndStatus("farmer", CropStatus.PLANTED)).thenReturn(0L);
        when(crops.countByFieldOwnerUsernameAndStatus("farmer", CropStatus.GROWING)).thenReturn(1L);
        when(crops.countByFieldOwnerUsernameAndStatus("farmer", CropStatus.HARVESTED)).thenReturn(1L);

        Dashboard result = service.dashboard("farmer");

        assertThat(result.activeCropCount()).isEqualTo(1);
        assertThat(result.harvestedCropCount()).isEqualTo(1);
        assertThat(result.totalExpenses()).isEqualByComparingTo("200.00");
        assertThat(result.crops().get(1).totalYield()).isEqualByComparingTo("125.50");
        assertThat(result.crops().get(0).totalYield()).isNull();
        assertThat(result.noData()).isFalse();
    }

    // UT-CROP-04: editing a crop that already has a harvest must keep status HARVESTED
    @Test
    void keepsHarvestedStatusWhenCropWithHarvestIsEdited() {
        var crop = crop(5L, LocalDate.of(2026, 3, 1), CropStatus.HARVESTED);
        var harvest = new Harvest();
        harvest.setHarvestDate(LocalDate.of(2026, 7, 2));
        when(harvests.findByCropIdAndCropFieldOwnerUsername(5L, "farmer")).thenReturn(Optional.of(harvest));
        var request = new CropRequest("Maize", "Cereal",
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 7, 1), CropStatus.PLANTED);

        service.updateCrop(5L, request, "farmer");

        assertThat(crop.getStatus()).isEqualTo(CropStatus.HARVESTED);
    }

    // UT-EXP-01: expense list returns the crop total from the repository
    @Test
    void listsExpensesWithCropTotal() {
        crop(5L, null, CropStatus.GROWING);
        when(expenses.findAllByCropIdAndCropFieldOwnerUsernameOrderByExpenseDateDesc(5L, "farmer"))
                .thenReturn(List.of());
        when(expenses.totalForCrop(5L, "farmer")).thenReturn(new BigDecimal("135.75"));

        assertThat(service.listExpenses(5L, "farmer").total()).isEqualByComparingTo("135.75");
    }
}
