package com.structura.app.domain.code

import com.structura.app.core.constants.EurocodeConstants
import com.structura.app.domain.model.ConcreteClass
import com.structura.app.domain.model.SteelGrade
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class FlexuralDesignResult(
    val kFactor: Double,
    val zMm: Double,
    val isCompressionReinforcementRequired: Boolean,
    val requiredTensionSteelMm2: Double,
    val minTensionSteelMm2: Double,
    val finalTensionSteelMm2: Double
)

data class ShearDesignResult(
    val vRdC_Kn: Double,
    val isShearLinksRequired: Boolean,
    val vRdMax_Kn: Double
)

class Eurocode2Engine(
    private val gammaC: Double = EurocodeConstants.GAMMA_C_DEFAULT,
    private val gammaS: Double = EurocodeConstants.GAMMA_S_DEFAULT
) {
    /**
     * المقاومة التصميمية للخرسانة fcd بوحدة (MPa)
     */
    fun designConcreteStrength(concrete: ConcreteClass): Double =
        (0.85 * concrete.fckMpa) / gammaC

    /**
     * إجهاد الخضوع التصميمي لحديد التسليح fyd بوحدة (MPa)
     */
    fun designSteelYieldStrength(steel: SteelGrade): Double =
        steel.fykMpa / gammaS

    /**
     * مقاومة الشد المحورية المتوسطة للخرسانة fctm بوحدة (MPa) حسب EN 1992-1-1
     */
    fun meanTensileStrength(concrete: ConcreteClass): Double =
        if (concrete.fckMpa <= 50.0) {
            0.30 * concrete.fckMpa.pow(2.0 / 3.0)
        } else {
            2.12 * kotlin.math.ln(1.0 + (concrete.fckMpa + 8.0) / 10.0)
        }

    /**
     * الحد الأدنى لمساحة حديد التسليح الطولي As,min بوحدة (mm^2)
     */
    fun minimumTensionSteelAreaMm2(
        concrete: ConcreteClass,
        steel: SteelGrade,
        widthMm: Double,
        effectiveDepthMm: Double
    ): Double {
        val fctm = meanTensileStrength(concrete)
        val fyk = max(1.0, steel.fykMpa)
        val ratioByStrength = 0.26 * (fctm / fyk) * widthMm * effectiveDepthMm
        val ratioByCodeMin = 0.0013 * widthMm * effectiveDepthMm
        return max(ratioByStrength, ratioByCodeMin)
    }

    /**
     * تصميم قطاع مستطيلي للانحناء (مقاومة عزم تصميمي MEd بوحدة kN.m، والأبعاد بالـ mm)
     * ملاحظة: يُفترض عدم إعادة توزيع للعزوم (k_limit = 0.167 للمقاطع حتى C50/60)
     */
    fun designRectangularFlexure(
        concrete: ConcreteClass,
        steel: SteelGrade,
        momentKnM: Double,
        widthMm: Double,
        effectiveDepthMm: Double,
        kLimit: Double = 0.167
    ): FlexuralDesignResult {
        val fcd = max(0.1, designConcreteStrength(concrete))
        val fyd = max(0.1, designSteelYieldStrength(steel))
        val b = max(1.0, widthMm)
        val d = max(1.0, effectiveDepthMm)

        // تحويل العزم من kN.m إلى N.mm: (kN.m * 10^6)
        val mEdNmm = max(0.0, momentKnM) * 1_000_000.0
        val k = mEdNmm / (b * d.pow(2) * fcd)

        val needsCompressionSteel = k > kLimit
        val effectiveK = min(k, kLimit)

        // ذراع العزم الداخلي z <= 0.95 * d
        val leverArmFactor = min(0.95, 0.5 + sqrt(max(0.0, 0.25 - effectiveK / 1.134)))
        val z = leverArmFactor * d

        val asReq = mEdNmm / (fyd * max(1.0, z))
        val asMin = minimumTensionSteelAreaMm2(concrete, steel, b, d)
        val asFinal = max(asReq, asMin)

        return FlexuralDesignResult(
            kFactor = k,
            zMm = z,
            isCompressionReinforcementRequired = needsCompressionSteel,
            requiredTensionSteelMm2 = asReq,
            minTensionSteelMm2 = asMin,
            finalTensionSteelMm2 = asFinal
        )
    }

    /**
     * فحص القص للأعضاء بدون تسليح قص VRd,c وتقدير الحد الأقصى للقص VRd,max بوحدة (kN)
     */
    fun checkShearResistance(
        concrete: ConcreteClass,
        widthMm: Double,
        effectiveDepthMm: Double,
        tensionSteelAreaMm2: Double,
        axialForceKn: Double = 0.0
    ): ShearDesignResult {
        val b = max(1.0, widthMm)
        val d = max(1.0, effectiveDepthMm)
        val fck = max(1.0, concrete.fckMpa)
        val fcd = designConcreteStrength(concrete)

        // معامل الحجم k = 1 + sqrt(200 / d) <= 2.0 (مع d بالـ mm)
        val kSize = min(2.0, 1.0 + sqrt(200.0 / d))

        // نسبة التسليح الطولي rho_l = As / (bw * d) <= 0.02
        val rhoL = min(0.02, max(0.0, tensionSteelAreaMm2) / (b * d))

        // إجهاد الضغط المحوري sigma_cp = NEd / Ac (MPa) مع NEd بالـ kN
        val areaMm2 = b * d
        val sigmaCpMpa = min(0.2 * fcd, max(0.0, (axialForceKn * 1000.0) / areaMm2))

        val vMinMpa = 0.035 * kSize.pow(1.5) * sqrt(fck)
        val vRdC_N = max(
            0.12 * kSize * (100.0 * rhoL * fck).pow(1.0 / 3.0) + 0.15 * sigmaCpMpa,
            vMinMpa + 0.15 * sigmaCpMpa
        ) * b * d

        // تقدير تقريبي للحد الأقصى للقص VRd,max عند زاوية ضغط cot(theta) = 2.5 و nu1 ~ 0.6*(1 - fck/250)
        val nu1 = 0.6 * (1.0 - fck / 250.0)
        val zApprox = 0.9 * d
        val vRdMax_N = (0.36 * b * zApprox * nu1 * fcd) // مكافئ 1/(cot(theta)+tan(theta)) عند theta ~ 21.8 deg

        return ShearDesignResult(
            vRdC_Kn = vRdC_N / 1000.0,
            isShearLinksRequired = false, // يُقارن مع VEd في طبقة التحقق
            vRdMax_Kn = vRdMax_N / 1000.0
        )
    }
}
