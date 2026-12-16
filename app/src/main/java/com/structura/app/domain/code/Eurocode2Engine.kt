package com.structura.app.domain.code

import com.structura.app.core.constants.EurocodeConstants
import com.structura.app.domain.model.ConcreteClass
import com.structura.app.domain.model.SteelGrade

class Eurocode2Engine(
    private val gammaC: Double = EurocodeConstants.GAMMA_C_DEFAULT,
    private val gammaS: Double = EurocodeConstants.GAMMA_S_DEFAULT
) {
    fun designConcreteStrength(concrete: ConcreteClass): Double =
        (0.85 * concrete.fckMpa) / gammaC // fcd (MPa)

    fun designSteelYieldStrength(steel: SteelGrade): Double =
        steel.fykMpa / gammaS // fyd (MPa)
}
