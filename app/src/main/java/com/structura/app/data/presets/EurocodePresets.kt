package com.structura.app.data.presets

import com.structura.app.domain.model.ConcreteClass
import com.structura.app.domain.model.SteelGrade

object EurocodePresets {
    val concreteClasses = listOf(
        ConcreteClass(codeName = "C20/25", fckMpa = 20.0, fckCubeMpa = 25.0, ecmGpa = 30.0),
        ConcreteClass(codeName = "C25/30", fckMpa = 25.0, fckCubeMpa = 30.0, ecmGpa = 31.0),
        ConcreteClass(codeName = "C30/37", fckMpa = 30.0, fckCubeMpa = 37.0, ecmGpa = 33.0),
        ConcreteClass(codeName = "C35/45", fckMpa = 35.0, fckCubeMpa = 45.0, ecmGpa = 34.0)
    )

    val steelGrades = listOf(
        SteelGrade(gradeName = "B500B", fykMpa = 500.0),
        SteelGrade(gradeName = "B500C", fykMpa = 500.0)
    )
}
