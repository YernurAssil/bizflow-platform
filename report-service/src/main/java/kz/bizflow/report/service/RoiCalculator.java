package kz.bizflow.report.service;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Модель оценки экономической эффективности внедрения ИС (ROI).
 *
 * <p>Ежемесячный эффект складывается из трёх составляющих:</p>
 * <ol>
 *   <li>экономия рабочего времени: E<sub>т</sub> = N × ΔT × C<sub>ч</sub>
 *       (сотрудники × сэкономленные часы в месяц × стоимость часа);</li>
 *   <li>снижение потерь от учётных ошибок: E<sub>о</sub> = R × L × k
 *       (выручка в месяц × доля потерь от ошибок × коэффициент снижения ошибок);</li>
 *   <li>снижение затрат на хранение запасов: E<sub>з</sub> = Z × r × h / 12
 *       (стоимость запасов × доля сокращения запасов × годовая ставка затрат на хранение).</li>
 * </ol>
 * <p>Показатели: ROI = (ΣЭффект − ΣЗатраты) / ΣЗатраты × 100%; срок окупаемости = I / (Э − S);
 * NPV = −I + Σ (Э − S) / (1 + i/12)<sup>t</sup>, где I — единовременные затраты, S — ежемесячные затраты.</p>
 */
@Component
public class RoiCalculator {

    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record Input(@NotNull @DecimalMin("0") BigDecimal implementationCost,
                        @NotNull @DecimalMin("0") BigDecimal monthlyCost,
                        @Min(1) @Max(10000) int employees,
                        @NotNull @DecimalMin("0") BigDecimal hoursSavedPerEmployee,
                        @NotNull @DecimalMin("0") BigDecimal hourlyCost,
                        @NotNull @DecimalMin("0") BigDecimal monthlyRevenue,
                        @NotNull @DecimalMin("0") BigDecimal errorLossPct,
                        @NotNull @DecimalMin("0") BigDecimal errorReductionPct,
                        @NotNull @DecimalMin("0") BigDecimal inventoryValue,
                        @NotNull @DecimalMin("0") BigDecimal inventoryReductionPct,
                        @NotNull @DecimalMin("0") BigDecimal holdingCostPctAnnual,
                        @Min(1) @Max(120) int horizonMonths,
                        @NotNull @DecimalMin("0") BigDecimal discountRateAnnual) {
    }

    public record MonthPoint(int month, BigDecimal cumulativeCashFlow) {
    }

    public record Result(BigDecimal laborSavings, BigDecimal errorSavings, BigDecimal inventorySavings,
                         BigDecimal monthlyBenefit, BigDecimal monthlyNetBenefit, BigDecimal totalBenefit,
                         BigDecimal totalCost, BigDecimal netGain, BigDecimal roiPct, BigDecimal paybackMonths,
                         BigDecimal npv, List<MonthPoint> cashFlow) {
    }

    public Result calculate(Input in) {
        BigDecimal labor = BigDecimal.valueOf(in.employees()).multiply(in.hoursSavedPerEmployee()).multiply(in.hourlyCost());
        BigDecimal errors = in.monthlyRevenue().multiply(pct(in.errorLossPct())).multiply(pct(in.errorReductionPct()));
        BigDecimal inventory = in.inventoryValue().multiply(pct(in.inventoryReductionPct()))
                .multiply(pct(in.holdingCostPctAnnual())).divide(BigDecimal.valueOf(12), MC);
        BigDecimal monthlyBenefit = labor.add(errors).add(inventory);
        BigDecimal monthlyNet = monthlyBenefit.subtract(in.monthlyCost());

        BigDecimal months = BigDecimal.valueOf(in.horizonMonths());
        BigDecimal totalBenefit = monthlyBenefit.multiply(months);
        BigDecimal totalCost = in.implementationCost().add(in.monthlyCost().multiply(months));
        BigDecimal netGain = totalBenefit.subtract(totalCost);
        BigDecimal roi = totalCost.signum() == 0 ? null : netGain.multiply(HUNDRED).divide(totalCost, 1, RoundingMode.HALF_UP);
        BigDecimal payback = monthlyNet.signum() <= 0 ? null
                : in.implementationCost().divide(monthlyNet, 1, RoundingMode.HALF_UP);

        BigDecimal monthlyRate = pct(in.discountRateAnnual()).divide(BigDecimal.valueOf(12), MC);
        BigDecimal npv = in.implementationCost().negate();
        BigDecimal cumulative = in.implementationCost().negate();
        List<MonthPoint> flow = new ArrayList<>();
        flow.add(new MonthPoint(0, scale(cumulative)));
        for (int t = 1; t <= in.horizonMonths(); t++) {
            npv = npv.add(monthlyNet.divide(BigDecimal.ONE.add(monthlyRate).pow(t, MC), MC));
            cumulative = cumulative.add(monthlyNet);
            flow.add(new MonthPoint(t, scale(cumulative)));
        }
        return new Result(scale(labor), scale(errors), scale(inventory), scale(monthlyBenefit), scale(monthlyNet),
                scale(totalBenefit), scale(totalCost), scale(netGain), roi, payback, scale(npv), flow);
    }

    private static BigDecimal pct(BigDecimal v) {
        return v.divide(HUNDRED, MC);
    }

    private static BigDecimal scale(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }
}
