package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.mir2.ui.HudJoystick
import com.mir2.ui.WalkRunToggle
import com.mir2.ui.SkillBar
import com.mir2.ui.InventoryGrid
import com.mir2.ui.MiniMap
import com.mir2.objects.Drawable
import com.mir2.objects.HumanAnimation
import com.mir2.objects.SpriteAnimator
import com.mir2.shared.MovementCodec
import java.util.concurrent.atomic.AtomicReference

class SceneGame(
    private val onMove: (direction: Int, x: Int, y: Int, running: Boolean) -> Unit = { _, _, _, _ -> },
    mapRenderer: MapSceneRenderer? = null,
    playerInfo: com.mir2.net.PlayerInfo? = null,
    initialX: Int = 100,
    initialY: Int = 100,
    frameForHandle: (Int) -> android.graphics.Bitmap? = { null },
    private val frameForLibrary: (String, Int) -> android.graphics.Bitmap? = { _, _ -> null },
    private val frameOffsetForLibrary: (String, Int) -> Pair<Int, Int>? = { _, _ -> null },
    private val onMapPreloadRegion: (centerX: Int, centerY: Int) -> Unit = { _, _ -> },
    private val onMapPreloadCancel: () -> Unit = {}
) : Scene {
    @Volatile private var mapRenderer: MapSceneRenderer? = mapRenderer
    @Volatile private var miniMap: MiniMap? = mapRenderer?.map?.let { MiniMap(it) }
    @Volatile private var lastPreloadRegion: Pair<Int, Int>? = null

    @Synchronized
    private fun requestMapPreload() {
        val map = mapRenderer?.map ?: return
        val regionX = playerX.toInt().coerceAtLeast(0) / 6
        val regionY = playerY.toInt().coerceAtLeast(0) / 6
        val region = regionX to regionY
        if (lastPreloadRegion == region) return
        lastPreloadRegion = region
        onMapPreloadRegion(
            (regionX * 6 + 3).coerceAtMost(map.width - 1),
            (regionY * 6 + 3).coerceAtMost(map.height - 1)
        )
    }

    @Synchronized
    fun updateMapRenderer(value: MapSceneRenderer?) {
        mapRenderer = value
        lastPreloadRegion = null
        miniMap = value?.map?.let { MiniMap(it) }
        value?.map?.let { map ->
            val spawn = map.nearestPassable(playerX.toInt(), playerY.toInt())
            if (spawn != null) {
                playerX = spawn.x
                playerY = spawn.y
                lastSentX = spawn.x.toInt()
                lastSentY = spawn.y.toInt()
                statusText = ""
            } else {
                // Do not clamp an invalid spawn onto the map edge: that edge may
                // itself be blocked. Keep the last known coordinates and surface
                // the map/spawn inconsistency instead of creating an illegal cell.
                statusText = "出生点无效或附近没有可通行位置"
            }
        }
        requestMapPreload()
    }

    val joystick = HudJoystick()
    val walkRun = WalkRunToggle()
    val skillBar = SkillBar(bitmapFor = frameForHandle)
    val inventory = InventoryGrid(bitmapFor = frameForHandle)
    val objectLayer = ObjectLayer()
    val doorLayer = DoorLayer()
    val bodyLayer = BodyLayer()
    val effectLayer = EffectLayer()
    val weatherLayer = WeatherLayer()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    @Volatile var playerX = initialX.toFloat().coerceIn(0f, (mapRenderer?.map?.width?.minus(1) ?: 255).coerceAtLeast(0).toFloat())
        private set
    @Volatile var playerY = initialY.toFloat().coerceIn(0f, (mapRenderer?.map?.height?.minus(1) ?: 255).coerceAtLeast(0).toFloat())
        private set

    init {
        requestMapPreload()
    }

    override fun onEnter() {
        requestMapPreload()
    }

    /** Resume may follow a cancelled background preload while the scene remains active. */
    @Synchronized
    fun resumeMapPreload() {
        lastPreloadRegion = null
        requestMapPreload()
    }

    override fun onExit() {
        cancelInput()
        onMapPreloadCancel()
    }
    private var movementSendAccumulator = 0L
    private enum class PlayerAnimation { STAND, WALK, RUN }
    private val playerAnimator = SpriteAnimator()
    @Volatile private var animationClockMs = 0L
    @Volatile private var animationStartTimeMs = 0L
    @Volatile private var playerAnimation = PlayerAnimation.STAND
    private data class ActionState(
        val dead: Boolean = false,
        val clip: com.mir2.objects.AnimationClip? = null,
        val startedAtMs: Long = 0L
    )
    private val actionState = AtomicReference(ActionState())
    private val pendingServerPosition = AtomicReference<MovementCodec.Position?>(null)
    private var lastSentX = initialX
    private var lastSentY = initialY
    @Volatile private var runTogglePointerId: Int? = null
    @Volatile private var playerName = playerInfo?.name ?: "测试勇者"
    @Volatile private var playerHp = playerInfo?.hp ?: 100
    @Volatile private var playerMaxHp = playerInfo?.maxHp ?: 100
    @Volatile private var playerMp = playerInfo?.mp ?: 50
    @Volatile private var playerMaxMp = playerInfo?.maxMp ?: 50
    @Volatile private var statusText: String = ""
    @Volatile private var facingDirection: Int = 0

    fun showStatus(value: String) { statusText = value }

    /** Starts a one-shot original human action; movement animation resumes when it ends. */
    fun playHumanAction(clip: com.mir2.objects.AnimationClip) {
        val startedAt = animationClockMs
        actionState.updateAndGet { current ->
            if (current.dead) current else ActionState(dead = false, clip = clip, startedAtMs = startedAt)
        }
    }

    fun playAttack() = playHumanAction(HumanAnimation.HIT)
    fun playHeavyAttack() = playHumanAction(HumanAnimation.HEAVY_HIT)
    fun playBigAttack() = playHumanAction(HumanAnimation.BIG_HIT)
    fun playSpell() = playHumanAction(HumanAnimation.SPELL)
    fun playSitDown() = playHumanAction(HumanAnimation.SIT)
    fun playStruck() = playHumanAction(HumanAnimation.STRUCK)

    fun playDeath() {
        actionState.set(ActionState(dead = true, clip = HumanAnimation.DIE, startedAtMs = animationClockMs))
    }

    fun playAlive() {
        actionState.set(ActionState())
        playerAnimation = PlayerAnimation.STAND
        animationStartTimeMs = animationClockMs
    }

    /** Network callbacks enqueue authoritative coordinates; the logic loop applies them. */
    fun applyServerPosition(x: Int, y: Int) {
        statusText = ""
        pendingServerPosition.set(MovementCodec.Position(x, y))
    }

    fun updatePlayerInfo(info: com.mir2.net.PlayerInfo) {
        playerName = info.name
        playerHp = info.hp
        playerMaxHp = info.maxHp
        playerMp = info.mp
        playerMaxMp = info.maxMp
    }

    fun pointerDown(pointerId: Int, x: Float, y: Float): Boolean {
        if (walkRun.hit(x, y)) {
            runTogglePointerId = pointerId
            return true
        }
        return joystick.pointerDown(pointerId, x, y)
    }

    fun pointerMove(pointerId: Int, x: Float, y: Float) {
        joystick.pointerMove(pointerId, x, y)
    }

    fun pointerUp(pointerId: Int) {
        if (runTogglePointerId == pointerId) runTogglePointerId = null
        val wasPressed = joystick.isPressed
        val releaseDirection = joystick.vector.direction8
        joystick.pointerUp(pointerId)
        if (wasPressed && !joystick.isPressed) flushPendingMovement(releaseDirection)
    }

    /** Clears held controls when the surface or Activity loses input focus. */
    fun cancelInput() {
        runTogglePointerId = null
        joystick.pointerUp()
        movementSendAccumulator = 0L
    }

    fun pointerUp() {
        runTogglePointerId = null
        val wasPressed = joystick.isPressed
        val releaseDirection = joystick.vector.direction8
        joystick.pointerUp()
        if (wasPressed) flushPendingMovement(releaseDirection)
    }

    private fun flushPendingMovement(direction: Int) {
        val targetX = playerX.toInt()
        val targetY = playerY.toInt()
        if (targetX != lastSentX || targetY != lastSentY) {
            val netDirection = MovementCodec.direction8(
                (targetX - lastSentX).toFloat(),
                (targetY - lastSentY).toFloat()
            )
            onMove(netDirection.takeIf { it in 0..7 } ?: direction.takeIf { it in 0..7 } ?: facingDirection,
                targetX, targetY, walkRun.isRunning)
            lastSentX = targetX
            lastSentY = targetY
        }
        movementSendAccumulator = 0L
    }

    override fun update(deltaNanos: Long) {
        // Keep movement and animation clocks on the same bounded simulation
        // timeline. Otherwise a resumed app could move only 100ms but instantly
        // expire an attack/death animation using the full suspended duration.
        // Shared helper is kept in this package so the frame clock and its
        // boundary tests exercise the same rule.
        val movementDeltaNanos = boundedSimulationDeltaNanos(deltaNanos)
        mapRenderer?.advanceAnimation()
        pendingServerPosition.getAndSet(null)?.let { server ->
            val map = mapRenderer?.map
            // A server acknowledgement is an exact world coordinate, not a spawn
            // request: never silently relocate it to a nearby tile. Doing so makes
            // the client's send baseline diverge from the server's authoritative
            // position and can produce repeated correction oscillation.
            val target = authoritativeServerPosition(map, server.x, server.y)
            if (target == null) {
                statusText = "服务器位置不可通行，已忽略异常坐标"
                return@let
            }
            statusText = ""
            val targetX = target.x
            val targetY = target.y
            val dx = targetX - playerX
            val dy = targetY - playerY
            // Large corrections (teleports/initial spawn) are authoritative immediately.
            // Small movement acknowledgements are blended to avoid visible rubber-banding.
            if (!joystick.vector.active || dx * dx + dy * dy > 4f) {
                playerX = targetX
                playerY = targetY
            } else {
                val blendedX = playerX + dx * 0.25f
                val blendedY = playerY + dy * 0.25f
                // Reconcile small server corrections through the same collision
                // resolver as joystick movement; never interpolate through walls.
                val corrected = map?.resolveMovement(playerX, playerY, blendedX, blendedY)
                    ?: com.mir2.res.MapPosition(blendedX, blendedY)
                playerX = corrected.x
                playerY = corrected.y
            }
            // Keep the next movement packet relative to the position actually
            // rendered after collision resolution, not the un-applied target.
            lastSentX = playerX.toInt()
            lastSentY = playerY.toInt()
            requestMapPreload()
        }
        val elapsedMs = movementDeltaNanos / 1_000_000L
        animationClockMs = if (Long.MAX_VALUE - animationClockMs < elapsedMs) Long.MAX_VALUE
            else animationClockMs + elapsedMs
        val currentAction = actionState.get()
        val action = currentAction.clip
        if (action != null && !currentAction.dead) {
            val elapsed = (animationClockMs - currentAction.startedAtMs).coerceAtLeast(0L)
            if (elapsed >= action.durationMs) {
                actionState.compareAndSet(currentAction, currentAction.copy(clip = null))
            }
        }
        val v = joystick.vector
        if (v.active) facingDirection = v.direction8
        if (actionState.get().dead) {
            movementSendAccumulator = 0L
            return
        }
        val nextAnimation = when {
            !v.active -> PlayerAnimation.STAND
            walkRun.isRunning -> PlayerAnimation.RUN
            else -> PlayerAnimation.WALK
        }
        if (nextAnimation != playerAnimation) {
            playerAnimation = nextAnimation
            animationStartTimeMs = animationClockMs
        }
        if (!v.active) { movementSendAccumulator = 0L; return }
        val speed = if (walkRun.isRunning) 0.005f else 0.0025f
        val dtMs = movementDeltaNanos / 1_000_000f
        val map = mapRenderer?.map
        val maxX = (map?.width?.minus(1) ?: 255).coerceAtLeast(0).toFloat()
        val maxY = (map?.height?.minus(1) ?: 255).coerceAtLeast(0).toFloat()
        val nextX = (playerX + v.x * speed * dtMs).coerceIn(0f, maxX)
        val nextY = (playerY + v.y * speed * dtMs).coerceIn(0f, maxY)
        if (map == null) {
            playerX = nextX
            playerY = nextY
        } else {
            val resolved = map.resolveMovement(playerX, playerY, nextX, nextY)
            playerX = resolved.x
            playerY = resolved.y
            requestMapPreload()
        }
        movementSendAccumulator = if (Long.MAX_VALUE - movementSendAccumulator < movementDeltaNanos) Long.MAX_VALUE
            else movementSendAccumulator + movementDeltaNanos
        val sendInterval = if (walkRun.isRunning) 175_000_000L else 350_000_000L
        if (movementSendAccumulator >= sendInterval) {
            movementSendAccumulator %= sendInterval
            val targetX = playerX.toInt()
            val targetY = playerY.toInt()
            if (targetX != lastSentX || targetY != lastSentY) {
                val netDirection = MovementCodec.direction8(
                    (targetX - lastSentX).toFloat(),
                    (targetY - lastSentY).toFloat()
                )
                onMove(netDirection, targetX, targetY, walkRun.isRunning)
                lastSentX = targetX
                lastSentY = targetY
            }
        }
    }

    override fun draw(canvas: Canvas) {
        val activeMapRenderer = mapRenderer
        val actionSnapshot = actionState.get()
        val actionClip = actionSnapshot.clip
        val humFrame = if (actionClip != null) {
            playerAnimator.frameOnce(facingDirection, actionClip, actionSnapshot.startedAtMs, animationClockMs)
        } else {
            val animationClip = when (playerAnimation) {
                PlayerAnimation.STAND -> HumanAnimation.STAND
                PlayerAnimation.WALK -> HumanAnimation.WALK
                PlayerAnimation.RUN -> HumanAnimation.RUN
            }
            playerAnimator.frame(facingDirection, animationClip, animationStartTimeMs, animationClockMs)
        }
        val playerSprite = frameForLibrary("Hum", humFrame)
        val playerOffset = frameOffsetForLibrary("Hum", humFrame) ?: (0 to 0)
        if (activeMapRenderer != null) {
            activeMapRenderer.draw(
                canvas,
                playerX,
                playerY,
                MapSceneRenderer.PlayerSprite(playerX, playerY, playerSprite, playerOffset.first, playerOffset.second)
            )
        } else {
            canvas.drawColor(Color.BLACK)
            paint.color = Color.rgb(220, 195, 150)
            paint.textSize = 18f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("比奇地图资源尚未加载", 480f, 270f, paint)
            canvas.drawCircle(480f, 270f, 13f, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        objectLayer.draw(canvas) { target, payload -> (payload as? Drawable)?.draw(target) }
        doorLayer.draw(canvas) { _, _ -> }
        bodyLayer.draw(canvas)
        effectLayer.draw(canvas)
        weatherLayer.draw(canvas, System.nanoTime())
        paint.textSize = 15f
        canvas.drawText("$playerName  HP $playerHp/$playerMaxHp  MP $playerMp/$playerMaxMp", 18f, 26f, paint)
        if (statusText.isNotEmpty()) {
            paint.color = Color.rgb(235, 145, 95)
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 16f
            canvas.drawText(statusText, 480f, 52f, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        joystick.draw(canvas)
        walkRun.draw(canvas)
        skillBar.draw(canvas)
        inventory.draw(canvas)
        miniMap?.draw(canvas, playerX, playerY)
    }
}
