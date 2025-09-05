package com.example.mygame
import android.graphics.Color

// Clase para los peces, que son objetos positivos.
class Fish(
    x: Float,
    y: Float,
    width: Float,
    height: Float
) : GameObject(x, y, width, height) {

    // Color del pez para el dibujo. Usaremos un color verde.
    val color: Int = Color.GREEN
}