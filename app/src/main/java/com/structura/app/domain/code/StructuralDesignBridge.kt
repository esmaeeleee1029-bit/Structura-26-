package com.structura.app.domain.code

import com.structura.app.domain.analysis.BeamAnalysisResult
import com.structura.app.domain.analysis.ColumnAnalysisResult
import com.structura.app.domain.analysis.FootingAnalysisResult
import com.structura.app.domain.analysis.SlabAnalysisResult
import com.structura.app.domain.model.ConcreteClass
import com.structura.app.domain.model.SteelGrade
import kotlin.math.max
import kotlin.math.pow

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

data class SlabDesignSummary(
    val codeUsed: DesignCodeStandard,
    val slabThicknessMm: Double,
    val shortDirectionSteelMm2PerM: Double,
    val longDirectionSteelMm2PerM: Double,
    val notes: String
)

data class FootingDesignSummary(
    val codeUsed: DesignCodeStandard,
    val footingThicknessMm: Double,
    val longitudinalSteelMm2: Double,
    val transverseSteelMm2: Double,
    val isSafeOverall: Boolean,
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
                        needsCompressionSteelOrStirrups = flex.isCompressionReinforcementRequired || shear.isShearLinksRequired,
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

    /**
     * تصميم تسليح البلاطة لكل متر عرض (mm^2/m) وفق الكود المختار
     */
    fun designSlabFromAnalysis(
        code: DesignCodeStandard,
        slabAnalysis: SlabAnalysisResult,
        concrete: ConcreteClass,
        steel: SteelGrade,
        factoredLoadKnPerM2: Double,
        shortSpanMeters: Double,
        coverMm: Double = 25.0
    ): SlabDesignSummary {
        val hMm = max(100.0, slabAnalysis.suggestedMinThicknessMm)
        val dMm = max(60.0, hMm - coverMm - 8.0)
        val lShort = max(0.5, shortSpanMeters)
        val wU = max(0.0, factoredLoadKnPerM2)

        val mShortKnM = slabAnalysis.shortSpanMomentFactor * wU * lShort.pow(2)
        val mLongKnM = slabAnalysis.longSpanMomentFactor * wU * lShort.pow(2)

        val asShort = flexAreaForStripMeter(code, concrete, steel, mShortKnM, dMm)
        val asLong = if (slabAnalysis.longSpanMomentFactor > 0.0) {
            flexAreaForStripMeter(code, concrete, steel, mLongKnM, max(50.0, dMm - 10.0))
        } else {
            minSteelForStripMeter(code, concrete, steel, hMm, dMm)
        }

        return SlabDesignSummary(
            codeUsed = code,
            slabThicknessMm = hMm,
            shortDirectionSteelMm2PerM = asShort,
            longDirectionSteelMm2PerM = asLong,
            notes = "${slabAnalysis.slabType.arabicName} (h=${"%.0f".format(hMm)}mm)"
        )
    }

    /**
     * تصميم تسليح قاعدة منفصلة في الاتجاهين الطولي والعرضي وفق الكود المختار
     */
    fun designFootingFromAnalysis(
        code: DesignCodeStandard,
        footingAnalysis: FootingAnalysisResult,
        concrete: ConcreteClass,
        steel: SteelGrade,
        footingThicknessMm: Double,
        columnWidthMm: Double,
        columnDepthMm: Double,
        coverMm: Double = 50.0
    ): FootingDesignSummary {
        val hMm = max(250.0, footingThicknessMm)
        val dMm = max(150.0, hMm - coverMm - 16.0)
        val lM = max(0.5, footingAnalysis.providedLengthM)
        val wM = max(0.5, footingAnalysis.providedWidthM)
        val cColL = max(0.15, columnDepthMm / 1000.0)
        val cColW = max(0.15, columnWidthMm / 1000.0)

        val cantileverL = max(0.0, (lM - cColL) / 2.0)
        val cantileverW = max(0.0, (wM - cColW) / 2.0)
        val qMax = max(0.0, footingAnalysis.maxSoilPressureKpa)

        // عزم الكابولي للقاعدة لكل متر عرض ثم ضربه في عرض القاعدة المقابل
        val mxKnM = (qMax * cantileverL.pow(2) / 2.0) * wM
        val myKnM = (qMax * cantileverW.pow(2) / 2.0) * lM

        val asLong = flexAreaForWidthMm(code, concrete, steel, mxKnM, widthMm = wM * 1000.0, dMm = dMm)
        val asTrans = flexAreaForWidthMm(code, concrete, steel, myKnM, widthMm = lM * 1000.0, dMm = dMm)

        val isOverallSafe = footingAnalysis.isSoilBearingSafe

        return FootingDesignSummary(
            codeUsed = code,
            footingThicknessMm = hMm,
            longitudinalSteelMm2 = asLong,
            transverseSteelMm2 = asTrans,
            isSafeOverall = isOverallSafe,
            notes = if (isOverallSafe) "إجهاد التربة محقق" else "تحذير: تجاوز قدرة تحمل التربة"
        )
    }

    private fun flexAreaForStripMeter(
        code: DesignCodeStandard,
        concrete: ConcreteClass,
        steel: SteelGrade,
        momentKnM: Double,
        dMm: Double
    ): Double = flexAreaForWidthMm(code, concrete, steel, momentKnM, widthMm = 1000.0, dMm = dMm)

    private fun minSteelForStripMeter(
        code: DesignCodeStandard,
        concrete: ConcreteClass,
        steel: SteelGrade,
        hMm: Double,
        dMm: Double
    ): Double = when (code) {
        DesignCodeStandard.EUROCODE_2 -> eurocode2.minimumTensionSteelAreaMm2(concrete, steel, 1000.0, dMm)
        DesignCodeStandard.BS_8110 -> bs8110.minimumTensionSteelAreaMm2(steel, 1000.0, dMm)
        DesignCodeStandard.ACI_318 -> max(
            0.0018 * 1000.0 * hMm,
            aci318.minimumTensionSteelAreaMm2(concrete.fckMpa, steel.fykMpa, 1000.0, dMm)
        )
    }

    private fun flexAreaForWidthMm(
        code: DesignCodeStandard,
        concrete: ConcreteClass,
        steel: SteelGrade,
        momentKnM: Double,
        widthMm: Double,
        dMm: Double
    ): Double = when (code) {
        DesignCodeStandard.EUROCODE_2 -> eurocode2.designRectangularFlexure(
            concrete = concrete,
            steel = steel,
            momentKnM = momentKnM,
            widthMm = widthMm,
            effectiveDepthMm = dMm
        ).finalTensionSteelMm2

        DesignCodeStandard.BS_8110 -> bs8110.designRectangularFlexure(
            concrete = concrete,
            steel = steel,
            momentKnM = momentKnM,
            widthMm = widthMm,
            effectiveDepthMm = dMm
        ).finalTensionSteelMm2

        DesignCodeStandard.ACI_318 -> aci318.designRectangularFlexure(
            concrete = concrete,
            steel = steel,
            factoredMomentKnM = momentKnM,
            widthMm = widthMm,
            effectiveDepthMm = dMm
        ).finalTensionSteelMm2
    }
}
