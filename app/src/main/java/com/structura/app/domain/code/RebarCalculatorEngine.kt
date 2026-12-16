package com.structura.app.domain.code

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class BarSelectionResult(
    val barDiameterMm: Int,
    val numberOfBars: Int,
    val providedAreaMm2: Double,
    val spacingMm: Double?,
    val summaryText: String
)

class RebarCalculatorEngine {

    private val standardDiametersMm = listOf(10, 12, 14, 16, 18, 20, 22, 25, 32)

    fun barAreaMm2(diameterMm: Int): Double {
        val d = max(6, diameterMm).toDouble()
        return Math.PI * (d / 2.0).pow(2)
    }

    /**
     * اختيار عدد الأسياخ وقطرها للكمرات أو الأعمدة
     * minBars: الحد الأدنى لعدد الأسياخ (مثلاً 2 للكمرات و 4 للأعمدة المستطيلة)
     */
    fun selectBarsForMember(
        requiredAreaMm2: Double,
        preferredDiameterMm: Int = 16,
        minBars: Int = 2,
        elementWidthMm: Double = 300.0,
        coverMm: Double = 30.0
    ): BarSelectionResult {
        val reqArea = max(0.0, requiredAreaMm2)
        val safeMinBars = max(1, minBars)

        val candidateDiameters = buildList {
            if (preferredDiameterMm in standardDiametersMm) {
                add(preferredDiameterMm)
            }
            standardDiametersMm.filter { it != preferredDiameterMm }.forEach { add(it) }
        }

        var chosenDiameter = if (preferredDiameterMm in standardDiametersMm) preferredDiameterMm else 16
        var chosenCount = safeMinBars

        for (dia in candidateDiameters) {
            val singleArea = barAreaMm2(dia)
            val neededCount = max(safeMinBars, ceil(reqArea / singleArea).toInt())
            // نفضل ألا يتجاوز عدد الأسياخ في صف واحد 6 أسياخ ما لم نرفع القطر
            if (neededCount <= 6 || dia == candidateDiameters.last()) {
                chosenDiameter = dia
                chosenCount = neededCount
                break
            }
        }

        val providedArea = chosenCount * barAreaMm2(chosenDiameter)
        val clearWidth = max(50.0, elementWidthMm - 2.0 * coverMm - chosenDiameter)
        val spacing = if (chosenCount > 1) clearWidth / (chosenCount - 1) else null

        return BarSelectionResult(
            barDiameterMm = chosenDiameter,
            numberOfBars = chosenCount,
            providedAreaMm2 = providedArea,
            spacingMm = spacing,
            summaryText = "$chosenCount Ø$chosenDiameter (${"%.0f".format(providedArea)} mm²)"
        )
    }

    /**
     * حساب تباعد الأسياخ لكل متر عرض (mm^2/m) للبلاطات والأساسات
     * maxSpacingMm: أقصى تباعد مسموح به عملياً (مثلاً 250 mm أو 300 mm)
     */
    fun selectSpacingPerMeter(
        requiredAreaMm2PerM: Double,
        barDiameterMm: Int = 12,
        maxSpacingMm: Double = 250.0,
        minSpacingMm: Double = 75.0
    ): BarSelectionResult {
        val dia = if (barDiameterMm in standardDiametersMm) barDiameterMm else 12
        val singleArea = barAreaMm2(dia)
        val reqArea = max(1.0, requiredAreaMm2PerM)

        // التباعد النظري بالـ mm: spacing = (singleArea / reqArea) * 1000
        val rawSpacing = (singleArea / reqArea) * 1000.0
        val finalSpacing = rawSpacing.coerceIn(minSpacingMm, max(minSpacingMm, maxSpacingMm))
        val barsPerMeter = max(1, ceil(1000.0 / finalSpacing).toInt())
        val providedAreaPerM = (1000.0 / finalSpacing) * singleArea

        return BarSelectionResult(
            barDiameterMm = dia,
            numberOfBars = barsPerMeter,
            providedAreaMm2 = providedAreaPerM,
            spacingMm = finalSpacing,
            summaryText = "Ø$dia @ ${finalSpacing.toInt()} mm (${"%.0f".format(providedAreaPerM)} mm²/m)"
        )
    }
}
