package com.structura.app.core.constants

object EurocodeConstants {
    // معاملات الأمان الجزئية للخرسانة والحديد (القيم الموصى بها في EN 1992-1-1)
    const val GAMMA_C_DEFAULT = 1.50
    const val GAMMA_S_DEFAULT = 1.15

    // معاملات الأحمال النموذجية (ULS / SLS)
    const val GAMMA_G_SUP_DEFAULT = 1.35
    const val GAMMA_G_INF_DEFAULT = 1.00
    const val GAMMA_Q_DEFAULT = 1.50

    // قيم مرجعية لمستويات المطاوعة في EN 1998-1
    const val Q_FACTOR_DCL = 1.5
    const val Q_FACTOR_DCM_FRAME = 3.0
    const val Q_FACTOR_DCH_FRAME = 4.5
}
