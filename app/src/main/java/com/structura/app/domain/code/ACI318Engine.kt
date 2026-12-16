package com.structura.app.domain.code

import com.structura.app.domain.model.ConcreteClass
import com.structura.app.domain.model.SteelGrade
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class ACI318FlexureResult(
    val beta1: Double,
    val phiFactor: Double,
    val neutralAxisCMm: Double,
    val requiredTensionSteelMm2: Double,
    val minTensionSteelMm2: Double,
    val finalTensionSteelMm2: Double,
    val isTensionControlled: Boolean
)

data class ACI318ShearResult(
    val phiFactor: Double,
    val concreteShearVcKn: Double,
    val designShearCapacityPhiVcKn: Double,
    val isShearStirrupsRequired: Boolean
)

class ACI318Engine(
    private val phiFlexure: Double = 0.90,
    private val phiShear: Double = 0.75
) {
    /**
     * معامل العمق المكافئ للضغط beta1 وفق ACI 318 (بوحدة MPa لـ fc')
     */
    fun beta1Factor(fcPrimeMpa: Double): Double {
        val fc = max(1.0, fcPrimeMpa)
        return when {
            fc <= 28.0 -> 0.85
            fc >= 55.0 -> 0.65
            else -> max(0.65, 0.85 - 0.05 * ((fc - 28.0) / 7.0))
        }
    }

    /**
     * الحد الأدنى لحديد التسليح الطولي في الكمرات وفق ACI 318
     * As,min = max( (0.25 * sqrt(fc') / fy) * bw * d , (1.4 / fy) * bw * d ) مع الإجهادات بـ MPa
     */
    fun minimumTensionSteelAreaMm2(
        fcPrimeMpa: Double,
        fyMpa: Double,
        widthMm: Double,
        effectiveDepthMm: Double
    ): Double {
        val fc = max(1.0, fcPrimeMpa)
        val fy = max(1.0, fyMpa)
        val bw = max(1.0, widthMm)
        val d = max(1.0, effectiveDepthMm)

        val byFormula = (0.25 * sqrt(fc) / fy) * bw * d
        val byMinRatio = (1.4 / fy) * bw * d
        return max(byFormula, byMinRatio)
    }

    /**
     * تصميم الانحناء لقطاع مستطيلي حسب ACI 318 (العزم Mu بوحدة kN.m، والأبعاد بالـ mm)
     */
    fun designRectangularFlexure(
        concrete: ConcreteClass,
        steel: SteelGrade,
        factoredMomentKnM: Double,
        widthMm: Double,
        effectiveDepthMm: Double
    ): ACI318FlexureResult {
        val fc = max(1.0, concrete.fckMpa)
        val fy = max(1.0, steel.fykMpa)
        val b = max(1.0, widthMm)
        val d = max(1.0, effectiveDepthMm)
        val beta1 = beta1Factor(fc)

        val muNmm = max(0.0, factoredMomentKnM) * 1_000_000.0

        // حساب مساحة الحديد المطلوبة تقريباً باستخدام ذراع عزم أولي 0.9 * d ثم التحسين التكراري
        var asReq = muNmm / (phiFlexure * fy * 0.9 * d)
        var cMm = 0.0
        for (i in 0..4) {
            val aMm = (asReq * fy) / (0.85 * fc * b)
            cMm = aMm / beta1
            val zMm = max(0.5 * d, d - aMm / 2.0)
            asReq = muNmm / (phiFlexure * fy * zMm)
        }

        val finalCMm = ((asReq * fy) / (0.85 * fc * b)) / beta1
        val steelStrain = if (finalCMm > 0.0) 0.003 * ((d - finalCMm) / finalCMm) else 0.005
        val isTensionControlled = steelStrain >= 0.005

        // ضبط معامل التخفيض phi إذا كان الانفعال بين 0.002 و 0.005
        val effectivePhi = when {
            steelStrain >= 0.005 -> phiFlexure
            steelStrain <= 0.002 -> 0.65
            else -> min(phiFlexure, 0.65 + (steelStrain - 0.002) * (250.0 / 3.0))
        }

        val asMin = minimumTensionSteelAreaMm2(fc, fy, b, d)
        val asFinal = max(asReq, asMin)

        return ACI318FlexureResult(
            beta1 = beta1,
            phiFactor = effectivePhi,
            neutralAxisCMm = finalCMm,
            requiredTensionSteelMm2 = asReq,
            minTensionSteelMm2 = asMin,
            finalTensionSteelMm2 = asFinal,
            isTensionControlled = isTensionControlled
        )
    }

    /**
     * مقاومة القص للخرسانة Vc للأعضاء غير المعرضة لشد محوري كبير وفق ACI 318
     * lambda: معامل خفة وزن الخرسانة (1.0 للخرسانة العادية)
     * factoredShearKn: قوة القص التصميمية Vu بوحدة kN
     */
    fun checkShear(
        concrete: ConcreteClass,
        factoredShearKn: Double,
        widthMm: Double,
        effectiveDepthMm: Double,
        lambdaFactor: Double = 1.0
    ): ACI318ShearResult {
        val fc = max(1.0, concrete.fckMpa)
        val bw = max(1.0, widthMm)
        val d = max(1.0, effectiveDepthMm)
        val lambda = max(0.75, min(1.0, lambdaFactor))

        // Vc = 0.17 * lambda * sqrt(fc') * bw * d (بالنيوتن ثم التحويل إلى kN)
        val vcKn = (0.17 * lambda * sqrt(fc) * bw * d) / 1000.0
        val phiVcKn = phiShear * vcKn
        val stirrupsRequired = factoredShearKn > (0.5 * phiVcKn)

        return ACI318ShearResult(
            phiFactor = phiShear,
            concreteShearVcKn = vcKn,
            designShearCapacityPhiVcKn = phiVcKn,
            isShearStirrupsRequired = stirrupsRequired
        )
    }

    /**
     * معاملات الأحمال الأساسية في ASCE 7 (1.2D + 1.6L)
     */
    fun ultimateLoadFactorDead(): Double = 1.2
    fun ultimateLoadFactorLive(): Double = 1.6
}
