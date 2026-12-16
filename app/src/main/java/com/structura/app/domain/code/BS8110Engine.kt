package com.structura.app.domain.code

import com.structura.app.domain.model.ConcreteClass
import com.structura.app.domain.model.SteelGrade
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class BS8110FlexureResult(
    val kValue: Double,
    val zMm: Double,
    val isCompressionSteelRequired: Boolean,
    val requiredTensionSteelMm2: Double,
    val minTensionSteelMm2: Double,
    val finalTensionSteelMm2: Double
)

data class BS8110ShearResult(
    val designShearStressMPa: Double,
    val concreteShearStressVcMPa: Double,
    val concreteShearResistanceVcKn: Double,
    val isShearLinksRequired: Boolean
)

class BS8110Engine(
    private val gammaMConcrete: Double = 1.50,
    private val gammaMSteel: Double = 1.15
) {
    /**
     * مقاومة الخرسانة التصميمية للضغط في الكود البريطاني (0.67 * fcu / gamma_m) بوحدة MPa
     */
    fun designConcreteStrengthMPa(concrete: ConcreteClass): Double {
        val fcu = if (concrete.fckCubeMpa > 0.0) concrete.fckCubeMpa else concrete.fckMpa * 1.25
        return (0.67 * fcu) / gammaMConcrete
    }

    /**
     * إجهاد الخضوع التصميمي لحديد التسليح (fy / gamma_m) بوحدة MPa
     */
    fun designSteelYieldStrengthMPa(steel: SteelGrade): Double =
        steel.fykMpa / gammaMSteel

    /**
     * الحد الأدنى لمساحة حديد التسليح الطولي في الكمرات (0.13% من b*h أو b*d تقريبياً حسب التوصية)
     */
    fun minimumTensionSteelAreaMm2(
        steel: SteelGrade,
        widthMm: Double,
        effectiveDepthMm: Double
    ): Double {
        val ratio = if (steel.fykMpa >= 460.0) 0.0013 else 0.0024
        return ratio * widthMm * effectiveDepthMm
    }

    /**
     * تصميم الانحناء لقطاع مستطيلي حسب BS 8110-1 (العزم M بوحدة kN.m، والأبعاد بالـ mm)
     * K = M / (b * d^2 * fcu)
     * z = d * [0.5 + sqrt(0.25 - K / 0.9)] <= 0.95 * d
     */
    fun designRectangularFlexure(
        concrete: ConcreteClass,
        steel: SteelGrade,
        momentKnM: Double,
        widthMm: Double,
        effectiveDepthMm: Double
    ): BS8110FlexureResult {
        val fcu = if (concrete.fckCubeMpa > 0.0) concrete.fckCubeMpa else concrete.fckMpa * 1.25
        val fy = steel.fykMpa
        val mNmm = momentKnM * 1_000_000.0

        val k = mNmm / (widthMm * effectiveDepthMm.pow(2) * fcu)
        val kPrime = 0.156 // الحد القياسي في BS 8110 بدون حديد ضغط

        val requiresCompressionSteel = k > kPrime
        val effectiveK = min(k, kPrime)

        val leverArmFactor = min(0.95, 0.5 + sqrt((0.25 - effectiveK / 0.9).coerceAtLeast(0.0)))
        val z = leverArmFactor * effectiveDepthMm

        val designSteelStress = designSteelYieldStrengthMPa(steel)
        val asRequired = if (z > 0.0 && designSteelStress > 0.0) {
            mNmm / (designSteelStress * z)
        } else {
            0.0
        }

        val asMin = minimumTensionSteelAreaMm2(steel, widthMm, effectiveDepthMm)
        val asFinal = maxOf(asRequired, asMin)

        return BS8110FlexureResult(
            kValue = k,
            zMm = z,
            isCompressionSteelRequired = requiresCompressionSteel,
            requiredTensionSteelMm2 = asRequired,
            minTensionSteelMm2 = asMin,
            finalTensionSteelMm2 = asFinal
        )
    }

    /**
     * فحص القص (Shear) وحساب مقاومة الخرسانة للقص Vc في BS 8110
     * shearForceKn: قوة القص التصميمية V بوحدة kN
     * tensionSteelAreaMm2: مساحة حديد الشد As بوحدة mm^2
     */
    fun checkShear(
        concrete: ConcreteClass,
        steel: SteelGrade,
        shearForceKn: Double,
        widthMm: Double,
        effectiveDepthMm: Double,
        tensionSteelAreaMm2: Double
    ): BS8110ShearResult {
        val fcu = if (concrete.fckCubeMpa > 0.0) concrete.fckCubeMpa else concrete.fckMpa * 1.25
        val designShearStress = (shearForceKn * 1000.0) / (widthMm * effectiveDepthMm)

        val steelPercentage = ((100.0 * tensionSteelAreaMm2) / (widthMm * effectiveDepthMm))
            .coerceIn(0.15, 3.0)
        val depthFactor = (400.0 / effectiveDepthMm).coerceAtLeast(0.67).pow(0.25)
        val concreteFactor = (fcu / 25.0).coerceAtMost(1.6).pow(1.0 / 3.0)

        // معادلة إجهاد القص المسموح للخرسانة vc في BS 8110
        val vcMPa = (0.79 / gammaMConcrete) *
            steelPercentage.pow(1.0 / 3.0) *
            depthFactor *
            concreteFactor

        val vcKn = (vcMPa * widthMm * effectiveDepthMm) / 1000.0
        val linksRequired = designShearStress > (vcMPa + 0.4)

        return BS8110ShearResult(
            designShearStressMPa = designShearStress,
            concreteShearStressVcMPa = vcMPa,
            concreteShearResistanceVcKn = vcKn,
            isShearLinksRequired = linksRequired
        )
    }

    /**
     * تركيب الحمل الأساسي للحالة الحدية القصوى في الكود البريطاني (1.4 Gk + 1.6 Qk)
     */
    fun ultimateLoadFactorDead(): Double = 1.4
    fun ultimateLoadFactorLive(): Double = 1.6
}
