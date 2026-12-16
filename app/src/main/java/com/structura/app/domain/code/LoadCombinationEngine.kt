package com.structura.app.domain.code

import com.structura.app.core.constants.EurocodeConstants
import com.structura.app.domain.model.LoadCategory
import com.structura.app.domain.model.LoadPattern

data class LoadComponent(
    val pattern: LoadPattern,
    val factor: Double
)

data class LoadCombination(
    val name: String,
    val combinationType: CombinationType,
    val components: List<LoadComponent>
)

enum class CombinationType {
    ULS_FUNDAMENTAL, // حالة الحدية القصوى الأساسية (EN 1990 - Eq 6.10)
    SLS_CHARACTERISTIC, // حالة الحدية التشغيلية المميزة
    SEISMIC // التركيبة الزلزالية (EN 1990 - Eq 6.12b / EN 1998-1)
}

class LoadCombinationEngine(
    private val gammaGSup: Double = EurocodeConstants.GAMMA_G_SUP_DEFAULT,
    private val gammaGInf: Double = EurocodeConstants.GAMMA_G_INF_DEFAULT,
    private val gammaQ: Double = EurocodeConstants.GAMMA_Q_DEFAULT
) {

    /**
     * توليد تراكيب أحمال أساسية لـ ULS و SLS والزلازل من قائمة حالات الأحمال المعرفة
     * psi2Live: معامل القيمة شبه الدائمة للأحمال الحية (مثال: 0.3 للمباني السكنية والمكاتب)
     * psi0Wind: معامل التوافق للرياح (مثال: 0.6)
     */
    fun generateCombinations(
        patterns: List<LoadPattern>,
        psi2Live: Double = 0.30,
        psi0Wind: Double = 0.60,
        includeSeismic: Boolean = true
    ): List<LoadCombination> {
        val combinations = mutableListOf<LoadCombination>()

        val deadPatterns = patterns.filter { it.category == LoadCategory.DEAD }
        val livePatterns = patterns.filter { it.category == LoadCategory.LIVE }
        val windPatterns = patterns.filter { it.category == LoadCategory.WIND }
        val seismicPatterns = patterns.filter { it.category == LoadCategory.SEISMIC }

        // 1. ULS - حمل ميت مرتفع + حمل حي كامل
        if (deadPatterns.isNotEmpty() || livePatterns.isNotEmpty()) {
            val comps = buildList {
                deadPatterns.forEach { add(LoadComponent(it, gammaGSup)) }
                livePatterns.forEach { add(LoadComponent(it, gammaQ)) }
            }
            combinations.add(LoadCombination("ULS_1.35G_1.5Q", CombinationType.ULS_FUNDAMENTAL, comps))
        }

        // 2. ULS - حمل ميت منخفض (حالة الانقلاب أو تقليل تأثير الوزن الميت) + حمل حي كامل
        if (deadPatterns.isNotEmpty() && livePatterns.isNotEmpty()) {
            val comps = buildList {
                deadPatterns.forEach { add(LoadComponent(it, gammaGInf)) }
                livePatterns.forEach { add(LoadComponent(it, gammaQ)) }
            }
            combinations.add(LoadCombination("ULS_1.0G_1.5Q", CombinationType.ULS_FUNDAMENTAL, comps))
        }

        // 3. ULS - حمل ميت مرتفع + حمل حي مصاحب + رياح رئيسية
        if (deadPatterns.isNotEmpty() && windPatterns.isNotEmpty()) {
            val comps = buildList {
                deadPatterns.forEach { add(LoadComponent(it, gammaGSup)) }
                livePatterns.forEach { add(LoadComponent(it, gammaQ * psi2Live)) }
                windPatterns.forEach { add(LoadComponent(it, gammaQ)) }
            }
            combinations.add(LoadCombination("ULS_1.35G_W_psiQ", CombinationType.ULS_FUNDAMENTAL, comps))
        }

        // 4. SLS - تشغيلية مميزة (1.0 G + 1.0 Q)
        if (deadPatterns.isNotEmpty() || livePatterns.isNotEmpty()) {
            val comps = buildList {
                deadPatterns.forEach { add(LoadComponent(it, 1.0)) }
                livePatterns.forEach { add(LoadComponent(it, 1.0)) }
            }
            combinations.add(LoadCombination("SLS_1.0G_1.0Q", CombinationType.SLS_CHARACTERISTIC, comps))
        }

        // 5. تركيبات الزلازل (G + psi2*Q +/- E)
        if (includeSeismic && seismicPatterns.isNotEmpty()) {
            seismicPatterns.forEach { eqPattern ->
                val plusEq = buildList {
                    deadPatterns.forEach { add(LoadComponent(it, 1.0)) }
                    livePatterns.forEach { add(LoadComponent(it, psi2Live)) }
                    windPatterns.forEach { add(LoadComponent(it, 0.0)) }
                    add(LoadComponent(eqPattern, 1.0))
                }
                combinations.add(LoadCombination("EQ_POS_${eqPattern.name}", CombinationType.SEISMIC, plusEq))

                val minusEq = buildList {
                    deadPatterns.forEach { add(LoadComponent(it, 1.0)) }
                    livePatterns.forEach { add(LoadComponent(it, psi2Live)) }
                    windPatterns.forEach { add(LoadComponent(it, 0.0)) }
                    add(LoadComponent(eqPattern, -1.0))
                }
                combinations.add(LoadCombination("EQ_NEG_${eqPattern.name}", CombinationType.SEISMIC, minusEq))
            }
        }

        return combinations
    }
}
