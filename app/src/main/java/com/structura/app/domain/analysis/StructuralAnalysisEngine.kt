package com.structura.app.domain.analysis

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

enum class SupportType {
    FREE,       // حر
    PINNED,     // مفصلي
    FIXED,      // وثيق
    ROLLER      // منزلق
}

enum class BeamType(val arabicName: String) {
    SIMPLY_SUPPORTED("كمرة بسيطة"),
    CONTINUOUS("كمرة مستمرة"),
    CANTILEVER("كمرة كابولية"),
    FIXED_ENDED("كمرة مقيدة الطرفين"),
    OVERHANGING("كمرة ذات بروز")
}

enum class SlabType(val arabicName: String) {
    ONE_WAY_SOLID("بلاطة مصمتة اتجاه واحد"),
    TWO_WAY_SOLID("بلاطة مصمتة اتجاهين"),
    FLAT_SLAB("بلاطة لا كمرية بسقوط"),
    FLAT_PLATE("بلاطة مسطحة"),
    RIBBED_HOLLOW_BLOCK("بلاطة هوردي / معصبة"),
    WAFFLE_SLAB("بلاطة وافل (اتجاهين)")
}

data class BeamNode(
    val id: Int,
    val xMeters: Double,
    val supportType: SupportType = SupportType.FREE
)

data class UniformLoadOnSpan(
    val spanIndex: Int,
    val wKnPerM: Double // موجب للأسفل، سالب للأعلى
)

data class PointLoadOnSpan(
    val spanIndex: Int,
    val pKn: Double,              // موجب للأسفل
    val distanceFromStartM: Double // المسافة من بداية البحر (m)
)

data class BeamSpanResult(
    val spanIndex: Int,
    val lengthM: Double,
    val leftShearKn: Double,
    val rightShearKn: Double,
    val leftMomentKnM: Double,
    val rightMomentKnM: Double,
    val maxPositiveMomentKnM: Double,
    val maxAbsMomentKnM: Double,
    val maxAbsShearKn: Double
)

data class BeamAnalysisResult(
    val beamType: BeamType,
    val nodeDisplacementsM: Map<Int, Double>,
    val nodeRotationsRad: Map<Int, Double>,
    val spanResults: List<BeamSpanResult>
)

data class ColumnAnalysisResult(
    val slendernessRatio: Double,
    val isSlender: Boolean,
    val momentMagnifier: Double,
    val designAxialForceKn: Double,
    val designMomentKnM: Double
)

enum class SlabSupportCondition {
    SIMPLY_SUPPORTED,
    CONTINUOUS_ONE_EDGE,
    CONTINUOUS_TWO_EDGES,
    CANTILEVER
}

data class SlabCellNode(
    val row: Int,
    val col: Int,
    val xM: Double,
    val yM: Double
)

data class SlabAnalysisResult(
    val slabType: SlabType,
    val isTwoWayBehavior: Boolean,
    val aspectRatioLyLx: Double,
    val suggestedMinThicknessMm: Double,
    val ribOrToppingDetails: String,
    val shortSpanMomentFactor: Double,
    val longSpanMomentFactor: Double,
    val meshNodes: List<SlabCellNode>
)

data class FootingAnalysisResult(
    val requiredAreaM2: Double,
    val providedLengthM: Double,
    val providedWidthM: Double,
    val maxSoilPressureKpa: Double,
    val minSoilPressureKpa: Double,
    val isSoilBearingSafe: Boolean,
    val punchingShearForceKn: Double
)

class StructuralAnalysisEngine {

