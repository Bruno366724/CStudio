package com.example.cstudio.brush

// Centraliza los pinceles disponibles para la aplicación.
object Brushes {
    val PENCIL = Brush(
        name = "Pincel",
        minWidthRatio = 0.15f,
        usesPressure = true,
        isEraser = false
    )
    val ERASER = Brush(
        name = "Borrador",
        minWidthRatio = 0.15f,
        usesPressure = true,
        isEraser = true
    )

    val LEAD_PENCIL = Brush(
        name = "Lápiz",
        minWidthRatio = 0.1f,
        usesPressure = true,
        isEraser = false,
        opacityMultiplier = 0.9f
    )
    val INK = Brush(
        name = "Tinta",
        minWidthRatio = 0.45f,
        usesPressure = true,
        isEraser = false
    )
    val WATERCOLOR = Brush(
        name = "Acuarela",
        minWidthRatio = 0.2f,
        usesPressure = true,
        isEraser = false,
        opacityMultiplier = 0.38f,
        blurRadiusRatio = 0.18f
    )
    val AIRBRUSH = Brush(
        name = "Aerógrafo",
        minWidthRatio = 0.2f,
        usesPressure = true,
        isEraser = false,
        opacityMultiplier = 0.24f,
        blurRadiusRatio = 0.65f
    )

    val available = listOf(PENCIL, LEAD_PENCIL, INK, WATERCOLOR, AIRBRUSH)
}
