package kz.bizflow.report.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RoiCalculatorTest {

    private final RoiCalculator calculator = new RoiCalculator();

    private static RoiCalculator.Input input(String monthlyCost, int horizon) {
        return new RoiCalculator.Input(
                new BigDecimal("1500000"),   // внедрение
                new BigDecimal(monthlyCost), // ежемесячно
                5,                           // сотрудников
                new BigDecimal("20"),        // часов экономии в месяц на сотрудника
                new BigDecimal("2500"),      // стоимость часа, ₸
                new BigDecimal("10000000"),  // выручка в месяц
                new BigDecimal("2"),         // потери от ошибок, % выручки
                new BigDecimal("50"),        // снижение ошибок, %
                new BigDecimal("12000000"),  // стоимость запасов
                new BigDecimal("15"),        // сокращение запасов, %
                new BigDecimal("20"),        // затраты на хранение, % годовых
                horizon,
                new BigDecimal("12"));       // ставка дисконтирования, % годовых
    }

    @Test
    void benefitComponentsFollowTheModel() {
        RoiCalculator.Result r = calculator.calculate(input("50000", 24));
        assertThat(r.laborSavings()).isEqualByComparingTo("250000");     // 5 × 20 × 2 500
        assertThat(r.errorSavings()).isEqualByComparingTo("100000");     // 10 000 000 × 2 % × 50 %
        assertThat(r.inventorySavings()).isEqualByComparingTo("30000");  // 12 000 000 × 15 % × 20 % / 12
        assertThat(r.monthlyBenefit()).isEqualByComparingTo("380000");
        assertThat(r.monthlyNetBenefit()).isEqualByComparingTo("330000");
    }

    @Test
    void roiPaybackAndNpv() {
        RoiCalculator.Result r = calculator.calculate(input("50000", 24));
        // затраты: 1 500 000 + 24 × 50 000 = 2 700 000; эффект: 24 × 380 000 = 9 120 000
        assertThat(r.totalCost()).isEqualByComparingTo("2700000");
        assertThat(r.totalBenefit()).isEqualByComparingTo("9120000");
        assertThat(r.roiPct()).isEqualByComparingTo("237.8");
        assertThat(r.paybackMonths()).isEqualByComparingTo("4.5");       // 1 500 000 / 330 000
        assertThat(r.npv()).isPositive().isLessThan(new BigDecimal("6420000"));
        assertThat(r.cashFlow()).hasSize(25);
        assertThat(r.cashFlow().get(0).cumulativeCashFlow()).isEqualByComparingTo("-1500000");
    }

    @Test
    void noPaybackWhenCostsExceedBenefits() {
        RoiCalculator.Result r = calculator.calculate(input("500000", 12));
        assertThat(r.paybackMonths()).isNull();
        assertThat(r.roiPct()).isNegative();
    }
}
