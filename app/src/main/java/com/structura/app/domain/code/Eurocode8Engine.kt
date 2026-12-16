package com.structura.app.domain.code

import com.structura.app.core.constants.EurocodeConstants
import kotlin.math.abs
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

enum class StructuralSystemType(val ctFactor: Double) {
    MOMENT_RESISTING_STEEL_FRAME(0.085),     // إطارات معدنية مقاومة للعزوم
    MOMENT_RESISTING_RC_FRAME(0.075),        // إطارات خرسانية مسلحة مقاومة للعزوم
    ECCENTRICALLY_BRACED_STEEL_FRAME(0.075), // إطارات معدنية مكتفة لا مركزياً
    OTHER_STRUCTURES(0.050)                  // جدران قص أو أنظمة أخرى
}

enum class NonStructuralInfillType(val driftLimitRatio: Double) {
    BRITTLE_INFILL(0.005),  // قواطع هشة ملتصقة بالهيكل (0.005 * h)
    DUCTILE_INFILL(0.0075), // قواطع مطاوعة (0.0075 * h)
    ISOLATED_INFILL(0.010)  // قواطع معزولة لا تتداخل مع تشوه الهيكل (0.010 * h)
}

data class SoilParameters(
    val groundType: GroundType,
    val sFactor: Double,
    val tbSec: Double,
    val tcSec: Double,
    val tdSec: Double
)

data class StorySeismicInput(
    val storyNumber: Int,
    val elevationMeters: Double,     // الارتفاع الكلي zi من منسوب التأسيس (m)
    val storyHeightMeters: Double,   // ارتفاع الطابق الصافي hi (m)
    val seismicMassTons: Double,     // الكتلة الزلزالية للطابق mi (ton)
    val elasticDisplacementMm: Double = 0.0 // الإزاحة المرنة الناتجة من التحليل de (mm)
)

data class StorySeismicResult(
    val storyNumber: Int,
    val lateralForceKn: Double,          // القوة الجانبية للطابق Fi (kN)
    val cumulativeStoryShearKn: Double,  // قص الطابق التراكمي Vi (kN)
    val overturningMomentKnM: Double,    // عزم الانقلاب عند قاعدة الطابق (kN.m)
    val designDisplacementMm: Double,    // الإزاحة التصميمية ds = qd * de (mm)
    val interstoryDriftMm: Double,       // الإزاحة النسبية بين الطوابق dr (mm)
    val allowableDriftMm: Double,        // الحد الأقصى المسموح به للإزاحة النسبية (mm)
    val isDriftSafe: Boolean             // هل الطابق يحقق اشتراطات حد الضرر SLS؟
)

class Eurocode8Engine {

    fun behaviorFactor(ductilityClass: DuctilityClass): Double = when (ductilityClass) {
        DuctilityClass.DCL -> EurocodeConstants.Q_FACTOR_DCL
        DuctilityClass.DCM -> EurocodeConstants.Q_FACTOR_DCM_FRAME
        DuctilityClass.DCH -> EurocodeConstants.Q_FACTOR_DCH_FRAME
    }

    /**
     * تقدير الزمن الدوري الأساسي التقريبي للمبنى T1 (ثانية) وفق EN 1998-1 (4.3.3.2.2)
     * totalHeightMeters: الارتفاع الكلي للمبنى من منسوب التأسيس H (m)
     */
    fun approximateFundamentalPeriod(
        totalHeightMeters: Double,
        systemType: StructuralSystemType = StructuralSystemType.MOMENT_RESISTING_RC_FRAME
    ): Double {
        val h = max(0.0, totalHeightMeters)
        return systemType.ctFactor * h.pow(0.75)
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
        val beta = 0.20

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
     * حساب قوة قص القاعدة المكافئة Fb (بوحدة kN إذا كانت الكتلة بالـ ton و Sd بـ m/s^2)
     */
    fun baseShearForce(
        effectiveMassTons: Double,
        sdMs2: Double,
        lambdaFactor: Double = 0.85
    ): Double = max(0.0, effectiveMassTons) * max(0.0, sdMs2) * lambdaFactor

    /**
     * توزيع قوة قص القاعدة Fb على الطوابق وحساب القص التراكمي وفحص الإزاحة النسبية (Drift)
     * reductionFactorNu: معامل التخفيض لحالة حد الضرر SLS (غالباً 0.4 للمباني المهمة و 0.5 للمباني العادية)
     */
    fun distributeForcesAndCheckDrift(
        baseShearKn: Double,
        stories: List<StorySeismicInput>,
        ductilityClass: DuctilityClass = DuctilityClass.DCM,
        infillType: NonStructuralInfillType = NonStructuralInfillType.BRITTLE_INFILL,
        reductionFactorNu: Double = 0.5
    ): List<StorySeismicResult> {
        if (stories.isEmpty()) return emptyList()

        // ترتيب الطوابق تصاعدياً حسب رقم الطابق أو الارتفاع
        val sortedStories = stories.sortedBy { it.elevationMeters }
        val sumMz = sortedStories.sumOf { max(0.0, it.seismicMassTons) * max(0.0, it.elevationMeters) }
        val qd = behaviorFactor(ductilityClass)

        // حساب القوى الجانبية Fi لكل طابق
        val forces = sortedStories.map { story ->
            if (sumMz > 0.0) {
                baseShearKn * (max(0.0, story.seismicMassTons) * max(0.0, story.elevationMeters)) / sumMz
            } else {
                baseShearKn / sortedStories.size
            }
        }

        val results = MutableList<StorySeismicResult?>(sortedStories.size) { null }
        var cumulativeShear = 0.0

        // الحساب من أعلى طابق إلى الأسفل لتجميع القص التراكمي وعزم الانقلاب
        for (i in sortedStories.indices.reversed()) {
            val currentStory = sortedStories[i]
            val fi = forces[i]
            cumulativeShear += fi

            // حساب عزم الانقلاب عند قاعدة الطابق الحالي نتيجة قوى الطوابق الأعلى
            val baseElevation = currentStory.elevationMeters - currentStory.storyHeightMeters
            var overturningMoment = 0.0
            for (j in i until sortedStories.size) {
                val leverArm = max(0.0, sortedStories[j].elevationMeters - baseElevation)
                overturningMoment += forces[j] * leverArm
            }

            // حساب الإزاحة التصميمية ds والإزاحة النسبية dr
            val dsCurrent = qd * currentStory.elasticDisplacementMm
            val dsBelow = if (i > 0) qd * sortedStories[i - 1].elasticDisplacementMm else 0.0
            val dr = abs(dsCurrent - dsBelow)

            // معادلة EN 1998-1 (4.4.3.2): dr * nu <= limit_ratio * h
            val hMm = max(1.0, currentStory.storyHeightMeters * 1000.0)
            val allowableDr = (infillType.driftLimitRatio * hMm) / max(0.1, reductionFactorNu)
            val isSafe = dr <= allowableDr

            results[i] = StorySeismicResult(
                storyNumber = currentStory.storyNumber,
                lateralForceKn = fi,
                cumulativeStoryShearKn = cumulativeShear,
                overturningMomentKnM = overturningMoment,
                designDisplacementMm = dsCurrent,
                interstoryDriftMm = dr,
                allowableDriftMm = allowableDr,
                isDriftSafe = isSafe
            )
        }

        return results.filterNotNull()
    }
}
