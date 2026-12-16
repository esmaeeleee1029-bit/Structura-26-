package com.structura.app.domain.analysis

import kotlin.math.max
import kotlin.math.pow

enum class SupportType {
    FREE,       // حر
    PINNED,     // مفصلي (يمنع الحركة الرأسية فقط في تحليل الكمرة)
    FIXED,      // وثيق (يمنع الحركة الرأسية والدوران)
    ROLLER      // منزلق (يمنع الحركة الرأسية)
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
    val pKn: Double,          // موجب للأسفل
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
    val nodeDisplacementsM: Map<Int, Double>,
    val nodeRotationsRad: Map<Int, Double>,
    val spanResults: List<BeamSpanResult>
)

class StructuralAnalysisEngine {

    /**
     * تحليل كمرة مستمرة بطول بحور متعددة بطريقة الصلابة المباشرة (2 DOF لكل عقدة: v, theta)
     * eGpa: معامل المرونة للخرسانة أو المادة (GPa)
     * inertiaMm4: عزم القصور الذاتي للمقطع I (mm^4)
     */
    fun analyzeContinuousBeam(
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
                nodeDisplacementsM = emptyMap(),
                nodeRotationsRad = emptyMap(),
                spanResults = emptyList()
            )
        }

        // تحويل E من GPa إلى kN/m^2: 1 GPa = 10^6 kN/m^2
        val eKnM2 = max(0.001, eGpa) * 1_000_000.0
        // تحويل I من mm^4 إلى m^4: 1 mm^4 = 10^-12 m^4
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

            // حساب ردود الأفعال والعزوم المثبتة (Fixed-End Forces) للحمل الموزع والمركز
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

            // إضافة القوى المكافئة للعُقد (مع عكس الإشارة إلى الطرف الأيمن للمعادلة K*u = F)
            fEquivalent[dofs[0]] -= fev1
            fEquivalent[dofs[1]] -= fem1
            fEquivalent[dofs[2]] -= fev2
            fEquivalent[dofs[3]] -= fem2

            spans.add(SpanGeom(s, s, s + 1, l, fev1, fem1, fev2, fem2))
        }

        // تحديد درجات الحرية المقيدة (Restrained DOFs)
        val restrained = BooleanArray(dofCount)
        for (i in 0 until nNodes) {
            when (sortedNodes[i].supportType) {
                SupportType.FREE -> Unit
                SupportType.PINNED, SupportType.ROLLER -> {
                    restrained[2 * i] = true // منع الإزاحة الرأسية v
                }
                SupportType.FIXED -> {
                    restrained[2 * i] = true     // منع الإزاحة الرأسية v
                    restrained[2 * i + 1] = true // منع الدوران theta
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

        // استخراج القوى الداخلية وعزوم الانحناء لكل بحر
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
            val mLeft = -memberForces[1] // عزم الانحناء الداخلي عند البداية (بالـ kN.m)
            val vRight = -memberForces[2]
            val mRight = memberForces[3]

            // تقدير أقصى عزم موجب تقريبي داخل البحر تحت حمل موزع مكافئ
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
            nodeDisplacementsM = dispMap,
            nodeRotationsRad = rotMap,
            spanResults = spanResults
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
