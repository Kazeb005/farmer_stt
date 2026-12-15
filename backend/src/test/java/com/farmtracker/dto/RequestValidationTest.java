package com.farmtracker.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.farmtracker.dto.AuthDtos.RegisterRequest;
import com.farmtracker.dto.FarmDtos.ExpenseRequest;
import com.farmtracker.dto.FarmDtos.FieldRequest;
import com.farmtracker.dto.FarmDtos.HarvestRequest;
import com.farmtracker.dto.FarmDtos.LivestockRequest;
import com.farmtracker.model.ExpenseCategory;
import com.farmtracker.model.YieldUnit;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Equivalence partitions and boundary values for the request constraints. */
class RequestValidationTest {
    private static jakarta.validation.ValidatorFactory factory;
    private static Validator validator;
    private static final LocalDate DAY = LocalDate.of(2026, 4, 1);

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private static Set<String> invalidProperties(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString).collect(Collectors.toSet());
    }

    @ParameterizedTest(name = "UT field size {0} valid={1}")
    @CsvSource({"-1, false", "0, false", "0.00, false", "0.001, false", "0.01, true", "2.50, true",
            "9999999999.99, true", "10000000000, false"})
    void fieldSizePartitions(String size, boolean valid) {
        assertThat(invalidProperties(new FieldRequest("North Field", null, new BigDecimal(size), null))
                .isEmpty()).isEqualTo(valid);
    }

    @Test
    @DisplayName("UT field name blank or null and missing size are rejected")
    void fieldRequiredValues() {
        assertThat(invalidProperties(new FieldRequest(" ", null, BigDecimal.ONE, null))).containsExactly("name");
        assertThat(invalidProperties(new FieldRequest(null, null, null, null)))
                .containsExactlyInAnyOrder("name", "sizeHectares");
    }

    @ParameterizedTest(name = "UT field name length {0} valid={1}")
    @CsvSource({"255, true", "256, false"})
    void fieldNameLengthBoundaries(int length, boolean valid) {
        assertThat(invalidProperties(new FieldRequest("n".repeat(length), null, BigDecimal.ONE, null)).isEmpty())
                .isEqualTo(valid);
    }

    @ParameterizedTest(name = "UT harvest yield {0} valid={1}")
    @CsvSource({"-10, false", "0, false", "0.004, false", "0.01, true", "125.50, true"})
    void harvestYieldPartitions(String yield, boolean valid) {
        assertThat(invalidProperties(new HarvestRequest(DAY, new BigDecimal(yield), YieldUnit.KG)).isEmpty())
                .isEqualTo(valid);
    }

    @Test
    @DisplayName("UT harvest requires date, yield, and unit")
    void harvestRequiredValues() {
        assertThat(invalidProperties(new HarvestRequest(null, null, null)))
                .containsExactlyInAnyOrder("harvestDate", "yieldQuantity", "unit");
    }

    @ParameterizedTest(name = "UT expense amount {0} valid={1}")
    @CsvSource({"-5, false", "0, false", "10.005, false", "0.01, true", "10.00, true", "125.75, true"})
    void expenseAmountPartitions(String amount, boolean valid) {
        assertThat(invalidProperties(new ExpenseRequest(ExpenseCategory.SEEDS, new BigDecimal(amount), DAY))
                .isEmpty()).isEqualTo(valid);
    }

    @Test
    @DisplayName("UT expense requires category, amount, and date")
    void expenseRequiredValues() {
        assertThat(invalidProperties(new ExpenseRequest(null, null, null)))
                .containsExactlyInAnyOrder("category", "amount", "expenseDate");
    }

    @ParameterizedTest(name = "UT livestock count {0} valid={1}")
    @CsvSource({"-1, false", "0, true", "1, true", "25, true"})
    void livestockCountPartitions(int count, boolean valid) {
        assertThat(invalidProperties(new LivestockRequest("Goat", count, null, null, 1L)).isEmpty())
                .isEqualTo(valid);
    }

    @Test
    @DisplayName("UT livestock requires a type and a field")
    void livestockRequiredValues() {
        assertThat(invalidProperties(new LivestockRequest("", 1, null, null, null)))
                .containsExactlyInAnyOrder("type", "fieldId");
    }

    @ParameterizedTest(name = "UT register password length {0} valid={1}")
    @CsvSource({"7, false", "8, true", "72, true", "73, false"})
    void passwordLengthBoundaries(int length, boolean valid) {
        assertThat(invalidProperties(new RegisterRequest("tester", "t@example.com", "p".repeat(length))).isEmpty())
                .isEqualTo(valid);
    }

    @ParameterizedTest(name = "UT register username length {0} valid={1}")
    @CsvSource({"1, true", "40, true", "41, false"})
    void usernameLengthBoundaries(int length, boolean valid) {
        assertThat(invalidProperties(new RegisterRequest("u".repeat(length), "t@example.com", "Password123"))
                .isEmpty()).isEqualTo(valid);
    }

    @Test
    @DisplayName("UT register rejects malformed email and blank fields")
    void registerInvalidValues() {
        assertThat(invalidProperties(new RegisterRequest("tester", "not-an-email", "Password123")))
                .containsExactly("email");
        assertThat(invalidProperties(new RegisterRequest("", "", "")))
                .containsExactlyInAnyOrder("username", "email", "password");
    }
}