    /**
     * توليد ركائز افتراضية للكمرات حسب نوع الكمرة إذا لم يحدد المستخدم ركائز مخصصة
     */
    fun defaultNodesForBeamType(
        beamType: BeamType,
        spanLengthsMeters: List<Double>
    ): List<BeamNode> {
        val cleanSpans = if (spanLengthsMeters.isEmpty()) listOf(5.0) else spanLengthsMeters.map { max(0.5, it) }
        val nodes = mutableListOf<BeamNode>()
        var currentX = 0.0

        when (beamType) {
            BeamType.CANTILEVER -> {
                val l = cleanSpans.first()
                nodes.add(BeamNode(0, 0.0, SupportType.FIXED))
                nodes.add(BeamNode(1, l, SupportType.FREE))
            }

            BeamType.SIMPLY_SUPPORTED -> {
                val l = cleanSpans.first()
                nodes.add(BeamNode(0, 0.0, SupportType.PINNED))
                nodes.add(BeamNode(1, l, SupportType.ROLLER))
            }

            BeamType.FIXED_ENDED -> {
                val l = cleanSpans.first()
                nodes.add(BeamNode(0, 0.0, SupportType.FIXED))
                nodes.add(BeamNode(1, l, SupportType.FIXED))
            }

            BeamType.CONTINUOUS -> {
                nodes.add(BeamNode(0, 0.0, SupportType.PINNED))
                for (i in cleanSpans.indices) {
                    currentX += cleanSpans[i]
                    val support = if (i == cleanSpans.lastIndex) SupportType.ROLLER else SupportType.ROLLER
                    nodes.add(BeamNode(i + 1, currentX, support))
                }
            }

            BeamType.OVERHANGING -> {
                // إذا أعطى المستخدم بحرين: الأول بين ركيزتين والثاني بروز حر؛ وإلا نقسم بحراً واحداً إلى 80% رئيسي و20% بروز
                if (cleanSpans.size >= 2) {
                    nodes.add(BeamNode(0, 0.0, SupportType.PINNED))
                    currentX += cleanSpans[0]
                    nodes.add(BeamNode(1, currentX, SupportType.ROLLER))
                    currentX += cleanSpans[1]
                    nodes.add(BeamNode(2, currentX, SupportType.FREE))
                } else {
                    val totalL = cleanSpans.first()
                    val mainL = totalL * 0.8
                    nodes.add(BeamNode(0, 0.0, SupportType.PINNED))
                    nodes.add(BeamNode(1, mainL, SupportType.ROLLER))
                    nodes.add(BeamNode(2, totalL, SupportType.FREE))
                }
            }
        }
        return nodes
    }

