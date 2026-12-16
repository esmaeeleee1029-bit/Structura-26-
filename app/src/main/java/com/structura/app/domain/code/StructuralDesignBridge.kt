package com.structura.app.domain.code

import com.structura.app.domain.analysis.BeamAnalysisResult
import com.structura.app.domain.analysis.ColumnAnalysisResult
import com.structura.app.domain.model.ConcreteClass
import com.structura.app.domain.model.SteelGrade

enum class DesignCodeStandard {
    EUROCODE_2,
    BS_8110,
    ACI_318
}

data class BeamSpanDesignSummary(
    val spanIndex: Int,
    val codeUsed: DesignCodeStandard,
    val governingMomentKnM: Double,
    val governingShearKn: Double,
    val requiredTensionSteelMm2: Double,
    val minTensionSteelMm2: Double,
    val finalTensionSteelMm2: Double,
    val needsCompressionSteelOrStirrups: Boolean,
    val notes: String
)

data class ColumnDesignSummary(
    val codeUsed: DesignCodeStandard,
    val designAxialKn: Double,
    val designMomentKnM: Double,
    val isSlender: Boolean,
    val slendernessRatio: Double,
    val momentMagnifier: Double,
    val governingFlexuralSteelMm2: Double,
    val notes: String
)

class StructuralDesignBridge(
    private val eurocode2: Eurocode2Engine = Eurocode2Engine(),
    private val bs8110: BS8110Engine = BS8110Engine(),
    private val aci318: ACI318Engine = ACI318Engine()
) {

    /**
     * تصميم كل بحر من بحور الكمرة بناءً على نتائج التحليل الإنشائي والكود المختار
     */
    fun designBeamFromAnalysis(
        code: DesignCodeStandard,
        analysis: BeamAnalysisResult,
        concrete: ConcreteClass,
        steel: SteelGrade,
        widthMm: Double,
        effectiveDepthMm: Double
    ): List<BeamSpanDesignSummary> {
        return analysis.spanResults.map { span ->
            val mGov = span.maxAbsMomentKnM
            val vGov = span.maxAbsShearKn

            when (code) {
                DesignCodeStandard.EUROCODE_2 -> {
                    val flex = eurocode2.designRectangularFlexure(
                        concrete = concrete,
                        steel = steel,
                        momentKnM = mGov,
                        widthMm = widthMm,
                        effectiveDepthMm = effectiveDepthMm
                    )
                    val shear = eurocode2.checkShearResistance(
                        concrete = concrete,
                        widthMm = widthMm,
                        effectiveDepthMm = effectiveDepthMm,
                        tensionSteelAreaMm2 = flex.finalTensionSteelMm2
                    )
                    BeamSpanDesignSummary(
                        spanIndex = span.spanIndex,
                        codeUsed = code,
                        governingMomentKnM = mGov,
                        governingShearKn = vGov,
                        requiredTensionSteelMm2 = flex.requiredTensionSteelMm2,
                        minTensionSteelMm2 = flex.minTensionSteelMm2,
                        finalTensionSteelMm2 = flex.finalTensionSteelMm2,
                        needsCompressionSteelOrStirrups = flex.isCompressionReinforcementRequired || (vGov > shear.vRdC_Kn),
                        notes = "EC2: z=${"%.1f".format(flex.zMm)}mm, VRd,c=${"%.1f".format(shear.vRdC_Kn)}kN"
                    )
                }

                DesignCodeStandard.BS_8110 -> {
                    val flex = bs8110.designRectangularFlexure(
                        concrete = concrete,
                        steel = steel,
                        momentKnM = mGov,
                        widthMm = widthMm,
                        effectiveDepthMm = effectiveDepthMm
                    )
                    val shear = bs8110.checkShear(
                        concrete = concrete,
                        steel = steel,
                        shearForceKn = vGov,
                        widthMm = widthMm,
                        effectiveDepthMm = effectiveDepthMm,
                        tensionSteelAreaMm2 = flex.finalTensionSteelMm2
                    )
                    BeamSpanDesignSummary(
                        spanIndex = span.spanIndex,
                        codeUsed = code,
                        governingMomentKnM = mGov,
                        governingShearKn = vGov,
                        requiredTensionSteelMm2 = flex.requiredTensionSteelMm2,
                        minTensionSteelMm2 = flex.minTensionSteelMm2,
                        finalTensionSteelMm2 = flex.finalTensionSteelMm2,
                        needsCompressionSteelOrStirrups = flex.isCompressionSteelRequired || shear.isShearLinksRequired,
                        notes = "BS8110: K=${"%.3f".format(flex.kValue)}, vc=${"%.2f".format(shear.concreteShearStressVcMPa)}MPa"
                    )
                }

                DesignCodeStandard.ACI_318 -> {
                    val flex = aci318.designRectangularFlexure(
                        concrete = concrete,
                        steel = steel,
                        factoredMomentKnM = mGov,
                        widthMm = widthMm,
                        effectiveDepthMm = effectiveDepthMm
                    )
                    val shear = aci318.checkShear(
                        concrete = concrete,
                        factoredShearKn = vGov,
                        widthMm = widthMm,
                        effectiveDepthMm = effectiveDepthMm
                    )
                    BeamSpanDesignSummary(
                        spanIndex = span.spanIndex,
                        codeUsed = code,
                        governingMomentKnM = mGov,
                        governingShearKn = vGov,
                        requiredTensionSteelMm2 = flex.requiredTensionSteelMm2,
                        minTensionSteelMm2 = flex.minTensionSteelMm2,
                        finalTensionSteelMm2 = flex.finalTensionSteelMm2,
                        needsCompressionSteelOrStirrups = !flex.isTensionControlled || shear.isShearStirrupsRequired,
                        notes = "ACI318: phi=${"%.2f".format(flex.phiFactor)}, phiVc=${"%.1f".format(shear.designShearCapacityPhiVcKn)}kN"
                    )
                }
            }
        }
    }

    /**
     * تقدير تسليح الانحناء للعمود بالاعتماد على العزم المكبّر الناتج من تحليل العمود
     */
    fun designColumnFlexureFromAnalysis(
        code: DesignCodeStandard,
        columnAnalysis: ColumnAnalysisResult,
        concrete: ConcreteClass,
        steel: SteelGrade,
        widthMm: Double,
        effectiveDepthMm: Double
    ): ColumnDesignSummary {
        val mDesign = columnAnalysis.designMomentKnM
        val nDesign = columnAnalysis.designAxialKn

        return when (code) {
            DesignCodeStandard.EUROCODE_2 -> {
                val flex = eurocode2.designRectangularFlexure(concrete, steel, mDesign, widthMm, effectiveDepthMm)
                ColumnDesignSummary(
                    codeUsed = code,
                    designAxialKn = nDesign,
                    designMomentKnM = mDesign,
                    isSlender = columnAnalysis.isSlender,
                    slendernessRatio = columnAnalysis.slendernessRatio,
                    momentMagnifier = columnAnalysis.momentMagnifier,
                    governingFlexuralSteelMm2 = flex.finalTensionSteelMm2,
                    notes = "EC2 flexural proxy (axial N=${"%.1f".format(nDesign)}kN)"
                )
            }

            DesignCodeStandard.BS_8110 -> {
                val flex = bs8110.designRectangularFlexure(concrete, steel, mDesign, widthMm, effectiveDepthMm)
                ColumnDesignSummary(
                    codeUsed = code,
                    designAxialKn = nDesign,
                    designMomentKnM = mDesign,
                    isSlender = columnAnalysis.isSlender,
                    slendernessRatio = columnAnalysis.slendernessRatio,
                    momentMagnifier = columnAnalysis.momentMagnifier,
                    governingFlexuralSteelMm2 = flex.finalTensionSteelMm2,
                    notes = "BS8110 flexural proxy (axial N=${"%.1f".format(nDesign)}kN)"
                )
            }

            DesignCodeStandard.ACI_318 -> {
                val flex = aci318.designRectangularFlexure(concrete, steel, mDesign, widthMm, effectiveDepthMm)
                ColumnDesignSummary(
                    codeUsed = code,
                    designAxialKn = nDesign,
                    designMomentKnM = mDesign,
                    isSlender = columnAnalysis.isSlender,
                    slendernessRatio = columnAnalysis.slendernessRatio,
                    momentMagnifier = columnAnalysis.momentMagnifier,
                    governingFlexuralSteelMm2 = flex.finalTensionSteelMm2,
                    notes = "ACI318 flexural proxy (axial N=${"%.1f".format(nDesign)}kN)"
                )
            }
        }
    }
}
