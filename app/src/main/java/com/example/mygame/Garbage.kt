package com.example.mygame
import android.graphics.Color

// Clase para la basura, que son objetos negativos.
class Garbage(
    x: Float,
    y: Float,
    width: Float,
    height: Float
) : GameObject(x, y, width, height) {

    // Color de la basura. Usaremos un color rojo.
    val color: Int = Color.RED
}