    /**
     * تحليل كمرة (بسيطة، مستمرة، كابولية، مقيدة الطرفين، أو ذات بروز) بطريقة الصلابة المباشرة
     */
    fun analyzeBeam(
        beamType: BeamType,
        nodes: List<BeamNode>,
        eGpa: Double,
        inertiaMm4: Double,
        uniformLoads: List<UniformLoadOnSpan> = emptyList(),
        pointLoads: List<PointLoadOnSpan> = emptyList()
    ): BeamAnalysisResult {
        val sortedNodes = nodes.sortedBy { it.xMeters }
        val nNodes = sortedNodes.size
        if (nNodes < 2) {
            return BeamAnalysisResult(
                beamType = beamType,
                nodeDisplacementsM = emptyMap(),
                nodeRotationsRad = emptyMap(),
                spanResults = emptyList()
            )
        }

        val eKnM2 = max(0.001, eGpa) * 1_000_000.0
        val iM4 = max(1e-9, inertiaMm4 * 1e-12)
        val ei = eKnM2 * iM4

        val dofCount = nNodes * 2
        val kGlobal = Array(dofCount) { DoubleArray(dofCount) }
        val fEquivalent = DoubleArray(dofCount)

        data class SpanGeom(
            val index: Int,
            val startNodeIdx: Int,
            val endNodeIdx: Int,
            val lengthM: Double,
            val feLeftV: Double,
            val feLeftM: Double,
            val feRightV: Double,
            val feRightM: Double
        )

        val spans = mutableListOf<SpanGeom>()

        for (s in 0 until nNodes - 1) {
            val l = max(0.05, sortedNodes[s + 1].xMeters - sortedNodes[s].xMeters)
            val k11 = 12.0 * ei / l.pow(3)
            val k12 = 6.0 * ei / l.pow(2)
            val k22 = 4.0 * ei / l
            val k24 = 2.0 * ei / l

            val ke = arrayOf(
                doubleArrayOf(k11, k12, -k11, k12),
                doubleArrayOf(k12, k22, -k12, k24),
                doubleArrayOf(-k11, -k12, k11, -k12),
                doubleArrayOf(k12, k24, -k12, k22)
            )

            val dofs = intArrayOf(2 * s, 2 * s + 1, 2 * (s + 1), 2 * (s + 1) + 1)
            for (r in 0..3) {
                for (c in 0..3) {
                    kGlobal[dofs[r]][dofs[c]] += ke[r][c]
                }
            }

            var fev1 = 0.0
            var fem1 = 0.0
            var fev2 = 0.0
            var fem2 = 0.0

            uniformLoads.filter { it.spanIndex == s }.forEach { u ->
                val w = u.wKnPerM
                fev1 += w * l / 2.0
                fem1 += w * l.pow(2) / 12.0
                fev2 += w * l / 2.0
                fem2 += -w * l.pow(2) / 12.0
            }

            pointLoads.filter { it.spanIndex == s }.forEach { pLoad ->
                val p = pLoad.pKn
                val a = pLoad.distanceFromStartM.coerceIn(0.0, l)
                val b = (l - a).coerceAtLeast(0.0)
                if (l > 0.0) {
                    fev1 += p * b.pow(2) * (3.0 * a + b) / l.pow(3)
                    fem1 += p * a * b.pow(2) / l.pow(2)
                    fev2 += p * a.pow(2) * (a + 3.0 * b) / l.pow(3)
                    fem2 += -p * a.pow(2) * b / l.pow(2)
                }
            }

            fEquivalent[dofs[0]] -= fev1
            fEquivalent[dofs[1]] -= fem1
            fEquivalent[dofs[2]] -= fev2
            fEquivalent[dofs[3]] -= fem2

            spans.add(SpanGeom(s, s, s + 1, l, fev1, fem1, fev2, fem2))
        }

        val restrained = BooleanArray(dofCount)
        for (i in 0 until nNodes) {
            when (sortedNodes[i].supportType) {
                SupportType.FREE -> Unit
                SupportType.PINNED, SupportType.ROLLER -> {
                    restrained[2 * i] = true
                }
                SupportType.FIXED -> {
                    restrained[2 * i] = true
                    restrained[2 * i + 1] = true
                }
            }
        }

        val freeIndices = (0 until dofCount).filter { !restrained[it] }
        val uGlobal = DoubleArray(dofCount)

        if (freeIndices.isNotEmpty()) {
            val nFree = freeIndices.size
            val kFree = Array(nFree) { DoubleArray(nFree) }
            val fFree = DoubleArray(nFree)

            for (i in 0 until nFree) {
                val gi = freeIndices[i]
                fFree[i] = fEquivalent[gi]
                for (j in 0 until nFree) {
                    val gj = freeIndices[j]
                    kFree[i][j] = kGlobal[gi][gj]
                }
            }

            val solvedFree = solveLinearSystem(kFree, fFree)
            for (i in 0 until nFree) {
                uGlobal[freeIndices[i]] = solvedFree[i]
            }
        }

        val spanResults = spans.map { span ->
            val l = span.lengthM
            val k11 = 12.0 * ei / l.pow(3)
            val k12 = 6.0 * ei / l.pow(2)
            val k22 = 4.0 * ei / l
            val k24 = 2.0 * ei / l

            val ke = arrayOf(
                doubleArrayOf(k11, k12, -k11, k12),
                doubleArrayOf(k12, k22, -k12, k24),
                doubleArrayOf(-k11, -k12, k11, -k12),
                doubleArrayOf(k12, k24, -k12, k22)
            )

            val dofs = intArrayOf(
                2 * span.startNodeIdx,
                2 * span.startNodeIdx + 1,
                2 * span.endNodeIdx,
                2 * span.endNodeIdx + 1
            )
            val ue = doubleArrayOf(
                uGlobal[dofs[0]],
                uGlobal[dofs[1]],
                uGlobal[dofs[2]],
                uGlobal[dofs[3]]
            )

            val fe = doubleArrayOf(span.feLeftV, span.feLeftM, span.feRightV, span.feRightM)
            val memberForces = DoubleArray(4) { r ->
                var sum = fe[r]
                for (c in 0..3) {
                    sum += ke[r][c] * ue[c]
                }
                sum
            }

            val vLeft = memberForces[0]
            val mLeft = -memberForces[1]
            val vRight = -memberForces[2]
            val mRight = memberForces[3]

            val wEquivalent = uniformLoads.filter { it.spanIndex == span.index }.sumOf { it.wKnPerM }
            val midSpanMoment = if (wEquivalent != 0.0) {
                val mAvgSupport = 0.5 * (kotlin.math.abs(mLeft) + kotlin.math.abs(mRight))
                max(0.0, (wEquivalent * l.pow(2) / 8.0) - mAvgSupport)
            } else {
                0.0
            }

            val maxAbsMoment = maxOf(kotlin.math.abs(mLeft), kotlin.math.abs(mRight), midSpanMoment)
            val maxAbsShear = maxOf(kotlin.math.abs(vLeft), kotlin.math.abs(vRight))

            BeamSpanResult(
                spanIndex = span.index,
                lengthM = l,
                leftShearKn = vLeft,
                rightShearKn = vRight,
                leftMomentKnM = mLeft,
                rightMomentKnM = mRight,
                maxPositiveMomentKnM = midSpanMoment,
                maxAbsMomentKnM = maxAbsMoment,
                maxAbsShearKn = maxAbsShear
            )
        }

        val dispMap = sortedNodes.mapIndexed { idx, node -> node.id to uGlobal[2 * idx] }.toMap()
        val rotMap = sortedNodes.mapIndexed { idx, node -> node.id to uGlobal[2 * idx + 1] }.toMap()

        return BeamAnalysisResult(
            beamType = beamType,
            nodeDisplacementsM = dispMap,
            nodeRotationsRad = rotMap,
            spanResults = spanResults
        )
    }

