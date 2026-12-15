package com.farmtracker.dto;

import com.farmtracker.model.CropStatus;
import com.farmtracker.model.Expense;
import com.farmtracker.model.ExpenseCategory;
import com.farmtracker.model.YieldUnit;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class FarmDtos {
    private FarmDtos() {}

    // Text limits match the varchar(255) columns; numeric limits match the column precision and
    // scale so values are rejected rather than rounded (e.g. 0.001 ha stored as 0.00) or overflowing.
    public record FieldRequest(@NotBlank @Size(max = 255) String name, @Size(max = 255) String location,
                               @NotNull @DecimalMin(value = "0.0", inclusive = false)
                               @Digits(integer = 10, fraction = 2) BigDecimal sizeHectares,
                               @Size(max = 255) String soilType) {}
    public record CropRequest(@NotBlank @Size(max = 255) String name, @Size(max = 255) String type,
                              LocalDate plantingDate, LocalDate expectedHarvestDate, CropStatus status) {}
    public record HarvestRequest(@NotNull LocalDate harvestDate,
                                 @NotNull @DecimalMin(value = "0.0", inclusive = false)
                                 @Digits(integer = 12, fraction = 2) BigDecimal yieldQuantity,
                                 @NotNull YieldUnit unit) {}
    public record ExpenseRequest(@NotNull ExpenseCategory category,
                                 @NotNull @DecimalMin(value = "0.0", inclusive = false)
                                 @Digits(integer = 12, fraction = 2) BigDecimal amount,
                                 @NotNull LocalDate expenseDate) {}
    public record LivestockRequest(@NotBlank @Size(max = 255) String type, @Min(0) int count,
                                   @Size(max = 255) String healthStatus,
                                   LocalDate acquisitionDate, @NotNull Long fieldId) {}
    public record ExpenseList(List<Expense> items, BigDecimal total) {}
    public record CropSummary(Long cropId, String cropName, String fieldName, CropStatus status,
                              BigDecimal totalExpenses, BigDecimal totalYield, YieldUnit yieldUnit) {}
    public record Dashboard(long fieldCount, long activeCropCount, long harvestedCropCount,
                            BigDecimal totalExpenses, List<CropSummary> crops, boolean noData) {}
}