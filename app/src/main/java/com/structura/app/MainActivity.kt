package com.structura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.structura.app.data.presets.EurocodePresets
import com.structura.app.domain.code.DuctilityClass
import com.structura.app.domain.code.Eurocode2Engine
import com.structura.app.domain.code.Eurocode8Engine
import com.structura.app.domain.code.GroundType
import com.structura.app.domain.code.LoadCombinationEngine
import com.structura.app.domain.code.StorySeismicInput
import com.structura.app.domain.model.LoadCategory
import com.structura.app.domain.model.LoadPattern

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StructuraHomePreview()
                }
            }
        }
    }
}

@Composable
fun StructuraHomePreview() {
    val concrete = EurocodePresets.concreteClasses.firstOrNull { it.codeName == "C25/30" }
        ?: EurocodePresets.concreteClasses.first()
    val steel = EurocodePresets.steelGrades.first()

    val ec2 = Eurocode2Engine()
    val fcd = ec2.designConcreteStrength(concrete)
    val fyd = ec2.designSteelYieldStrength(steel)
    val flexure = ec2.designRectangularFlexure(
        concrete = concrete,
        steel = steel,
        momentKnM = 140.0,
        widthMm = 300.0,
        effectiveDepthMm = 450.0
    )

    val ec8 = Eurocode8Engine()
    val t1 = ec8.approximateFundamentalPeriod(totalHeightMeters = 15.0)
    val sd = ec8.designSpectrumAcceleration(
        agR = 1.5,
        importanceFactor = 1.0,
        groundType = GroundType.B,
        ductilityClass = DuctilityClass.DCM,
        periodSec = t1
    )
    val baseShear = ec8.baseShearForce(effectiveMassTons = 450.0, sdMs2 = sd)
    val storiesResult = ec8.distributeForcesAndCheckDrift(
        baseShearKn = baseShear,
        stories = listOf(
            StorySeismicInput(1, 3.5, 3.5, 150.0, 2.0),
            StorySeismicInput(2, 7.0, 3.5, 150.0, 4.2),
            StorySeismicInput(3, 10.5, 3.5, 150.0, 6.1)
        )
    )

    val patterns = listOf(
        LoadPattern("dead", "Dead Load", LoadCategory.DEAD, 1.0),
        LoadPattern("live", "Live Load", LoadCategory.LIVE, 0.0),
        LoadPattern("eq_x", "Seismic X", LoadCategory.SEISMIC, 0.0)
    )
    val combinations = LoadCombinationEngine().generateCombinations(patterns)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Structura — Eurocode 2 & 8 Core", style = MaterialTheme.typography.titleLarge)
        Text("Concrete (${concrete.codeName}): fcd = ${"%.2f".format(fcd)} MPa")
        Text("Steel (${steel.gradeName}): fyd = ${"%.2f".format(fyd)} MPa")
        Text("Flexure As,final = ${"%.1f".format(flexure.finalTensionSteelMm2)} mm²")
        Text("EC8 T1 = ${"%.2f".format(t1)} s | Sd = ${"%.2f".format(sd)} m/s² | Vb = ${"%.1f".format(baseShear)} kN")
        Text("Top Story Shear = ${"%.1f".format(storiesResult.lastOrNull()?.cumulativeStoryShearKn ?: 0.0)} kN")
        Text("Generated Load Combinations: ${combinations.size}")
    }
}

