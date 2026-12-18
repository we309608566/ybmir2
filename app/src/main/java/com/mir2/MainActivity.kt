package com.mir2

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.graphics.BitmapFactory
import java.io.File
import android.os.Build
import android.os.Environment
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.mir2.res.MirAssetStore
import com.mir2.res.MapInfoReader
import com.mir2.res.MapInfoEntry
import com.mir2.res.MapReader
import com.mir2.res.MapData
import com.mir2.res.MapLibraryResolver
import com.mir2.res.WilFrameStore
import com.mir2.scene.MapSceneRenderer
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.content.pm.ActivityInfo
import android.view.MotionEvent
import android.view.View
import android.app.AlertDialog
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ArrayAdapter
import android.widget.Toast
import com.mir2.engine.Canvas2D
import com.mir2.engine.Loop
import com.mir2.net.GateClient
import com.mir2.net.LoginFlow
import com.mir2.net.PlayerInfo
import com.mir2.net.ServerConfig
import com.mir2.scene.Scene
import com.mir2.scene.SceneGame
import com.mir2.scene.SceneLogin
import com.mir2.scene.SceneManager
import com.mir2.scene.SceneSelect
import com.mir2.scene.SceneSelectChar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var surface: SurfaceView
    private val canvas2D = Canvas2D()
    private val resourceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loop: Loop? = null
    private lateinit var gateClient: GateClient
    private lateinit var loginFlow: LoginFlow
    private lateinit var scenes: SceneManager
    private var gameScene: SceneGame? = null
    private var assetStore: MirAssetStore? = null
    private var resourceLoadAttempted = false
    @Volatile private var frameStore: WilFrameStore? = null
    @Volatile private var mapRenderer: MapSceneRenderer? = null
    @Volatile private var mapRendererId: Int? = null
    @Volatile private var mapEntries: Map<Int, MapInfoEntry> = emptyMap()
    private var mapLoadJob: Job? = null
    private var mapLoadGeneration = 0L
    @Volatile private var lastMapPreloadKey: String? = null
    @Volatile private var mapPreloadJob: Job? = null
    private var playerInfo: PlayerInfo? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )

        configureNetwork()
        scenes = SceneManager(createLoginScene())

        surface = SurfaceView(this)
        surface.holder.addCallback(this)
        surface.setOnTouchListener { _, event -> routeTouch(event) }
        setContentView(surface)
        requestResourceAccessIfNeeded()
    }

    private fun configureNetwork() {
        lateinit var flowRef: LoginFlow
        val endpoint = ServerConfig.load(this)
        val gate = GateClient(
            host = endpoint.host,
            port = endpoint.port,
            onFrame = { frame -> flowRef.onFrame(frame) },
            onError = { error -> runOnUiThread { flowRef.connectionFailed(error) } }
        )
        flowRef = LoginFlow(
            gate,
            onState = { state -> runOnUiThread { onLoginState(state) } },
            onMagicList = { slots -> runOnUiThread { gameScene?.skillBar?.setMagicList(slots) } },
            onPlayerInfo = { info -> runOnUiThread { playerInfo = info; gameScene?.updatePlayerInfo(info) } },
            onMovement = { x, y -> runOnUiThread { gameScene?.applyServerPosition(x, y) } },
            onMovementError = { message -> runOnUiThread { gameScene?.showStatus(message) } },
            onNotice = { message -> runOnUiThread {
                when (val active = scenes.activeScene()) {
                    is SceneLogin -> active.showStatus(message)
                    is SceneSelectChar -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                    else -> Unit
                }
            } }
        )
        gateClient = gate
        loginFlow = flowRef
    }

    private fun createLoginScene() = SceneLogin(
        onLogin = {
            val (account, password) = (scenes.activeScene() as? SceneLogin)?.credentials()
                ?: ("123456" to "123456")
            loginFlow.connectAndLogin(account, password)
        },
        onSettings = { showServerSettings() },
        onCredentials = { showCredentialsDialog() },
        onRegister = { showRegisterDialog() },
        onChangePassword = { showChangePasswordDialog() },
        frameFor = { library, index -> frameStore?.frame(library, index) }
    )

    private fun showCredentialsDialog() {
        val accountInput = EditText(this).apply {
            setSingleLine(true)
            hint = "账号"
            setText((scenes.activeScene() as? SceneLogin)?.credentials()?.first ?: "123456")
        }
        val passwordInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "密码"
            setText((scenes.activeScene() as? SceneLogin)?.credentials()?.second ?: "123456")
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            addView(accountInput)
            addView(passwordInput)
        }
        AlertDialog.Builder(this)
            .setTitle("账号登录")
            .setView(layout)
            .setNegativeButton("取消", null)
            .setPositiveButton("登录") { _, _ ->
                val account = accountInput.text.toString().trim()
                val password = passwordInput.text.toString()
                try {
                    (scenes.activeScene() as? SceneLogin)?.setCredentials(account, password)
                    loginFlow.connectAndLogin(account, password)
                } catch (t: Throwable) {
                    (scenes.activeScene() as? SceneLogin)?.showStatus(t.message ?: "账号密码无效")
                }
            }
            .show()
    }

    private fun showDeleteCharacterDialog(name: String) {
        AlertDialog.Builder(this)
            .setTitle("删除角色")
            .setMessage("确定删除角色“$name”吗？此操作不可撤销。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ -> loginFlow.deleteCharacter(name) }
            .show()
    }

    private fun showCreateCharacterDialog(job: String, gender: String) {
        val nameInput = EditText(this).apply {
            setSingleLine(true)
            hint = "角色名称（2-12 字）"
        }
        AlertDialog.Builder(this)
            .setTitle("创建角色 · $job · $gender")
            .setView(nameInput)
            .setNegativeButton("取消") { _, _ ->
                (scenes.activeScene() as? SceneSelectChar)?.cancelCreation()
            }
            .setPositiveButton("创建") { _, _ ->
                try {
                    loginFlow.createCharacter(nameInput.text.toString().trim(), job, gender)
                } catch (t: Throwable) {
                    Toast.makeText(this, t.message ?: "角色信息无效", Toast.LENGTH_SHORT).show()
                    (scenes.activeScene() as? SceneSelectChar)?.cancelCreation()
                }
            }
            .setOnCancelListener {
                (scenes.activeScene() as? SceneSelectChar)?.cancelCreation()
            }
            .show()
    }

    private fun showRegisterDialog() {
        val accountInput = EditText(this).apply { setSingleLine(true); hint = "新账号" }
        val passwordInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "新密码（至少6位）"
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            addView(accountInput)
            addView(passwordInput)
        }
        AlertDialog.Builder(this)
            .setTitle("注册账号")
            .setView(layout)
            .setNegativeButton("取消", null)
            .setPositiveButton("注册") { _, _ ->
                try {
                    loginFlow.register(accountInput.text.toString().trim(), passwordInput.text.toString())
                } catch (t: Throwable) {
                    (scenes.activeScene() as? SceneLogin)?.showStatus(t.message ?: "注册信息无效")
                }
            }
            .show()
    }

    private fun showChangePasswordDialog() {
        val accountInput = EditText(this).apply {
            setSingleLine(true)
            hint = "账号"
            setText((scenes.activeScene() as? SceneLogin)?.credentials()?.first ?: "123456")
        }
        val oldInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "原密码"
        }
        val newInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "新密码（至少6位）"
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            addView(accountInput)
            addView(oldInput)
            addView(newInput)
        }
        AlertDialog.Builder(this)
            .setTitle("修改密码")
            .setView(layout)
            .setNegativeButton("取消", null)
            .setPositiveButton("修改") { _, _ ->
                try {
                    loginFlow.changePassword(
                        accountInput.text.toString().trim(),
                        oldInput.text.toString(),
                        newInput.text.toString()
                    )
                } catch (t: Throwable) {
                    (scenes.activeScene() as? SceneLogin)?.showStatus(t.message ?: "密码信息无效")
                }
            }
            .show()
    }

    private fun showServerSettings() {
        val endpoint = ServerConfig.load(this)
        val hostInput = EditText(this).apply {
            setSingleLine(true)
            hint = "服务器 IP / 主机名"
            setText(endpoint.host)
        }
        val portInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "端口"
            setText(endpoint.port.toString())
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            addView(hostInput)
            addView(portInput)
        }
        AlertDialog.Builder(this)
            .setTitle("服务器连接")
            .setView(layout)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                try {
                    ServerConfig.save(this, hostInput.text.toString(), portInput.text.toString().toInt())
                    gateClient.close()
                    configureNetwork()
                    scenes.switchTo(createLoginScene())
                } catch (t: Throwable) {
                    Log.e("Mir2", "服务器地址设置无效", t)
                }
            }
            .show()
    }

    private fun requestResourceAccessIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
            } catch (t: Throwable) {
                Log.e("Mir2", "Cannot open all-files access settings", t)
            }
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 701)
        } else initializeResources()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 701 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) initializeResources()
        else if (requestCode == 701) Log.e("Mir2", "External storage permission denied; cannot read /sdcard/mir2")
    }

    private fun initializeResources() {
        if (resourceLoadAttempted) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) return
        resourceLoadAttempted = true
        resourceScope.launch {
            try {
                val bundle = withContext(Dispatchers.IO) {
                    val store = MirAssetStore()
                    var loadedFrames: WilFrameStore? = null
                    try {
                        store.openLibraries()
                        val frames = store.createFrameStore()
                        loadedFrames = frames
                        preloadUiFrames(frames)
                        val entries = MapInfoReader.read(store.mapDirectory())
                        val bichMap = entries.firstOrNull { it.id == 0 }
                            ?: throw IllegalStateException("MapInfo.txt does not contain required map ID 0 (比奇省)")
                        val loadedMapRenderer = createMapRenderer(store, frames, bichMap, 100, 100)
                        ResourceBundle(store, frames, loadedMapRenderer, entries.associateBy { it.id })
                    } catch (t: Throwable) {
                        loadedFrames?.close()
                        throw t
                    }
                }
                // Stop work that still references the previous map/frame store before
                // swapping resource ownership. A cancelled preload must never warm an
                // obsolete map window after a new resource bundle becomes active.
                cancelMapFramePreload()
                mapLoadGeneration++
                mapLoadJob?.cancel()
                mapLoadJob = null
                val previousFrames = frameStore
                assetStore = bundle.store
                frameStore = bundle.frames
                if (previousFrames !== bundle.frames) previousFrames?.close()
                mapEntries = bundle.mapEntries
                mapRenderer = bundle.mapRenderer
                mapRendererId = 0
                val activeGame = gameScene
                if (activeGame != null && scenes.activeScene() === activeGame) {
                    val spawn = loginFlow.mapPosition
                    loadServerMap(activeGame, loginFlow.mapId, spawn?.x ?: 100, spawn?.y ?: 100)
                }
            } catch (t: kotlinx.coroutines.CancellationException) {
                throw t
            } catch (t: Throwable) {
                resourceLoadAttempted = false
                Log.e("Mir2", "Resource initialization failed; expected /sdcard/mir2/data and /sdcard/mir2/map", t)
            }
        }
    }

    private suspend fun preloadUiFrames(frames: WilFrameStore) {
        val coroutineContext = currentCoroutineContext()
        fun continueLoading(): Boolean {
            coroutineContext.ensureActive()
            return true
        }
        frames.preload("ChrSel", listOf(22, 0, 60, 100, 140), ::continueLoading)
        frames.preload("Prguse", listOf(50, 60, 61, 65, 68, 69, 70, 73, 74, 75, 76, 77, 78, 81), ::continueLoading)
        frames.preload("Prguse2", listOf(256, 286), ::continueLoading)
        frames.preload("ui3", listOf(0), ::continueLoading)
        val humanActionFrames = (0..7).flatMap { direction ->
            (0 until 4).map { direction * 8 + it } +
                (0 until 6).map { 64 + direction * 8 + it } +
                (0 until 6).map { 128 + direction * 8 + it }
        }
        frames.preload("Hum", humanActionFrames, ::continueLoading)
    }

    @Synchronized
    private fun cancelMapFramePreload() {
        mapPreloadJob?.cancel()
        mapPreloadJob = null
        lastMapPreloadKey = null
    }

    /** Decode the next visible map window off the render thread as the player explores. */
    @Synchronized
    private fun scheduleMapFramePreload(centerX: Int, centerY: Int) {
        val frames = frameStore ?: return
        val map = mapRenderer?.map ?: return
        val key = "${System.identityHashCode(map)}:$centerX:$centerY"
        if (lastMapPreloadKey == key) return
        lastMapPreloadKey = key
        mapPreloadJob?.cancel()
        mapPreloadJob = resourceScope.launch(Dispatchers.IO) {
            try {
                preloadMapFrames(frames, map, centerX, centerY)
            } catch (t: kotlinx.coroutines.CancellationException) {
                // A newer player window superseded this preload request.
                throw t
            } catch (t: Throwable) {
                Log.e("Mir2", "Map frame window preload failed center=($centerX,$centerY)", t)
                synchronized(this@MainActivity) {
                    // Permit retry if this is still the current request.
                    if (lastMapPreloadKey == key) lastMapPreloadKey = null
                }
            }
        }
    }

    private suspend fun preloadMapFrames(frames: WilFrameStore, map: MapData, centerX: Int, centerY: Int) {
        val requests = linkedMapOf<String, MutableSet<Int>>()
        fun add(library: String, frame: Int) {
            if (frame >= 0) requests.getOrPut(library) { linkedSetOf() }.add(frame)
        }
        // Use the exact same camera clamp and foreground scan bounds as rendering.
        // At map edges the camera stays centered on the viewport, not on the player;
        // basing preload bounds directly on the player would leave visible cells cold.
        val (cameraX, cameraY) = com.mir2.scene.MapRenderGeometry.cameraCenter(
            map.width, map.height, centerX.toFloat(), centerY.toFloat()
        )
        val bounds = com.mir2.scene.MapRenderGeometry.foregroundScanBounds(
            map.width, map.height, cameraX, cameraY,
            radiusX = kotlin.math.ceil(960f / 48f / 2f).toInt() + 2,
            radiusY = kotlin.math.ceil(540f / 32f / 2f).toInt() + 2
        )
        val startX = bounds.startX
        val endX = bounds.endX
        val startY = bounds.startY
        val endY = bounds.endY
        for (x in startX..endX) for (y in startY..endY) {
            val tile = map.tile(x, y) ?: continue
            add("SmTiles", tile.middle - 1)
            val foregroundFrames = MapLibraryResolver.foregroundFrameIds(tile)
            if (foregroundFrames.isNotEmpty()) {
                val library = MapLibraryResolver.objects(tile.area)
                foregroundFrames.forEach { add(library, it) }
            }
        }
        // Ground rendering expands the visible bounds outward to the 2x2 tile
        // origin. Preload that identical even/even window or edge ground frames
        // can still decode synchronously on the render thread.
        val backgroundBounds = com.mir2.scene.MapRenderGeometry.backgroundScanBounds(
            map.width, map.height, bounds
        )
        for (x in backgroundBounds.startX..backgroundBounds.endX step 2) {
            for (y in backgroundBounds.startY..backgroundBounds.endY step 2) {
                val tile = map.tile(x, y) ?: continue
                add("Tiles", (tile.background and 0x7fff) - 1)
            }
        }
        val coroutineContext = currentCoroutineContext()
        for ((library, indices) in requests) {
            coroutineContext.ensureActive()
            // The frame decoder performs blocking file I/O. Make cancellation
            // interrupt that work as well as checking between individual frames;
            // otherwise a stale map window can keep an IO worker occupied until a
            // large frame finishes decoding.
            kotlinx.coroutines.runInterruptible(Dispatchers.IO) {
                frames.preload(library, indices) {
                    coroutineContext.ensureActive()
                    true
                }
            }
        }
    }

    private data class ResourceBundle(
        val store: MirAssetStore,
        val frames: WilFrameStore,
        val mapRenderer: MapSceneRenderer?,
        val mapEntries: Map<Int, MapInfoEntry>
    )

    /** Build the renderer for the server-selected map. This method runs on IO. */
    private suspend fun createMapRenderer(store: MirAssetStore, frames: WilFrameStore, entry: MapInfoEntry, spawnX: Int, spawnY: Int): MapSceneRenderer {
        require(entry.mapFile.isFile) { "Map ${entry.id} (${entry.name}) file is missing: ${entry.mapFile.absolutePath}" }
        val mapData = MapReader.readMap(entry.mapFile)
        require(spawnX in 0 until mapData.width && spawnY in 0 until mapData.height) { "Server spawn (${spawnX},${spawnY}) is outside map ${entry.id} bounds ${mapData.width}x${mapData.height}" }
        preloadMapFrames(frames, mapData, spawnX, spawnY)
        val backdrop = entry.backdropName?.let { loadBackdrop(store, it) }
        return MapSceneRenderer(mapData, backdrop = backdrop, frameOffset = { layer, frameId, area ->
            frames.frameOffset(MapLibraryResolver.forLayer(layer, area), frameId)
        }) { layer, frameId, area -> frames.frame(MapLibraryResolver.forLayer(layer, area), frameId) }
            .also { Log.i("Mir2", "Loaded map id=${entry.id} name=${entry.name} dimensions=${mapData.width}x${mapData.height}") }
    }

    private fun loadServerMap(scene: SceneGame, mapId: Int, x: Int, y: Int) {
        // A map transition invalidates any in-flight preload for the previous map.
        // The new SceneGame requests its own visible window after the renderer attaches.
        cancelMapFramePreload()
        mapLoadJob?.cancel()
        val generation = ++mapLoadGeneration
        val store = assetStore
        val frames = frameStore
        if (store == null || frames == null) { scene.showStatus("地图资源尚未准备完成"); return }
        val entry = mapEntries[mapId]
        if (entry == null) { scene.showStatus("MapInfo.txt 中不存在服务器地图 ID=${mapId}"); return }
        val alreadyLoaded = mapRenderer
        if (mapRendererId == mapId && alreadyLoaded != null) {
            scene.updateMapRenderer(alreadyLoaded)
            scene.showStatus("")
            return
        }
        // Detach the previous map immediately. Keeping it visible while a new
        // map loads makes the player appear in the wrong world and can expose
        // stale collision/minimap data during a server map transition.
        scene.updateMapRenderer(null)
        scene.showStatus("正在加载地图…")
        mapLoadJob = resourceScope.launch {
            try {
                val renderer = withContext(Dispatchers.IO) { createMapRenderer(store, frames, entry, x, y) }
                if (generation != mapLoadGeneration || gameScene !== scene) return@launch
                mapRenderer = renderer
                mapRendererId = mapId
                scene.updateMapRenderer(renderer)
                scene.showStatus("")
            } catch (t: kotlinx.coroutines.CancellationException) { throw t }
            catch (t: Throwable) {
                if (generation == mapLoadGeneration && gameScene === scene) {
                    scene.showStatus(t.message ?: "地图加载失败")
                    Log.e("Mir2", "Failed to load server map id=${mapId}", t)
                }
            }
        }
    }

    private fun loadBackdrop(store: MirAssetStore, name: String): android.graphics.Bitmap? {
        val raw = File(name)
        val candidates = if (raw.extension.isNotEmpty()) listOf(
            File(store.mapDirectory(), name), File(store.dataDirectory(), name)
        ) else listOf("jpg", "png", "bmp").flatMap { ext ->
            listOf(File(store.mapDirectory(), "$name.$ext"), File(store.dataDirectory(), "$name.$ext"))
        }
        val file = candidates.firstOrNull { it.isFile }
        if (file == null) {
            Log.e("Mir2", "Backdrop missing name=$name")
            return null
        }
        return BitmapFactory.decodeFile(file.absolutePath).also {
            if (it == null) Log.e("Mir2", "Backdrop decode failed file=${file.name}")
        }
    }

    override fun onResume() {
        super.onResume()
        initializeResources()
        // onPause cancels background decoding; explicitly request the active
        // scene's visible window again even when the player has not moved.
        val activeGame = gameScene
        if (activeGame != null && scenes.activeScene() === activeGame) {
            activeGame.resumeMapPreload()
        }
        if (::surface.isInitialized && surface.holder.surface.isValid) startRenderLoop(surface.holder)
    }

    private fun onLoginState(state: LoginFlow.State) {
        when (state) {
            LoginFlow.State.CONNECTING -> {
                // A fresh login starts a new server session; discard stale local
                // player/game references so they cannot leak into the next entry.
                mapLoadGeneration++
                mapLoadJob?.cancel()
                mapLoadJob = null
                cancelMapFramePreload()
                playerInfo = null
                gameScene = null
                (scenes.activeScene() as? SceneLogin)?.showStatus("正在连接服务器…")
            }
            LoginFlow.State.LOGIN -> (scenes.activeScene() as? SceneLogin)?.showStatus("正在验证账号…")
            LoginFlow.State.SERVER_SELECT -> scenes.switchTo(SceneSelect(
                onEnter = { loginFlow.selectServer(1) },
                onBack = { scenes.switchTo(createLoginScene()) },
                frameFor = { library, index -> frameStore?.frame(library, index) }
            ))
            LoginFlow.State.CHARACTER_SELECT -> {
                val preview = loginFlow.characterPreview
                scenes.switchTo(SceneSelectChar(
                    onStart = { loginFlow.enterMap() },
                    frameFor = { library, index -> frameStore?.frame(library, index) },
                    characterName = preview?.name ?: "测试勇者",
                    jobName = preview?.job ?: "战士",
                    level = preview?.level ?: 1,
                    hasCharacter = preview != null,
                    onCreate = { job, gender -> showCreateCharacterDialog(job, gender) },
                    onDelete = { name -> showDeleteCharacterDialog(name) },
                    characters = loginFlow.characterList,
                    onSelect = { name -> loginFlow.selectCharacter(name) }
                ))
            }
            LoginFlow.State.IN_GAME -> {
                val spawn = loginFlow.mapPosition
                val targetMapId = loginFlow.mapId
                gameScene = SceneGame(
                    onMove = { direction, x, y, running -> loginFlow.walk(direction, x, y, running) },
                    mapRenderer = null,
                    playerInfo = playerInfo,
                    initialX = spawn?.x ?: 100,
                    initialY = spawn?.y ?: 100,
                    frameForHandle = { handle -> frameStore?.frameByHandle(handle) },
                    frameForLibrary = { library, index -> frameStore?.frame(library, index) },
                    frameOffsetForLibrary = { library, index -> frameStore?.frameOffset(library, index) },
                    onMapPreloadRegion = { centerX, centerY ->
                        scheduleMapFramePreload(centerX, centerY)
                    },
                    onMapPreloadCancel = { cancelMapFramePreload() }
                )
                val activeGame = gameScene!!
                scenes.switchTo(activeGame)
                loadServerMap(activeGame, targetMapId, spawn?.x ?: 100, spawn?.y ?: 100)
            }
            LoginFlow.State.ERROR -> {
                val loginScene = scenes.activeScene() as? SceneLogin ?: createLoginScene().also { scenes.switchTo(it) }
                loginScene.showStatus(loginFlow.lastErrorMessage ?: "登录失败，请检查服务器地址或账号密码")
            }
            else -> Unit
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) = startRenderLoop(holder)

    private fun startRenderLoop(holder: SurfaceHolder) {
        if (loop?.isTerminated() == true) loop = null
        if (loop != null || !holder.surface.isValid) return
        // A cached renderer may belong to the previous map. Never attach it
        // to a newly entered game unless its ID matches the server's map ID.
        mapRenderer?.let { renderer ->
            if (gameScene == null || mapRendererId == loginFlow.mapId) {
                gameScene?.updateMapRenderer(renderer)
            }
        }
        loop = Loop(holder, update = { delta -> scenes.update(delta) }) { canvas ->
            canvas2D.begin(canvas) { logical, _ -> scenes.draw(logical) }
        }.also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        gameScene?.cancelInput()
        cancelMapFramePreload()
        stopRenderLoop()
    }

    private fun stopRenderLoop() {
        val active = loop ?: return
        active.stop()
        // Keep ownership while a worker is still blocked in SurfaceHolder; a new
        // Loop must not compete for the same surface until both old threads exit.
        if (active.isTerminated()) loop = null
    }

    private fun routeTouch(event: MotionEvent): Boolean {
        val game = gameScene
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val screenX = event.getX(index)
                val screenY = event.getY(index)
                if (!canvas2D.containsScreenPoint(screenX, screenY, surface.width, surface.height)) {
                    return true
                }
                val (x, y) = canvas2D.toLogical(screenX, screenY, surface.width, surface.height)
                if (game != null && scenes.activeScene() === game) {
                    val (px, py) = canvas2D.toLogical(screenX, screenY, surface.width, surface.height)
                    game.pointerDown(event.getPointerId(index), px, py)
                    return true
                }
                return scenes.onTap(x, y)
            }
            MotionEvent.ACTION_MOVE -> {
                if (game != null && scenes.activeScene() === game) {
                    for (index in 0 until event.pointerCount) {
                        val (px, py) = canvas2D.toLogicalClamped(event.getX(index), event.getY(index), surface.width, surface.height)
                        game.pointerMove(event.getPointerId(index), px, py)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (game != null && scenes.activeScene() === game) {
                    val index = event.actionIndex
                    game.pointerUp(event.getPointerId(index))
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                // ACTION_CANCEL means Android revoked the gesture (focus loss,
                // parent interception, or system gesture). Do not treat it as a
                // normal joystick release: that would flush a movement packet.
                game?.cancelInput()
                return true
            }
        }
        return true
    }

    override fun onPause() {
        gameScene?.cancelInput()
        cancelMapFramePreload()
        stopRenderLoop()
        // Keep the authenticated socket alive across short app backgrounding;
        // the final Activity teardown closes it in onDestroy().
        super.onPause()
    }

    override fun onDestroy() {
        mapLoadGeneration++
        mapLoadJob?.cancel()
        mapLoadJob = null
        cancelMapFramePreload()
        resourceScope.cancel()
        frameStore?.close()
        frameStore = null
        mapRenderer = null
        assetStore = null
        gateClient.close()
        super.onDestroy()
    }
}