    /**
     * تحليل عمود خرساني وتقدير النحافة وتكبير العزم التقريبي (P-Delta)
     */
    fun analyzeColumn(
        heightM: Double,
        effectiveLengthFactorK: Double,
        widthMm: Double,
        depthMm: Double,
        axialForceKn: Double,
        appliedMomentKnM: Double,
        eGpa: Double
    ): ColumnAnalysisResult {
        val hMm = max(100.0, heightM * 1000.0)
        val k = max(0.5, effectiveLengthFactorK)
        val b = max(50.0, widthMm)
        val d = max(50.0, depthMm)

        val radiusOfGyrationMm = d / sqrt(12.0)
        val l0Mm = k * hMm
        val slenderness = l0Mm / max(1.0, radiusOfGyrationMm)

        val isSlender = slenderness > 34.0
        val eiKnM2 = max(0.001, eGpa) * 1_000_000.0 * ((b * d.pow(3) / 12.0) * 1e-12)
        val bucklingLoadPeKn = (kotlin.math.PI.pow(2) * eiKnM2) / max(0.01, (l0Mm / 1000.0).pow(2))

        val denominator = max(0.2, 1.0 - (max(0.0, axialForceKn) / max(1.0, bucklingLoadPeKn)))
        val magnifier = if (isSlender) max(1.0, 1.0 / denominator) else 1.0

        return ColumnAnalysisResult(
            slendernessRatio = slenderness,
            isSlender = isSlender,
            momentMagnifier = magnifier,
            designAxialForceKn = axialForceKn,
            designMomentKnM = appliedMomentKnM * magnifier
        )
    }

