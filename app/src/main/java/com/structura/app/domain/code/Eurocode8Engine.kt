package com.structura.app.domain.code

import com.structura.app.core.constants.EurocodeConstants
import kotlin.math.max
import kotlin.math.pow

enum class GroundType {
    A, B, C, D, E
}

enum class DuctilityClass {
    DCL, // مطاوعة منخفضة
    DCM, // مطاوعة متوسطة
    DCH  // مطاوعة عالية
}

data class SoilParameters(
    val groundType: GroundType,
    val sFactor: Double,
    val tbSec: Double,
    val tcSec: Double,
    val tdSec: Double
)

class Eurocode8Engine {

    fun behaviorFactor(ductilityClass: DuctilityClass): Double = when (ductilityClass) {
        DuctilityClass.DCL -> EurocodeConstants.Q_FACTOR_DCL
        DuctilityClass.DCM -> EurocodeConstants.Q_FACTOR_DCM_FRAME
        DuctilityClass.DCH -> EurocodeConstants.Q_FACTOR_DCH_FRAME
    }

    fun soilParameters(groundType: GroundType): SoilParameters = when (groundType) {
        GroundType.A -> SoilParameters(groundType, sFactor = 1.00, tbSec = 0.15, tcSec = 0.40, tdSec = 2.00)
        GroundType.B -> SoilParameters(groundType, sFactor = 1.20, tbSec = 0.15, tcSec = 0.50, tdSec = 2.00)
        GroundType.C -> SoilParameters(groundType, sFactor = 1.15, tbSec = 0.20, tcSec = 0.60, tdSec = 2.00)
        GroundType.D -> SoilParameters(groundType, sFactor = 1.35, tbSec = 0.20, tcSec = 0.80, tdSec = 2.00)
        GroundType.E -> SoilParameters(groundType, sFactor = 1.40, tbSec = 0.15, tcSec = 0.50, tdSec = 2.00)
    }

    /**
     * طيف الاستجابة التصميمي الأفقي Sd(T) مضروباً في عجلة الجاذبية g (النتيجة بوحدة m/s^2)
     * agR: التسارع الأرضي المرجعي (m/s^2)
     * importanceFactor: معامل الأهمية (gamma_I)
     * periodSec: الزمن الدوري الأساسي T (ثانية)
     */
    fun designSpectrumAcceleration(
        agR: Double,
        importanceFactor: Double = 1.0,
        groundType: GroundType = GroundType.B,
        ductilityClass: DuctilityClass = DuctilityClass.DCM,
        periodSec: Double,
        gravityMs2: Double = 9.81
    ): Double {
        val ag = agR * importanceFactor
        val soil = soilParameters(groundType)
        val q = behaviorFactor(ductilityClass)
        val beta = 0.20 // الحد الأدنى لمعامل الطيف الأفقي في EN 1998-1

        val t = max(0.0, periodSec)
        val sdOverG = when {
            t <= soil.tbSec -> {
                val safeTb = max(0.01, soil.tbSec)
                ag / gravityMs2 * soil.sFactor * (2.0 / 3.0 + (t / safeTb) * (2.5 / q - 2.0 / 3.0))
            }
            t <= soil.tcSec -> {
                ag / gravityMs2 * soil.sFactor * (2.5 / q)
            }
            t <= soil.tdSec -> {
                val safeTc = max(0.01, soil.tcSec)
                max(ag / gravityMs2 * soil.sFactor * (2.5 / q) * (safeTc / t), beta * (ag / gravityMs2))
            }
            else -> {
                val safeTc = max(0.01, soil.tcSec)
                val safeTd = max(0.01, soil.tdSec)
                max(ag / gravityMs2 * soil.sFactor * (2.5 / q) * (safeTc * safeTd / t.pow(2)), beta * (ag / gravityMs2))
            }
        }
        return sdOverG * gravityMs2
    }

    /**
     * حساب قوة قص القاعدة المكافئة Fb (بنفس وحدة الكتلة * عجلة، مثل kN إذا كانت الكتلة بالـ t و Sd بـ m/s^2)
     * effectiveMass: الكتلة الفعالة للمبنى (مثال: طن t أو كجم kg)
     * lambdaFactor: معامل الكتلة الفعالة (غالباً 0.85 إذا كان عدد الطوابق >= 3 و T1 <= 2*Tc)
     */
    fun baseShearForce(
        effectiveMass: Double,
        sdMs2: Double,
        lambdaFactor: Double = 0.85
    ): Double = effectiveMass * sdMs2 * lambdaFactor
}
