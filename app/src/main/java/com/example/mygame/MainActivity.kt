package com.example.mygame
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.WindowManager
import android.view.SurfaceView


class MainActivity : AppCompatActivity(), GameViewListener {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Crea una instancia de tu GameView.
        val gameView = GameView(this)

        // Establece la GameView como la vista de contenido de la actividad.
        setContentView(gameView)

        gameView.listener = this // <-- PASA LA REFERENCIA DE LA ACTIVITY A LA VISTA
        setContentView(gameView)

        // Opcional: para que la pantalla esté siempre encendida.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onExitGame() {
        finish() // Cierra la Activity y, por lo tanto, la app
    }
}