    /**
     * تحليل بلاطة بمختلف أنواعها وتوليد شبكة (Mesh) أولية
     */
    fun analyzeSlab(
        slabType: SlabType = SlabType.TWO_WAY_SOLID,
        lxMeters: Double,
        lyMeters: Double,
        supportCondition: SlabSupportCondition = SlabSupportCondition.SIMPLY_SUPPORTED,
        meshRows: Int = 4,
        meshCols: Int = 4
    ): SlabAnalysisResult {
        val shortSpanM = max(0.5, min(lxMeters, lyMeters))
        val longSpanM = max(shortSpanM, max(lxMeters, lyMeters))
        val aspectRatio = longSpanM / shortSpanM

        val supportFactor = when (supportCondition) {
            SlabSupportCondition.SIMPLY_SUPPORTED -> 1.0
            SlabSupportCondition.CONTINUOUS_ONE_EDGE -> 0.85
            SlabSupportCondition.CONTINUOUS_TWO_EDGES -> 0.75
            SlabSupportCondition.CANTILEVER -> 2.0
        }

        val isTwoWayBehavior: Boolean
        val minThicknessMm: Double
        val shortMomentFactor: Double
        val longMomentFactor: Double
        val detailsText: String

        when (slabType) {
            SlabType.ONE_WAY_SOLID -> {
                isTwoWayBehavior = false
                minThicknessMm = max(110.0, (shortSpanM * 1000.0 / 28.0) * supportFactor)
                shortMomentFactor = 1.0 / 8.0
                longMomentFactor = 0.0
                detailsText = "بلاطة مصمتة أحادية الاتجاه (توزيع الحمل نحو الكمرات الرئيسية)"
            }

            SlabType.TWO_WAY_SOLID -> {
                isTwoWayBehavior = aspectRatio <= 2.0
                minThicknessMm = if (isTwoWayBehavior) {
                    max(110.0, (shortSpanM * 1000.0 / 35.0) * supportFactor)
                } else {
                    max(120.0, (shortSpanM * 1000.0 / 28.0) * supportFactor)
                }
                shortMomentFactor = if (isTwoWayBehavior) {
                    (1.0 / (8.0 + 4.0 * aspectRatio.pow(2))).coerceIn(0.03, 0.125)
                } else {
                    1.0 / 8.0
                }
                longMomentFactor = if (isTwoWayBehavior) {
                    (shortMomentFactor / aspectRatio.pow(2)).coerceAtLeast(0.01)
                } else {
                    0.0
                }
                detailsText = if (isTwoWayBehavior) {
                    "بلاطة مصمتة اتجاهين (ly/lx <= 2.0)"
                } else {
                    "نسبة الطول للعرض > 2.0 فتعمل عملياً كاتجاه واحد"
                }
            }

            SlabType.FLAT_SLAB -> {
                isTwoWayBehavior = true
                minThicknessMm = max(160.0, (longSpanM * 1000.0 / 32.0) * supportFactor)
                shortMomentFactor = 0.086
                longMomentFactor = 0.075
                detailsText = "بلاطة لا كمرية بسقوط/تيجان لتحسين مقاومة القص الثاقب"
            }

            SlabType.FLAT_PLATE -> {
                isTwoWayBehavior = true
                minThicknessMm = max(180.0, (longSpanM * 1000.0 / 30.0) * supportFactor)
                shortMomentFactor = 0.086
                longMomentFactor = 0.086
                detailsText = "بلاطة مسطحة بدون سقوط أو كمرات داخلية"
            }

            SlabType.RIBBED_HOLLOW_BLOCK -> {
                isTwoWayBehavior = false
                val totalDepth = max(200.0, (shortSpanM * 1000.0 / 22.0) * supportFactor)
                minThicknessMm = totalDepth
                shortMomentFactor = 1.0 / 10.0
                longMomentFactor = 0.0
                detailsText = "بلاطة هوردي (أعصاب + بلوكات مفرغة + طبقة ضغط علوية ~50-70mm)"
            }

            SlabType.WAFFLE_SLAB -> {
                isTwoWayBehavior = true
                val totalDepth = max(240.0, (longSpanM * 1000.0 / 26.0) * supportFactor)
                minThicknessMm = totalDepth
                shortMomentFactor = 0.075
                longMomentFactor = 0.065
                detailsText = "بلاطة وافل معصبة في اتجاهين للبحور الواسعة"
            }
        }

        val rows = max(1, meshRows)
        val cols = max(1, meshCols)
        val mesh = buildList {
            for (r in 0..rows) {
                for (c in 0..cols) {
                    add(
                        SlabCellNode(
                            row = r,
                            col = c,
                            xM = (lxMeters * c) / cols,
                            yM = (lyMeters * r) / rows
                        )
                    )
                }
            }
        }

        return SlabAnalysisResult(
            slabType = slabType,
            isTwoWayBehavior = isTwoWayBehavior,
            aspectRatioLyLx = aspectRatio,
            suggestedMinThicknessMm = minThicknessMm,
            ribOrToppingDetails = detailsText,
            shortSpanMomentFactor = shortMomentFactor,
            longSpanMomentFactor = longMomentFactor,
            meshNodes = mesh
        )
    }

