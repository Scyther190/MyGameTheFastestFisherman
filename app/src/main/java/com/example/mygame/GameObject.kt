package com.example.mygame
import android.graphics.RectF

// Clase base para los objetos del juego.
// 'RectF' es útil para manejar la posición y los límites.
open class GameObject(
    var x: Float,
    var y: Float,
    var width: Float,
    var height: Float
) {
    // Un rectángulo que representa los límites del objeto
    val bounds: RectF = RectF(x, y, x + width, y + height)

    // Método para actualizar los límites del objeto
    fun updateBounds() {
        bounds.set(x, y, x + width, y + height)
    }
}