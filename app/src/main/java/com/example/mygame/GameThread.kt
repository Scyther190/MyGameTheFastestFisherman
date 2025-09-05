package com.example.mygame

import android.graphics.Canvas
import android.view.SurfaceHolder

class GameThread(private val surfaceHolder: SurfaceHolder, private val gameView: GameView) : Thread() {

    private var isRunning: Boolean = false

    fun setRunning(running: Boolean) {
        isRunning = running
    }

    override fun run() {
        var canvas: Canvas? = null
        while (isRunning) {
            try {
                // Bloquea el canvas para dibujar
                canvas = surfaceHolder.lockCanvas()
                synchronized(surfaceHolder) {
                    // Llama a los métodos de actualización y dibujo
                    gameView.update()
                    gameView.draw(canvas)
                }
            } finally {
                // Desbloquea el canvas y lo muestra
                if (canvas != null) {
                    surfaceHolder.unlockCanvasAndPost(canvas)
                }
            }
        }
    }

    fun getIsRunning(): Boolean {
        return isRunning
    }
}