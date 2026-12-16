package com.structura.app.domain.code

import com.structura.app.domain.model.SteelGrade
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ShearLinkResult(
    val codeUsed: DesignCodeStandard,
    val linkDiameterMm: Int,
    val numberOfLegs: Int,
    val spacingMm: Double,
    val isShearLinksRequired: Boolean,
    val summaryText: String
)

class ShearLinkCalculator {

    /**
     * حساب تباعد الكانات (mm) حسب قوة القص التصميمية VEd/Vu والأبعاد والحديد
     * shearForceKn: قوة القص التصميمية بوحدة kN
     * concreteShearCapacityKn: مقاومة القص للخرسانة بوحدة kN (مثل VRd,c أو phi*Vc أو Vc)
     */
    fun calculateLinkSpacing(
        code: DesignCodeStandard,
        steel: SteelGrade,
        shearForceKn: Double,
        concreteShearCapacityKn: Double,
        widthMm: Double,
        effectiveDepthMm: Double,
        linkDiameterMm: Int = 8,
        numberOfLegs: Int = 2,
        linksRequiredByCode: Boolean = true
    ): ShearLinkResult {
        val safeDia = max(6, linkDiameterMm)
        val legs = max(2, numberOfLegs)
        val bw = max(100.0, widthMm)
        val d = max(120.0, effectiveDepthMm)
        val vEd = max(0.0, shearForceKn)
        val vConcrete = max(0.0, concreteShearCapacityKn)

        val fyw = max(200.0, steel.fykMpa)
        val linkAreaMm2 = legs * (Math.PI * (safeDia / 2.0).pow(2))

        // الحد الأقصى العملي للتباعد حسب الكود والعمق الفعال
        val maxPracticalSpacingMm = when (code) {
            DesignCodeStandard.EUROCODE_2 -> min(300.0, 0.75 * d)
            DesignCodeStandard.BS_8110 -> min(300.0, 0.75 * d)
            DesignCodeStandard.ACI_318 -> min(600.0, 0.5 * d)
        }

        // الحد الأدنى لتباعد الكانات لتسهيل الصب والدمك في الموقع
        val minPracticalSpacingMm = 75.0

        val spacingFromDemandMm = if (vEd > vConcrete) {
            val excessShearN = (vEd - vConcrete) * 1000.0
            val zApprox = 0.9 * d
            val requiredAswPerMm = excessShearN / (fyw * zApprox)
            if (requiredAswPerMm > 0.0) linkAreaMm2 / requiredAswPerMm else maxPracticalSpacingMm
        } else {
            // حد أدنى للكانات عند عدم تجاوز مقاومة القص للخرسانة
            val minShearRatio = when (code) {
                DesignCodeStandard.EUROCODE_2 -> 0.08 * Math.sqrt(max(12.0, steel.fykMpa)) / fyw
                DesignCodeStandard.BS_8110 -> 0.4 / fyw
                DesignCodeStandard.ACI_318 -> 0.35 / fyw
            }
            val minAswPerMm = max(1e-6, minShearRatio * bw)
            linkAreaMm2 / minAswPerMm
        }

        val rawSpacing = spacingFromDemandMm.coerceIn(minPracticalSpacingMm, max(minPracticalSpacingMm, maxPracticalSpacingMm))
        // تقريب التباعد للأسفل إلى أقرب مضاعف 10 mm لتسهيل التنفيذ في الموقع
        val roundedSpacing = max(minPracticalSpacingMm, floor(rawSpacing / 10.0) * 10.0)

        val statusPrefix = if (linksRequiredByCode || vEd > vConcrete) "كانات تصميمية" else "كانات دنيا"

        return ShearLinkResult(
            codeUsed = code,
            linkDiameterMm = safeDia,
            numberOfLegs = legs,
            spacingMm = roundedSpacing,
            isShearLinksRequired = linksRequiredByCode || vEd > vConcrete,
            summaryText = "$statusPrefix: Ø$safeDia @ ${roundedSpacing.toInt()} mm ($legs أرجل)"
        )
    }
}