    /**
     * تحليل قاعدة منفصلة وحساب إجهادات التربة والقص الثاقب التقريبي
     */
    fun analyzeIsolatedFooting(
        axialLoadKn: Double,
        momentKnM: Double,
        allowableSoilBearingKpa: Double,
        footingThicknessMm: Double,
        columnWidthMm: Double,
        columnDepthMm: Double,
        aspectRatio: Double = 1.0
    ): FootingAnalysisResult {
        val qAllow = max(20.0, allowableSoilBearingKpa)
        val nKn = max(0.0, axialLoadKn)
        val mKnM = kotlin.math.abs(momentKnM)

        val reqArea = max(0.64, (nKn * 1.15) / qAllow)
        val ratio = max(0.5, aspectRatio)
        val lengthM = sqrt(reqArea * ratio)
        val widthM = reqArea / lengthM

        val areaM2 = lengthM * widthM
        val sectionModulusM3 = (widthM * lengthM.pow(2)) / 6.0

        val avgPressureKpa = nKn / areaM2
        val bendingStressKpa = if (sectionModulusM3 > 0.0) mKnM / sectionModulusM3 else 0.0

        val qMax = avgPressureKpa + bendingStressKpa
        val qMin = avgPressureKpa - bendingStressKpa
        val isSafe = qMax <= qAllow

        val dM = max(0.15, (footingThicknessMm - 60.0) / 1000.0)
        val colWidthM = max(0.2, columnWidthMm / 1000.0)
        val colDepthM = max(0.2, columnDepthMm / 1000.0)
        val punchAreaM2 = (colWidthM + dM) * (colDepthM + dM)
        val netSoilPressureKpa = max(0.0, qMax)
              val punchingShearKn = max(0.0, nKn - (netSoilPressureKpa * punchAreaM2))

        return FootingAnalysisResult(
            requiredAreaM2 = reqArea,
            providedLengthM = lengthM,
            providedWidthM = widthM,
            maxSoilPressureKpa = qMax,
            minSoilPressureKpa = qMin,
            isSoilBearingSafe = isSafe,
            punchingShearForceKn = punchingShearKn
        )
    }

    /**
     * حل نظام معادلات خطية A * x = b بطريقة الحذف الغاوسي مع المحورية الجزئية
     */
    private fun solveLinearSystem(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size
        val aug = Array(n) { i ->
            DoubleArray(n + 1) { j -> if (j < n) a[i][j] else b[i] }
        }

        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = kotlin.math.abs(aug[col][col])
            for (row in col + 1 until n) {
                val v = kotlin.math.abs(aug[row][col])
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = row
                }
            }
            if (maxVal < 1e-12) continue

            if (pivotRow != col) {
                val tmp = aug[col]
                aug[col] = aug[pivotRow]
                aug[pivotRow] = tmp
            }

            val pivot = aug[col][col]
            for (row in col + 1 until n) {
                val factor = aug[row][col] / pivot
                for (j in col..n) {
                    aug[row][j] -= factor * aug[col][j]
                }
            }
        }

        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            val diag = aug[i][i]
            if (kotlin.math.abs(diag) < 1e-12) {
                x[i] = 0.0
                continue
            }
            var sum = aug[i][n]
            for (j in i + 1 until n) {
                sum -= aug[i][j] * x[j]
            }
            x[i] = sum / diag
        }
        return x
    }
}
