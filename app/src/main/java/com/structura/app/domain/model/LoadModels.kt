package com.structura.app.domain.model

enum class LoadCategory {
    DEAD,        // G أحمال ميتة
    LIVE,        // Q أحمال حية
    WIND,        // W أحمال رياح
    SEISMIC      // E أحمال زلزالية
}

data class LoadPattern(
    val id: String,
    val name: String,
    val category: LoadCategory,
    val selfWeightMultiplier: Double = 0.0 // مثل 1.0 لحالة الوزن الذاتي
)
