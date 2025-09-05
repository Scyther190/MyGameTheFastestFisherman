package com.example.mygame
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.graphics.Color
import android.graphics.RectF
import java.util.Random
import com.example.mygame.GameObject
import com.example.mygame.Fish
import com.example.mygame.Garbage
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.SoundPool
import android.media.AudioManager
import android.media.AudioAttributes
import android.util.Log

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private var gameState = GameState.MAIN_MENU // El juego comienza en el menú

    // El hilo del juego. Lo crearemos en el siguiente paso.
    private lateinit var gameThread: GameThread
    private val paint = android.graphics.Paint()
    private var currentObject: GameObject? = null

    private var objectSpawnTime: Long = 0 // Para el temporizador de la basura
    private val playerScores = mutableMapOf<Int, Int>() // Mapa para puntajes {jugadorId: score}
    private val playerLives = mutableMapOf<Int, Int>() // Mapa para vidas {jugadorId: vidas}

    // Estas serán tus zonas para cada jugador. Las definiremos en surfaceCreated.
    private val playerZones = mutableMapOf<Int, RectF>()

    private var winnerId: Int = -1 // -1 significa que no hay ganador aún

    private val random = Random()
    private var objectLastDisappearedTime: Long = 0

    private var fishBitmap: Bitmap? = null
    private var garbageBitmap: Bitmap? = null

    // Dentro de la clase GameView, al inicio de la clase
    private var playerIdleBitmaps: Map<Int, Bitmap?> = mapOf()
    private var playerActionBitmaps: Map<Int, Bitmap?> = mapOf()

    // Variable para controlar cuándo mostrar el estado de acción
    private val playerActionTimes = mutableMapOf<Int, Long>()
    private val ACTION_DURATION = 200L // Duración de la animación de acción en milisegundos (0.2 segundos)

    private lateinit var soundPool: SoundPool
    private lateinit var backgroundMusic: MediaPlayer

    private var soundGood: Int = 0
    private var soundBad: Int = 0
    private var soundEliminated: Int = 0
    private var soundVictory: Int = 0

    private var waterBackgroundBitmap: Bitmap? = null

    private val eliminatedPlayers = mutableSetOf<Int>()

    private val startButtonRect = RectF()
    private val exitButtonRect = RectF()

    private var activePlayers: Int = 4 // Valor predeterminado

    private val mainMenuButtonRect = RectF()

    private lateinit var menuMusic: MediaPlayer

    var listener: GameViewListener? = null // La referencia al listener

    init {
        // Agrega el Callback para que esta clase reciba los eventos de la superficie
        holder.addCallback(this)
        isFocusable = true // Para poder recibir toques
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        gameThread = GameThread(holder, this)
        gameThread.setRunning(true)
        gameThread.start()

        // Define el tamaño para el fondo de agua (para que cubra toda la pantalla)
        val displayWidth = context.resources.displayMetrics.widthPixels
        val displayHeight = context.resources.displayMetrics.heightPixels

        // Carga y redimensiona el fondo de agua
        waterBackgroundBitmap = BitmapFactory.decodeResource(resources, R.drawable.fondo_agua)
        waterBackgroundBitmap = waterBackgroundBitmap?.let { Bitmap.createScaledBitmap(it, displayWidth, displayHeight, false) }

        // Define las zonas de la pantalla para cada jugador
        val screenWidth = width.toFloat()
        val screenHeight = height.toFloat()

        val targetWidth = 300
        val targetHeight = 300

        // Carga las imágenes y las redimensiona
        val originalFishBitmap = BitmapFactory.decodeResource(resources, R.drawable.pez)
        val originalGarbageBitmap = BitmapFactory.decodeResource(resources, R.drawable.basura)

        fishBitmap = Bitmap.createScaledBitmap(originalFishBitmap, targetWidth, targetHeight, false)
        garbageBitmap = Bitmap.createScaledBitmap(originalGarbageBitmap, targetWidth, targetHeight, false)

        // Define un tamaño para las imágenes de los jugadores (asegúrate que tus PNGs tengan este tamaño)
        val playerImageWidth = 300
        val playerImageHeight = 300

        val actionWidth = 450
        val actionHeight = 400

        // Carga y redimensiona las imágenes de los jugadores en estado IDLE
        playerIdleBitmaps = mapOf(
            1 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador1_idle), playerImageWidth, playerImageHeight, false),
            2 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador2_idle), playerImageWidth, playerImageHeight, false),
            3 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador3_idle), playerImageWidth, playerImageHeight, false),
            4 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador4_idle), playerImageWidth, playerImageHeight, false)
        )

        // Carga y redimensiona las imágenes de los jugadores en estado ACTION
        playerActionBitmaps = mapOf(
            1 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador1_action), actionWidth, actionHeight, false),
            2 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador2_action), actionWidth, actionHeight, false),
            3 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador3_action), actionWidth, actionHeight, false),
            4 to Bitmap.createScaledBitmap(BitmapFactory.decodeResource(resources, R.drawable.pescador4_action), actionWidth, actionHeight, false)
        )

        playerZones[1] = RectF(0f, 0f, screenWidth / 2, screenHeight / 2) // Jugador 1: superior izquierda
        playerZones[2] = RectF(screenWidth / 2, 0f, screenWidth, screenHeight / 2) // Jugador 2: superior derecha
        playerZones[3] = RectF(0f, screenHeight / 2, screenWidth / 2, screenHeight) // Jugador 3: inferior izquierda
        playerZones[4] = RectF(screenWidth / 2, screenHeight / 2, screenWidth, screenHeight) // Jugador 4: inferior derecha

        // Inicializa las vidas y puntajes de los jugadores
        for (i in 1..4) {
            playerLives[i] = 3
            playerScores[i] = 0
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(10)
            .setAudioAttributes(audioAttributes)
            .build()

        soundGood = soundPool.load(context, R.raw.sonido_bueno, 1)
        soundBad = soundPool.load(context, R.raw.sonido_malo, 1)
        soundEliminated = soundPool.load(context, R.raw.sonido_eliminado, 1)
        soundVictory = soundPool.load(context, R.raw.sonido_victoria, 1)

        // Inicializa la música de fondo del juego
        backgroundMusic = MediaPlayer.create(context, R.raw.musica_fondo)
        backgroundMusic.isLooping = true

        // Inicializa la música del menú
        menuMusic = MediaPlayer.create(context, R.raw.musica_menu)
        menuMusic.isLooping = true
        menuMusic.start() // Inicia la música del menú al principio
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // Este método se usa si la pantalla cambia de tamaño (por ejemplo, al rotar el teléfono).
        // Por ahora, no haremos nada aquí.
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // La superficie se destruye, por ejemplo, cuando la app se cierra.
        // Detenemos el hilo de forma segura.
        var retry = true
        gameThread.setRunning(false)
        while (retry) {
            try {
                gameThread.join()
                retry = false
            } catch (e: InterruptedException) {
                // Reintentar si se interrumpe
            }
        }
        soundPool.release()
        backgroundMusic.release()
        menuMusic.release()
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        // Solo responde al toque inicial
        if (event?.actionMasked == MotionEvent.ACTION_DOWN) {
            val touchX = event.x
            val touchY = event.y

            when (gameState) {
                GameState.MAIN_MENU -> {
                    // Lógica para los botones del menú
                    if (startButtonRect.contains(touchX, touchY)) {
                        gameState = GameState.PLAYER_SELECTION // Cambia el estado
                    } else if (exitButtonRect.contains(touchX, touchY)) {
                        listener?.onExitGame()
                    }
                }

                GameState.RUNNING -> {
                    var touchingPlayerId = -1
                    for (i in 1..4) {
                        // Solo revisa la zona si el jugador tiene vidas
                        if ((playerLives[i] ?: 0) > 0) {
                            val zone = playerZones[i] ?: continue
                            if (zone.contains(touchX, touchY)) {
                                touchingPlayerId = i
                                break
                            }
                        }
                    }

                    if (touchingPlayerId != -1) {
                        processCapture(touchingPlayerId)
                    }

                    // --- Lógica de toque para el boton menu ---
                    if (mainMenuButtonRect.contains(touchX, touchY)) {
                        gameState = GameState.MAIN_MENU
                        backgroundMusic.pause() // Pausa la música del juego
                        menuMusic.start() // Inicia la música del menú
                    }
                }

                GameState.PLAYER_SELECTION -> {
                    // Necesitas declarar los RectF para los botones de jugador
                    val buttonWidth = 300f
                    val buttonHeight = 100f
                    val buttonMargin = 40f

                    val button2PlayersRect = RectF(
                        width / 2f - buttonWidth / 2f,
                        height / 2f - buttonHeight / 2f - (buttonHeight + buttonMargin),
                        width / 2f + buttonWidth / 2f,
                        height / 2f + buttonHeight / 2f - (buttonHeight + buttonMargin)
                    )
                    val button3PlayersRect = RectF(
                        width / 2f - buttonWidth / 2f,
                        height / 2f - buttonHeight / 2f,
                        width / 2f + buttonWidth / 2f,
                        height / 2f + buttonHeight / 2f
                    )
                    val button4PlayersRect = RectF(
                        width / 2f - buttonWidth / 2f,
                        height / 2f + buttonHeight / 2f + buttonMargin,
                        width / 2f + buttonWidth / 2f,
                        height / 2f + 3 * buttonHeight / 2f + buttonMargin
                    )

                    if (button2PlayersRect.contains(touchX, touchY)) {
                        activePlayers = 2 // Asigna el número de jugadores
                        menuMusic.pause()
                        resetGame(numPlayers = 2) // Llama a resetGame con el número de jugadores
                    } else if (button3PlayersRect.contains(touchX, touchY)) {
                        activePlayers = 3
                        resetGame(numPlayers = 3)
                        menuMusic.pause()
                    } else if (button4PlayersRect.contains(touchX, touchY)) {
                        activePlayers = 4
                        resetGame(numPlayers = 4)
                        menuMusic.pause()
                    }

                }
                GameState.GAME_OVER -> {
                    val touchX = event?.x ?: return true
                    val touchY = event?.y ?: return true

                    // Reutiliza las variables de tamaño para el RectF
                    val buttonWidth = 200f
                    val buttonHeight = 80f
                    val restartButtonRect = RectF(
                        width / 2f - buttonWidth / 2f,
                        height - buttonHeight - 20f,
                        width / 2f + buttonWidth / 2f,
                        height - 20f
                    )

                    if (restartButtonRect.contains(touchX, touchY)) {
                        // El juego solo se reinicia al tocar el botón
                        resetGame(numPlayers = activePlayers)
                        menuMusic.pause()
                        backgroundMusic.start() // Y la del juego debería iniciar
                    }
                }
            }
        }
        return true
    }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)

        // Si el juego está en marcha, dibuja todos los elementos
        when (gameState) {
            GameState.RUNNING -> {
                // Limpia la pantalla con un color de fondo
                canvas.drawColor(Color.LTGRAY)

                // 1. Dibuja el fondo de agua que cubre toda la pantalla.
                waterBackgroundBitmap?.let {
                    canvas.drawBitmap(it, 0f, 0f, null)
                } ?: canvas.drawColor(Color.BLUE)

                // 2. Dibuja las áreas de madera para los muelles verticales.
                // Asegúrate de tener una imagen de madera adecuada en tu carpeta drawable.
                val woodBitmap = BitmapFactory.decodeResource(resources, R.drawable.fondo_madera)

                // Define las dimensiones de los muelles verticales
                val woodWidth = 250f // El ancho de las tablas
                val woodHeight = height.toFloat() // El alto será el de la pantalla

                val scaledWoodBitmap =
                    Bitmap.createScaledBitmap(
                        woodBitmap,
                        woodWidth.toInt(),
                        woodHeight.toInt(),
                        false
                    )

                // Dibuja el muelle de la izquierda (para los Jugadores 1 y 3)
                canvas.drawBitmap(scaledWoodBitmap, 130f, 0f, null)

                // Dibuja el muelle de la derecha (para los Jugadores 2 y 4)
                canvas.drawBitmap(scaledWoodBitmap, width - woodWidth - 130, 0f, null)

                // 3. Dibuja el objeto central (pez o basura) en el área de agua.
                currentObject?.let {
                    fishBitmap?.let { fishBmp ->
                        garbageBitmap?.let { garbageBmp ->
                            val bitmapToDraw = if (it is Fish) fishBmp else garbageBmp

                            val drawX = it.x - (bitmapToDraw.width / 2) + 35
                            val drawY = it.y - (bitmapToDraw.height / 2)

                            canvas.drawBitmap(bitmapToDraw, drawX, drawY, null)
                        }
                    }
                }

                // 4. Dibuja las imágenes de los jugadores en las esquinas.
                // Dibuja las imágenes de los jugadores (solo los activos y cerca del centro)
                for ((playerId, lives) in playerLives) {
                    if (lives > 0) { // Solo si el jugador está activo
                        val bitmapToDraw: Bitmap? = if (playerActionTimes.containsKey(playerId) &&
                            System.currentTimeMillis() - (playerActionTimes[playerId] ?: 0L) < ACTION_DURATION) {
                            playerActionBitmaps[playerId]
                        } else {
                            playerIdleBitmaps[playerId]
                        }

                        bitmapToDraw?.let { bitmap ->
                            val zone = playerZones[playerId] ?: return@let // Asegurarse de que la zona exista

                            var xPos: Float
                            var yPos: Float

                            // Posiciona al pescador cerca del centro, sobre la madera
                            when (playerId) {
                                1 -> { // Jugador 1 (Arriba izquierda)
                                    xPos = zone.left + (zone.width() - bitmap.width) / 2
                                    yPos = (height / 2f) - bitmap.height - 50f // Ajuste para subir un poco sobre la madera
                                }
                                2 -> { // Jugador 2 (Arriba derecha)
                                    xPos = zone.left + (zone.width() - bitmap.width) / 2
                                    yPos = (height / 2f) - bitmap.height - 50f // Ajuste para subir un poco sobre la madera
                                }
                                3 -> { // Jugador 3 (Abajo izquierda)
                                    xPos = zone.left + (zone.width() - bitmap.width) / 2
                                    yPos = (height / 2f) + 50f // Ajuste para bajar un poco sobre la madera
                                }
                                4 -> { // Jugador 4 (Abajo derecha)
                                    xPos = zone.left + (zone.width() - bitmap.width) / 2
                                    yPos = (height / 2f) + 50f // Ajuste para bajar un poco sobre la madera
                                }
                                else -> { // Fallback, no debería ocurrir si playerLives solo tiene 1-4
                                    xPos = zone.left + (zone.width() - bitmap.width) / 2
                                    yPos = zone.top + (zone.height() - bitmap.height) / 2
                                }
                            }
                            canvas.drawBitmap(bitmap, xPos, yPos, null)
                        }
                    }
                }

                // Dibuja los puntajes y vidas de los jugadores activos
                val textPaint = Paint().apply {
                    color = Color.WHITE
                    textSize = 40f
                    textAlign = Paint.Align.CENTER
                }

                for ((playerId, lives) in playerLives) {
                    if (lives > 0) {
                        // Asume que tienes las coordenadas para cada jugador
                        when (playerId) {
                            1 -> {
                                canvas.drawText("Puntaje: ${playerScores[1]}", 100f, 50f, textPaint)
                                canvas.drawText("Vidas: $lives", 100f, 100f, textPaint)
                            }
                            2 -> {
                                canvas.drawText("Puntaje: ${playerScores[2]}", width - 100f, 50f, textPaint)
                                canvas.drawText("Vidas: $lives", width - 100f, 100f, textPaint)
                            }
                            3 -> {
                                canvas.drawText("Puntaje: ${playerScores[3]}", 100f, height - 100f, textPaint)
                                canvas.drawText("Vidas: $lives", 100f, height - 50f, textPaint)
                            }
                            4 -> {
                                canvas.drawText("Puntaje: ${playerScores[4]}", width - 100f, height - 100f, textPaint)
                                canvas.drawText("Vidas: $lives", width - 100f, height - 50f, textPaint)
                            }
                        }
                    }
                }

                // --- Dibuja el botón de "Menú Principal" ---
                val buttonPaint = Paint().apply {
                    color = Color.DKGRAY
                    style = Paint.Style.FILL
                }
                val textPaintMenu = Paint().apply {
                    color = Color.WHITE
                    textSize = 30f
                    textAlign = Paint.Align.CENTER
                }

                val buttonWidth = 200f
                val buttonHeight = 80f

                mainMenuButtonRect.set(
                    width / 2f - buttonWidth / 2f,
                    height - buttonHeight - 20f, // 20f de margen inferior
                    width / 2f + buttonWidth / 2f,
                    height - 20f
                )
                canvas.drawRect(mainMenuButtonRect, buttonPaint)
                canvas.drawText("Menú", mainMenuButtonRect.centerX(), mainMenuButtonRect.centerY() + 10f, textPaintMenu)

                // Dibuja el mensaje "ELIMINADO"
                for (i in 1..4) {
                    val lives = playerLives[i] ?: 0
                    if (lives <= 0) {
                        val eliminatedStrokePaint = Paint().apply {
                            style = Paint.Style.STROKE
                            strokeWidth = 3f
                            color = Color.BLACK
                            textSize = 50f
                            textAlign = Paint.Align.CENTER
                        }
                        val eliminatedFillPaint = Paint().apply {
                            style = Paint.Style.FILL
                            color = Color.GRAY // Color de texto para "ELIMINADO"
                            textSize = 50f
                            textAlign = Paint.Align.CENTER
                        }

                        val zone = playerZones[i] ?: continue
                        val xPos = zone.centerX()
                        val yPos = zone.centerY()
                        canvas.drawText("ELIMINADO", xPos, yPos, eliminatedStrokePaint)
                        canvas.drawText("ELIMINADO", xPos, yPos, eliminatedFillPaint)
                    }
                }
            }

            GameState.MAIN_MENU -> {
                canvas.drawColor(Color.LTGRAY) // Fondo del menú

                // Dibuja el título del juego
                val titlePaint = Paint().apply {
                    color = Color.BLACK
                    textSize = 100f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("Mi Juego de Pesca", width / 2f, height / 2f - 200f, titlePaint)

                // --- Dibuja los botones del menú ---
                val buttonPaint = Paint().apply {
                    color = Color.DKGRAY
                    style = Paint.Style.FILL
                }
                val textPaint = Paint().apply {
                    color = Color.WHITE
                    textSize = 60f
                    textAlign = Paint.Align.CENTER
                }

                // *** DECLARAMOS LAS DIMENSIONES AQUÍ ***
                val buttonWidth = 400f
                val buttonHeight = 100f
                val buttonMargin = 40f // Separación entre los botones

                // Botón "Iniciar"
                startButtonRect.set(
                    width / 2f - buttonWidth / 2f,
                    height / 2f - buttonHeight / 2f,
                    width / 2f + buttonWidth / 2f,
                    height / 2f + buttonHeight / 2f
                )
                canvas.drawRect(startButtonRect, buttonPaint)
                canvas.drawText(
                    "Iniciar",
                    startButtonRect.centerX(),
                    startButtonRect.centerY() + 20f,
                    textPaint
                )

                // Botón "Salir"
                exitButtonRect.set(
                    width / 2f - buttonWidth / 2f,
                    height / 2f + buttonHeight / 2f + buttonMargin,
                    width / 2f + buttonWidth / 2f,
                    height / 2f + 3 * buttonHeight / 2f + buttonMargin
                )
                canvas.drawRect(exitButtonRect, buttonPaint)
                canvas.drawText(
                    "Salir",
                    exitButtonRect.centerX(),
                    exitButtonRect.centerY() + 20f,
                    textPaint
                )
            }

            GameState.PLAYER_SELECTION -> {
                canvas.drawColor(Color.parseColor("#4286f4")) // Un color de fondo azul para diferenciar

                val titlePaint = Paint().apply {
                    color = Color.WHITE
                    textSize = 60f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("Selecciona el número de jugadores", width / 2f, height / 2f - 300f, titlePaint)

                val buttonPaint = Paint().apply {
                    color = Color.DKGRAY
                    style = Paint.Style.FILL
                }
                val textPaint = Paint().apply {
                    color = Color.WHITE
                    textSize = 60f
                    textAlign = Paint.Align.CENTER
                }

                val buttonWidth = 450f
                val buttonHeight = 100f
                val buttonMargin = 40f

                // Botón de 2 jugadores
                val button2PlayersRect = RectF(
                    width / 2f - buttonWidth / 2f,
                    height / 2f - buttonHeight / 2f - (buttonHeight + buttonMargin),
                    width / 2f + buttonWidth / 2f,
                    height / 2f + buttonHeight / 2f - (buttonHeight + buttonMargin)
                )
                canvas.drawRect(button2PlayersRect, buttonPaint)
                canvas.drawText("2 Jugadores", button2PlayersRect.centerX(), button2PlayersRect.centerY() + 20f, textPaint)

                // Botón de 3 jugadores
                val button3PlayersRect = RectF(
                    width / 2f - buttonWidth / 2f,
                    height / 2f - buttonHeight / 2f,
                    width / 2f + buttonWidth / 2f,
                    height / 2f + buttonHeight / 2f
                )
                canvas.drawRect(button3PlayersRect, buttonPaint)
                canvas.drawText("3 Jugadores", button3PlayersRect.centerX(), button3PlayersRect.centerY() + 20f, textPaint)

                // Botón de 4 jugadores
                val button4PlayersRect = RectF(
                    width / 2f - buttonWidth / 2f,
                    height / 2f + buttonHeight / 2f + buttonMargin,
                    width / 2f + buttonWidth / 2f,
                    height / 2f + 3 * buttonHeight / 2f + buttonMargin
                )
                canvas.drawRect(button4PlayersRect, buttonPaint)
                canvas.drawText("4 Jugadores", button4PlayersRect.centerX(), button4PlayersRect.centerY() + 20f, textPaint)
            }

            GameState.GAME_OVER -> {
                canvas.drawColor(Color.WHITE)
                if (winnerId != -1) {
                    val message = "¡El Jugador $winnerId ha ganado!"
                    val messagePaint = Paint().apply {
                        color = Color.BLACK
                        textSize = 80f
                        textAlign = Paint.Align.CENTER
                    }
                    val xPos = width / 2f
                    val yPos = height / 2f
                    canvas.drawText(message, xPos, yPos, messagePaint)

                    // --- Dibujar el botón de Reiniciar ---
                    val buttonText = "Toca para Reiniciar"
                    val buttonPaint = Paint().apply {
                        color = Color.DKGRAY
                        textSize = 50f
                        textAlign = Paint.Align.CENTER
                    }
                    val buttonXPos = width / 2f
                    val buttonYPos = yPos + 100f // Dibuja el texto debajo del mensaje de victoria
                    canvas.drawText(buttonText, buttonXPos, buttonYPos, buttonPaint)
                }

                // --- Dibuja el botón de "Reiniciar" ---
                val buttonPaint = Paint().apply {
                    color = Color.DKGRAY
                    style = Paint.Style.FILL
                }
                val textPaint = Paint().apply {
                    color = Color.WHITE
                    textSize = 30f
                    textAlign = Paint.Align.CENTER
                }

                val buttonWidth = 200f
                val buttonHeight = 80f

                val restartButtonRect = RectF(
                    width / 2f - buttonWidth / 2f,
                    height - buttonHeight - 20f, // Mismo posicionamiento que el botón de menú
                    width / 2f + buttonWidth / 2f,
                    height - 20f
                )
                canvas.drawRect(restartButtonRect, buttonPaint)
                canvas.drawText("Reiniciar", restartButtonRect.centerX(), restartButtonRect.centerY() + 10f, textPaint)
            }
        }

    }

    private fun processCapture(playerId: Int) {
        // Si no hay un objeto en pantalla, ignora el toque.
        if (currentObject == null) {
            return
        }

        // Si el jugador ya ha sido eliminado, ignora el toque.
        val currentLives = playerLives[playerId] ?: 0
        if (currentLives <= 0) {
            return
        }

        // Procesa la captura según el tipo de objeto.
        when (currentObject) {
            is Fish -> {
                val currentScore = playerScores[playerId] ?: 0
                playerScores[playerId] = currentScore + 1
                soundPool.play(soundGood, 1f, 1f, 0, 0, 1f) // Reproduce el sonido de éxito

                // Si el objeto es un pez, lo eliminamos y marcamos el tiempo de desaparición.
                currentObject = null
                objectLastDisappearedTime = System.currentTimeMillis()
            }
            is Garbage -> {
                // Si el objeto es basura, le bajamos una vida al jugador.
                if (currentLives > 0) {
                    playerLives[playerId] = currentLives - 1
                }
                soundPool.play(soundBad, 1f, 1f, 0, 0, 1f) // Reproduce el sonido de fallo
                // Al ser capturada, la basura también debe desaparecer.

                // --- LÓGICA CLAVE PARA ELIMINADO ---
                // Verifica si el jugador se quedó sin vidas Y no ha sido marcado como eliminado aún.
                if ((playerLives[playerId] ?: 0) <= 0 && !eliminatedPlayers.contains(playerId)) {
                    soundPool.play(soundEliminated, 1f, 1f, 0, 0, 1f)
                    eliminatedPlayers.add(playerId) // Marca al jugador como eliminado
                }

                currentObject = null
                objectLastDisappearedTime = System.currentTimeMillis()
            }
        }

        // Registra el tiempo en que este jugador realizó una acción
        playerActionTimes[playerId] = System.currentTimeMillis()

    }

    fun update() {
        // Si el juego está en estado de Game Over, no hagas nada
        if (gameState == GameState.GAME_OVER) {
            return
        }

        // Si no hay un objeto, generamos uno nuevo.
        if (currentObject == null) {
            // Pequeña pausa de 200ms antes de generar el siguiente
            if (System.currentTimeMillis() - objectLastDisappearedTime > 200) {
                spawnObject()
                // El tiempo de vida de la basura ahora es aleatorio.
                // Por ejemplo, entre 1 y 3 segundos.
                val garbageTime = random.nextInt(2000) + 1000 // Valor entre 1000 y 3000
                objectSpawnTime = System.currentTimeMillis() + garbageTime
            }
        } else {
            // Si hay un objeto, y es basura...
            if (currentObject is Garbage) {
                // Comprobamos si el tiempo actual ha superado el tiempo de aparición + el tiempo de vida.
                if (System.currentTimeMillis() > objectSpawnTime) {
                    currentObject = null
                    objectLastDisappearedTime = System.currentTimeMillis()
                }
            }
        }

        // --- Lógica de Fin del Juego ---
        val scoreToWin = 5

        // Condición 1: Victoria por puntaje
        for ((playerId, score) in playerScores) {
            if (score >= scoreToWin) {
                this.winnerId = playerId
                gameState = GameState.GAME_OVER
                backgroundMusic.pause() // Pausa la música de fondo
                soundPool.play(soundVictory, 1f, 1f, 0, 0, 1f) // Reproduce el sonido de victoria
                return
            }
        }

        // Condición 2: Victoria por último en pie
        var playersWithLives = 0
        // Revisa a todos los jugadores, sin importar la configuración inicial
        for (i in 1..4) {
            if ((playerLives[i] ?: 0) > 0) {
                playersWithLives++
            }
        }

        // Si solo queda un jugador con vidas, se activa la condición de victoria
        if (playersWithLives == 1) {
            for (i in 1..4) {
                if ((playerLives[i] ?: 0) > 0) {
                    this.winnerId = i
                    gameState = GameState.GAME_OVER
                    backgroundMusic.pause()
                    soundPool.play(soundVictory, 1f, 1f, 0, 0, 1f)
                    return
                }
            }
        }
    }

    // Método para generar un nuevo objeto (pez o basura) en el centro de la pantalla
    private fun spawnObject() {
        val screenWidth = width.toFloat()
        val screenHeight = height.toFloat()

        // Define un tamaño para los objetos. Puedes ajustar este valor.
        val objectSize = 100f

        // La posición central, ajustada para que el objeto quede centrado
        val centerX = (screenWidth - objectSize) / 2
        val centerY = (screenHeight - objectSize) / 2

        // Decide aleatoriamente si será un pez o basura
        // 'Math.random()' devuelve un valor entre 0.0 y 1.0.
        // Si es mayor a 0.5, será un pez; si no, será basura.
        currentObject = if (Math.random() > 0.5) {
            Fish(centerX, centerY, objectSize, objectSize)
        } else {
            Garbage(centerX, centerY, objectSize, objectSize)
        }
    }

    private fun resetGame(numPlayers: Int) {
        // Restablece los puntajes y las vidas de todos los jugadores a 0
        for (i in 1..4) {
            playerScores[i] = 0
            playerLives[i] = 0
        }

        // Asigna vidas solo a los jugadores seleccionados
        when (numPlayers) {
            2 -> {
                // Asigna vidas a los jugadores 1 y 4 (esquinas opuestas)
                playerLives[1] = 3
                playerLives[4] = 3
            }
            3 -> {
                // Asigna vidas a los jugadores 1, 2 y 3
                playerLives[1] = 3
                playerLives[2] = 3
                playerLives[3] = 3
            }
            4 -> {
                // Asigna vidas a todos los jugadores
                for (i in 1..4) {
                    playerLives[i] = 3
                }
            }
        }

        // Resetea el ganador y los objetos
        winnerId = -1
        currentObject = null
        // Resetea el tiempo de desaparición del último objeto
        objectLastDisappearedTime = 0
        gameState = GameState.RUNNING // Cambia el estado
        eliminatedPlayers.clear() // Vacía la lista de jugadores eliminados
        backgroundMusic.start()
    }
}