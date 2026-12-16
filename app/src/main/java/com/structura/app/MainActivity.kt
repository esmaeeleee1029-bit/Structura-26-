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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.structura.app.data.presets.EurocodePresets
import com.structura.app.domain.analysis.BeamType
import com.structura.app.domain.analysis.SlabSupportCondition
import com.structura.app.domain.analysis.SlabType
import com.structura.app.domain.analysis.StructuralAnalysisEngine
import com.structura.app.domain.analysis.UniformLoadOnSpan
import com.structura.app.domain.code.DesignCodeStandard
import com.structura.app.domain.code.RebarCalculatorEngine
import com.structura.app.domain.code.ShearLinkCalculator
import com.structura.app.domain.code.StructuralDesignBridge

private enum class StructuralElementTab(val title: String) {
    BEAMS("الكمرات"),
    COLUMNS("الأعمدة"),
    SLABS("البلاطات"),
    FOOTINGS("الأساسات")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StructuraTabbedWorkspace()
                }
            }
        }
    }
}

@Composable
fun StructuraTabbedWorkspace() {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var selectedCode by remember { mutableStateOf(DesignCodeStandard.EUROCODE_2) }
    var selectedBeamType by remember { mutableStateOf(BeamType.CONTINUOUS) }
    var selectedSlabType by remember { mutableStateOf(SlabType.RIBBED_HOLLOW_BLOCK) }

    var spanLengthInput by remember { mutableStateOf("6.0") }
    var loadKnPerMInput by remember { mutableStateOf("28.0") }
    var beamWidthMmInput by remember { mutableStateOf("300") }
    var beamEffDepthMmInput by remember { mutableStateOf("450") }

    val spanLengthM = spanLengthInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 6.0
    val loadKnPerM = loadKnPerMInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 28.0
    val beamWidthMm = beamWidthMmInput.toDoubleOrNull()?.coerceAtLeast(150.0) ?: 300.0
    val beamEffDepthMm = beamEffDepthMmInput.toDoubleOrNull()?.coerceAtLeast(150.0) ?: 450.0

    val concrete = EurocodePresets.concreteClasses.firstOrNull { it.codeName == "C25/30" }
        ?: EurocodePresets.concreteClasses.first()
    val steel = EurocodePresets.steelGrades.first()

    val analysisEngine = remember { StructuralAnalysisEngine() }
    val designBridge = remember { StructuralDesignBridge() }
    val rebarEngine = remember { RebarCalculatorEngine() }
    val shearLinkCalculator = remember { ShearLinkCalculator() }

    val tabs = StructuralElementTab.entries
    val currentTab = tabs[selectedTabIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Structura — منصة التحليل والتصميم الإنشائي", style = MaterialTheme.typography.titleLarge)
        Text("المواد: ${concrete.codeName} | ${steel.gradeName}", style = MaterialTheme.typography.bodyMedium)

        // اختيار الكود الهندسي
        Text("الكود الهندسي:", style = MaterialTheme.typography.titleMedium)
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

        // تبويبات العناصر الإنشائية
        TabRow(selectedTabIndex = selectedTabIndex) {
            tabs.forEachIndexed { index, tab ->
                Tab(
                    selected = index == selectedTabIndex,
                    onClick = { selectedTabIndex = index },
                    text = { Text(tab.title) }
                )
            }
        }

        when (currentTab) {
            StructuralElementTab.BEAMS -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = spanLengthInput,
                        onValueChange = { spanLengthInput = it },
                        label = { Text("طول البحر (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = loadKnPerMInput,
                        onValueChange = { loadKnPerMInput = it },
                        label = { Text("الحمل (kN/m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = beamWidthMmInput,
                        onValueChange = { beamWidthMmInput = it },
                        label = { Text("العرض b (mm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = beamEffDepthMmInput,
                        onValueChange = { beamEffDepthMmInput = it },
                        label = { Text("العمق الفعال d (mm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("نوع الكمرة:", style = MaterialTheme.typography.titleMedium)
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

                val spanList = remember(selectedBeamType, spanLengthM) {
                    when (selectedBeamType) {
                        BeamType.CONTINUOUS -> listOf(spanLengthM, spanLengthM)
                        BeamType.OVERHANGING -> listOf(spanLengthM, spanLengthM * 0.35)
                        else -> listOf(spanLengthM)
                    }
                }
                val beamNodes = remember(selectedBeamType, spanList) {
                    analysisEngine.defaultNodesForBeamType(selectedBeamType, spanList)
                }
                val beamLoads = remember(beamNodes, loadKnPerM) {
                    (0 until (beamNodes.size - 1).coerceAtLeast(1)).map { spanIdx ->
                        UniformLoadOnSpan(spanIndex = spanIdx, wKnPerM = loadKnPerM)
                    }
                }
                val totalDepthMm = beamEffDepthMm + 50.0
                val inertiaMm4 = beamWidthMm * totalDepthMm * totalDepthMm * totalDepthMm / 12.0

                val beamAnalysis = remember(selectedBeamType, concrete, beamNodes, beamLoads, inertiaMm4) {
                    analysisEngine.analyzeBeam(
                        beamType = selectedBeamType,
                        nodes = beamNodes,
                        eGpa = concrete.modulusElasticityGpa,
                        inertiaMm4 = inertiaMm4,
                        uniformLoads = beamLoads
                    )
                }
                val beamDesigns = remember(selectedCode, beamAnalysis, concrete, steel, beamWidthMm, beamEffDepthMm) {
                    designBridge.designBeamFromAnalysis(
                        code = selectedCode,
                        analysis = beamAnalysis,
                        concrete = concrete,
                        steel = steel,
                        widthMm = beamWidthMm,
                        effectiveDepthMm = beamEffDepthMm
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("نتائج الكمرة: ${selectedBeamType.arabicName}", style = MaterialTheme.typography.titleMedium)
                        beamDesigns.forEach { spanDesign ->
                            val bars = rebarEngine.selectBarsForMember(
                                requiredAreaMm2 = spanDesign.finalTensionSteelMm2,
                                preferredDiameterMm = 16,
                                minBars = 2,
                                elementWidthMm = beamWidthMm
                            )
                            val links = shearLinkCalculator.calculateLinkSpacing(
                                code = selectedCode,
                                steel = steel,
                                shearForceKn = spanDesign.governingShearKn,
                                concreteShearCapacityKn = 75.0,
                                widthMm = beamWidthMm,
                                effectiveDepthMm = beamEffDepthMm,
                                linkDiameterMm = 8,
                                numberOfLegs = 2,
                                linksRequiredByCode = spanDesign.needsCompressionSteelOrStirrups
                            )
                            Text(
                                "بحر ${spanDesign.spanIndex + 1}: M=${"%.1f".format(spanDesign.governingMomentKnM)} kN.m, " +
                                    "V=${"%.1f".format(spanDesign.governingShearKn)} kN → ${bars.summaryText}"
                            )
                            Text("الكانات: ${links.summaryText}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            StructuralElementTab.COLUMNS -> {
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
                val columnBars = remember(columnDesign) {
                    rebarEngine.selectBarsForMember(
                        requiredAreaMm2 = columnDesign.governingFlexuralSteelMm2,
                        preferredDiameterMm = 16,
                        minBars = 4,
                        elementWidthMm = 350.0
                    )
                }
                val columnLinks = remember(selectedCode, steel, columnDesign) {
                    shearLinkCalculator.calculateLinkSpacing(
                        code = selectedCode,
                        steel = steel,
                        shearForceKn = columnDesign.designMomentKnM / 3.6,
                        concreteShearCapacityKn = 90.0,
                        widthMm = 350.0,
                        effectiveDepthMm = 300.0,
                        linkDiameterMm = 8,
                        numberOfLegs = 2,
                        linksRequiredByCode = true
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("نتائج العمود (350×350 mm، ارتفاع 3.6 m)", style = MaterialTheme.typography.titleMedium)
                        Text("نسبة النحافة: ${"%.1f".format(columnDesign.slendernessRatio)} | نحيف: ${if (columnDesign.isSlender) "نعم" else "لا"}")
                        Text("معامل التكبير: ${"%.2f".format(columnDesign.momentMagnifier)} | العزم التصميمي: ${"%.1f".format(columnDesign.designMomentKnM)} kN.m")
                        Text("التسليح الطولي: ${columnBars.summaryText}")
                        Text("الكانات: ${columnLinks.summaryText}")
                    }
                }
            }

            StructuralElementTab.SLABS -> {
                Text("نوع البلاطة:", style = MaterialTheme.typography.titleMedium)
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

                val slabAnalysis = remember(selectedSlabType, spanLengthM) {
                    analysisEngine.analyzeSlab(
                        slabType = selectedSlabType,
                        lxMeters = spanLengthM.coerceAtMost(6.0),
                        lyMeters = (spanLengthM * 1.3).coerceAtMost(8.0),
                        supportCondition = SlabSupportCondition.CONTINUOUS_ONE_EDGE,
                        meshRows = 4,
                        meshCols = 4
                    )
                }
                val slabDesign = remember(selectedCode, slabAnalysis, concrete, steel, loadKnPerM, spanLengthM) {
                    designBridge.designSlabFromAnalysis(
                        code = selectedCode,
                        slabAnalysis = slabAnalysis,
                        concrete = concrete,
                        steel = steel,
                        factoredLoadKnPerM2 = (loadKnPerM / 4.5).coerceAtLeast(6.0),
                        shortSpanMeters = spanLengthM.coerceAtMost(6.0)
                    )
                }
                val slabShortSpacing = remember(slabDesign) {
                    rebarEngine.selectSpacingPerMeter(
                        requiredAreaMm2PerM = slabDesign.shortDirectionSteelMm2PerM,
                        barDiameterMm = 12
                    )
                }
                val slabLongSpacing = remember(slabDesign) {
                    rebarEngine.selectSpacingPerMeter(
                        requiredAreaMm2PerM = slabDesign.longDirectionSteelMm2PerM,
                        barDiameterMm = 10
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("نتائج البلاطة: ${slabAnalysis.slabType.arabicName}", style = MaterialTheme.typography.titleMedium)
                        Text(slabAnalysis.ribOrToppingDetails)
                        Text("السماكة المقترحة: ${"%.0f".format(slabDesign.slabThicknessMm)} mm | نسبة ly/lx: ${"%.2f".format(slabAnalysis.aspectRatioLyLx)}")
                        Text("تسليح الاتجاه القصير: ${slabShortSpacing.summaryText}")
                        Text("تسليح الاتجاه الطويل: ${slabLongSpacing.summaryText}")
                        Text("عدد عُقد الشبكة (Mesh): ${slabAnalysis.meshNodes.size}")
                    }
                }
            }

            StructuralElementTab.FOOTINGS -> {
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
                val footingLongBars = remember(footingDesign, footingAnalysis) {
                    rebarEngine.selectBarsForMember(
                        requiredAreaMm2 = footingDesign.longitudinalSteelMm2,
                        preferredDiameterMm = 16,
                        minBars = 5,
                        elementWidthMm = footingAnalysis.providedWidthM * 1000.0,
                        coverMm = 50.0
                    )
                }
                val footingTransBars = remember(footingDesign, footingAnalysis) {
                    rebarEngine.selectBarsForMember(
                        requiredAreaMm2 = footingDesign.transverseSteelMm2,
                        preferredDiameterMm = 16,
                        minBars = 5,
                        elementWidthMm = footingAnalysis.providedLengthM * 1000.0,
                        coverMm = 50.0
                    )
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("نتائج القاعدة المنفصلة", style = MaterialTheme.typography.titleMedium)
                        Text("الأبعاد: ${"%.2f".format(footingAnalysis.providedLengthM)}m × ${"%.2f".format(footingAnalysis.providedWidthM)}m × ${"%.0f".format(footingDesign.footingThicknessMm)}mm")
                        Text("إجهاد التربة الأقصى: ${"%.1f".format(footingAnalysis.maxSoilPressureKpa)} kPa | القص الثاقب: ${"%.1f".format(footingAnalysis.punchingShearForceKn)} kN")
                        Text("التسليح الطولي: ${footingLongBars.summaryText}")
                        Text("التسليح العرضي: ${footingTransBars.summaryText}")
                        Text(footingDesign.notes)
                    }
                }
            }
        }
    }
}
