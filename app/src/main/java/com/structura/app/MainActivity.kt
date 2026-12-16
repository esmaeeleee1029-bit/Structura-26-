package com.structura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.structura.app.data.presets.EurocodePresets
import com.structura.app.domain.analysis.BeamType
import com.structura.app.domain.analysis.SlabSupportCondition
import com.structura.app.domain.analysis.SlabType
import com.structura.app.domain.analysis.StructuralAnalysisEngine
import com.structura.app.domain.analysis.UniformLoadOnSpan
import com.structura.app.domain.code.DesignCodeStandard
import com.structura.app.domain.code.StructuralDesignBridge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StructuraIntegratedDashboard()
                }
            }
        }
    }
}

@Composable
fun StructuraIntegratedDashboard() {
    var selectedCode by remember { mutableStateOf(DesignCodeStandard.EUROCODE_2) }
    var selectedBeamType by remember { mutableStateOf(BeamType.CONTINUOUS) }
    var selectedSlabType by remember { mutableStateOf(SlabType.RIBBED_HOLLOW_BLOCK) }

    val concrete = EurocodePresets.concreteClasses.firstOrNull { it.codeName == "C25/30" }
        ?: EurocodePresets.concreteClasses.first()
    val steel = EurocodePresets.steelGrades.first()

    val analysisEngine = remember { StructuralAnalysisEngine() }
    val designBridge = remember { StructuralDesignBridge() }

    // 1. تحليل وتصميم الكمرة حسب النوع والكود المختارين
    val beamNodes = remember(selectedBeamType) {
        analysisEngine.defaultNodesForBeamType(
            beamType = selectedBeamType,
            spanLengthsMeters = listOf(6.0, 6.0)
        )
    }
    val beamLoads = remember(beamNodes) {
        (0 until (beamNodes.size - 1).coerceAtLeast(1)).map { spanIdx ->
            UniformLoadOnSpan(spanIndex = spanIdx, wKnPerM = 28.0)
        }
    }
    val beamAnalysis = remember(selectedBeamType, concrete, beamNodes, beamLoads) {
        analysisEngine.analyzeBeam(
            beamType = selectedBeamType,
            nodes = beamNodes,
            eGpa = concrete.modulusElasticityGpa,
            inertiaMm4 = 300.0 * 500.0 * 500.0 * 500.0 / 12.0,
            uniformLoads = beamLoads
        )
    }
    val beamDesigns = remember(selectedCode, beamAnalysis, concrete, steel) {
        designBridge.designBeamFromAnalysis(
            code = selectedCode,
            analysis = beamAnalysis,
            concrete = concrete,
            steel = steel,
            widthMm = 300.0,
            effectiveDepthMm = 450.0
        )
    }

    // 2. تحليل وتصميم عمود مثال
    val columnAnalysis = remember(concrete) {
        analysisEngine.analyzeColumn(
            heightM = 3.6,
            effectiveLengthFactorK = 1.0,
            widthMm = 350.0,
            depthMm = 350.0,
            axialForceKn = 850.0,
            appliedMomentKnM = 65.0,
            eGpa = concrete.modulusElasticityGpa
        )
    }
    val columnDesign = remember(selectedCode, columnAnalysis, concrete, steel) {
        designBridge.designColumnFlexureFromAnalysis(
            code = selectedCode,
            columnAnalysis = columnAnalysis,
            concrete = concrete,
            steel = steel,
            widthMm = 350.0,
            effectiveDepthMm = 300.0
        )
    }

    // 3. تحليل بلاطة حسب النوع المختار
    val slabAnalysis = remember(selectedSlabType) {
        analysisEngine.analyzeSlab(
            slabType = selectedSlabType,
            lxMeters = 4.5,
            lyMeters = 6.0,
            supportCondition = SlabSupportCondition.CONTINUOUS_ONE_EDGE,
            meshRows = 4,
            meshCols = 4
        )
    }

    // 4. تحليل قاعدة منفصلة مثال
    val footingAnalysis = remember {
        analysisEngine.analyzeIsolatedFooting(
            axialLoadKn = 850.0,
            momentKnM = 45.0,
            allowableSoilBearingKpa = 150.0,
            footingThicknessMm = 500.0,
            columnWidthMm = 350.0,
            columnDepthMm = 350.0
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Structura — تحليل وتصميم متعدد الأكواد", style = MaterialTheme.typography.titleLarge)
        Text("المواد: ${concrete.codeName} | ${steel.gradeName}", style = MaterialTheme.typography.bodyMedium)

        // اختيار الكود الهندسي
        Text("اختر الكود الهندسي:", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DesignCodeStandard.entries.forEach { code ->
                val isSelected = code == selectedCode
                Button(
                    onClick = { selectedCode = code },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(code.name)
                }
            }
        }

        // اختيار نوع الكمرة
        Text("اختر نوع الكمرة:", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BeamType.entries.forEach { bType ->
                val isSelected = bType == selectedBeamType
                Button(
                    onClick = { selectedBeamType = bType },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(bType.arabicName)
                }
            }
        }

        // بطاقة نتائج الكمرة
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("الكمرة: ${selectedBeamType.arabicName} (${beamDesigns.size} بحر)", style = MaterialTheme.typography.titleMedium)
                beamDesigns.forEach { spanDesign ->
                    Text(
                        "بحر ${spanDesign.spanIndex + 1}: M=${"%.1f".format(spanDesign.governingMomentKnM)} kN.m, " +
                            "V=${"%.1f".format(spanDesign.governingShearKn)} kN, " +
                            "As=${"%.0f".format(spanDesign.finalTensionSteelMm2)} mm² (${spanDesign.notes})"
                    )
                }
            }
        }

        // بطاقة نتائج العمود
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("العمود", style = MaterialTheme.typography.titleMedium)
                Text(
                    "النحافة: ${"%.1f".format(columnDesign.slendernessRatio)} | " +
                        "نحيف: ${if (columnDesign.isSlender) "نعم" else "لا"} | " +
                        "العزم التصميمي: ${"%.1f".format(columnDesign.designMomentKnM)} kN.m | " +
                        "As: ${"%.0f".format(columnDesign.governingFlexuralSteelMm2)} mm²"
                )
            }
        }

        // اختيار نوع البلاطة
        Text("اختر نوع البلاطة:", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SlabType.entries.forEach { sType ->
                val isSelected = sType == selectedSlabType
                Button(
                    onClick = { selectedSlabType = sType },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(sType.arabicName)
                }
            }
        }

        // بطاقة نتائج البلاطة
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("البلاطة: ${slabAnalysis.slabType.arabicName}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "السماكة المقترحة: ${"%.0f".format(slabAnalysis.suggestedMinThicknessMm)} mm | " +
                        "نسبة ly/lx: ${"%.2f".format(slabAnalysis.aspectRatioLyLx)} | " +
                        "عُقد الشبكة: ${slabAnalysis.meshNodes.size}"
                )
                Text(slabAnalysis.ribOrToppingDetails)
            }
        }

        // بطاقة نتائج القاعدة المنفصلة
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("القاعدة المنفصلة", style = MaterialTheme.typography.titleMedium)
                Text(
                    "الأبعاد: ${"%.2f".format(footingAnalysis.providedLengthM)}m × ${"%.2f".format(footingAnalysis.providedWidthM)}m | " +
                        "أقصى إجهاد تربة: ${"%.1f".format(footingAnalysis.maxSoilPressureKpa)} kPa | " +
                        "القص الثاقب: ${"%.1f".format(footingAnalysis.punchingShearForceKn)} kN"
                )
            }
        }
    }
}
