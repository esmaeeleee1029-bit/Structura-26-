package com.structura.app.domain.model

data class ConcreteClass(
    val codeName: String,      // مثال: "C25/30" أو "C30/37"
    val fckMpa: Double,        // المقاومة الأسطوانية المميزة (MPa)
    val fckCubeMpa: Double,    // المقاومة المكعبة المميزة (MPa)
    val ecmGpa: Double         // معامل المرونة المتوسط (GPa)
)

data class SteelGrade(
    val gradeName: String,     // مثال: "B500B" أو "B500C"
    val fykMpa: Double,        // إجهاد الخضوع المميز (MPa)
    val esGpa: Double = 200.0  // معامل مرونة حديد التسليح (GPa)
)
