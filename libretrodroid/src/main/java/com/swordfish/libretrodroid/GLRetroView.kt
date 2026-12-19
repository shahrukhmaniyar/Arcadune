/*
 *     Copyright (C) 2022  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.swordfish.libretrodroid

import android.app.ActivityManager
import android.content.Context
import android.graphics.PointF
import android.graphics.RectF
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.OnLifecycleEvent
import androidx.lifecycle.coroutineScope
import com.swordfish.libretrodroid.KtUtils.awaitUninterruptibly
import com.swordfish.libretrodroid.gamepad.GamepadsManager
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.properties.Delegates

class GLRetroView(
    context: Context,
    private val data: GLRetroViewData,
) : GLSurfaceView(context), LifecycleObserver {
    var audioEnabled: Boolean by Delegates.observable(true) { _, _, value ->
        LibretroDroid.setAudioEnabled(value)
    }

    /** How many times the sound ran dry since the game started: it climbs fast when the phone cannot keep up. */
    fun getAudioDropoutCount(): Int = LibretroDroid.getAudioDropoutCount()

    var frameSpeed: Int by Delegates.observable(1) { _, _, value ->
        LibretroDroid.setFrameSpeed(value)
    }

    var fastForwardAudioMode: Int by Delegates.observable(FAST_FORWARD_AUDIO_KEEP_PITCH) { _, _, value ->
        LibretroDroid.setFastForwardAudioMode(value)
    }

    var shader: ShaderConfig by Delegates.observable(data.shader) { _, _, value ->
        LibretroDroid.setShaderConfig(buildShader(value))
    }

    var viewport: RectF by Delegates.observable(RectF(0f, 0f, 1f, 1f)) { _, _, value ->
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setViewport(value.left, value.top, value.width(), value.height())
        } else {
            queueEvent {
                LibretroDroid.setViewport(value.left, value.top, value.width(), value.height())
            }
        }
    }

    var viewportAlignment: ViewportAlignment by Delegates.observable(ViewportAlignment.CENTER) { _, _, value ->
        LibretroDroid.setViewportAlignment(value.value)
    }

    /** While true the game stands still (no frames run), for example while a question is on screen. */
    @Volatile
    var emulationHeld: Boolean = false

    /**
     * A sound filter for cores that play their system's raw output: one of the AUDIO_FILTER_ values.
     * Always sent, even when unchanged here: the native side outlives this view and may still hold the last game's.
     */
    var audioFilter: Int = AUDIO_FILTER_OFF
        set(value) {
            field = value
            if (Thread.currentThread().name.startsWith("GLThread")) {
                LibretroDroid.setAudioFilter(value)
            } else {
                queueEvent {
                    LibretroDroid.setAudioFilter(value)
                }
            }
        }

    /**
     * The shape the picture is drawn with: below 0 the game's own, 0 stretched over the whole viewport,
     * above 0 that width / height ratio (4:3 is 1.333). Always sent, even when unchanged here: the native
     * side outlives this view and may still hold the last game's.
     */
    var aspectRatioOverride: Float by Delegates.observable(-1f) { _, _, value ->
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setAspectRatioOverride(value)
        } else {
            queueEvent {
                LibretroDroid.setAspectRatioOverride(value)
            }
        }
    }

    /**
     * Whether the blurred picture of the immersive mode is drawn behind the game (only has an effect
     * when the view was created with [GLRetroViewData.immersiveMode]). Lets a skin that covers the
     * background with its own body switch the blur off and on again without restarting the game.
     */
    var immersiveBackgroundVisible: Boolean by Delegates.observable(true) { _, old, value ->
        if (old == value) return@observable
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setImmersiveBackgroundVisible(value)
        } else {
            queueEvent {
                LibretroDroid.setImmersiveBackgroundVisible(value)
            }
        }
    }

    var screenRegions: FloatArray by Delegates.observable(FloatArray(0)) { _, old, value ->
        if (old.contentEquals(value)) return@observable
        val copy = value.copyOf()
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setScreenRegions(copy)
        } else {
            queueEvent {
                LibretroDroid.setScreenRegions(copy)
            }
        }
    }

    private val openGLESVersion: Int

    private var isGameLoaded = false
    private var isEmulationReady = false
    private var isAborted = false
    private val isDestroyed = AtomicBoolean(false)

    private val retroGLEventsSubject = MutableSharedFlow<GLRetroEvents>(1)
    private val retroGLIssuesErrors = MutableSharedFlow<Int>(1)

    private val rumbleEventsSubject = MutableSharedFlow<RumbleEvent>()

    private var lifecycle: Lifecycle? = null

    init {
        openGLESVersion = getGLESVersion(context)
        preserveEGLContextOnPause = true
        setEGLContextClientVersion(openGLESVersion)
        setRenderer(Renderer())
        keepScreenOn = true
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_CREATE)
    fun onCreate(lifecycleOwner: LifecycleOwner) =
        catchExceptions {
            lifecycle = lifecycleOwner.lifecycle
            val achConfig = data.achievementsConfig
            if (achConfig != null) {
                LibretroDroid.configureAchievements(
                    achConfig.enabled,
                    achConfig.username,
                    achConfig.token,
                    achConfig.consoleId,
                    achConfig.hardcoreEnabled,
                    achConfig.encoreEnabled,
                    achConfig.unofficialEnabled,
                    achConfig.serverHost,
                    achConfig.appVersion,
                    achConfig.osRelease,
                    achConfig.coreHardcoreAllowed,
                    achConfig.coreUnsupportedReason,
                )
            } else {
                LibretroDroid.configureAchievements(
                    false,
                    "",
                    "",
                    0,
                    false,
                    false,
                    false,
                    "",
                    "",
                    "",
                    true,
                    "",
                )
            }
            LibretroDroid.create(
                openGLESVersion,
                data.coreFilePath,
                data.systemDirectory,
                data.savesDirectory,
                data.variables,
                buildShader(data.shader),
                getDefaultRefreshRate(),
                data.preferLowLatencyAudio,
                data.gameVirtualFiles.isNotEmpty(),
                data.enableMicrophone,
                data.skipDuplicateFrames,
                data.immersiveMode,
                getDeviceLanguage(),
            )
            LibretroDroid.setRumbleEnabled(data.rumbleEventsEnabled)
            LibretroDroid.setFastForwardAudioMode(fastForwardAudioMode)
            LibretroDroid.setViewportAlignment(data.viewportAlignment.value)
            if (screenRegions.isNotEmpty()) {
                LibretroDroid.setScreenRegions(screenRegions.copyOf())
            }
        }

    @OnLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    fun onDestroy() =
        catchExceptions {
            destroySynchronously()
            lifecycle = null
        }

    fun destroySynchronously() {
        if (!isDestroyed.compareAndSet(false, true)) {
            return
        }
        isEmulationReady = false
        try {
            if (Thread.currentThread().name.startsWith("GLThread")) {
                LibretroDroid.destroy()
                return
            }
            if (isGameLoaded) {
                val latch = CountDownLatch(1)
                queueEvent {
                    try {
                        LibretroDroid.destroy()
                    } finally {
                        latch.countDown()
                    }
                }
                if (latch.await(750L, TimeUnit.MILLISECONDS)) {
                    return
                }
            }
            LibretroDroid.destroy()
        } catch (e: Exception) {
            Log.e(TAG_LOG, "Error while destroying GLRetroView", e)
        }
    }

    private fun getDeviceLanguage() = Locale.getDefault().language

    private fun getDefaultRefreshRate(): Float {
        return (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.refreshRate
    }

    fun sendKeyEvent(
        action: Int,
        keyCode: Int,
        port: Int = 0,
    ) {
        queueEvent { LibretroDroid.onKeyEvent(port, action, keyCode) }
    }

    fun sendMotionEvent(
        source: Int,
        xAxis: Float,
        yAxis: Float,
        port: Int = 0,
    ) {
        queueEvent { LibretroDroid.onMotionEvent(port, source, xAxis, yAxis) }
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        val position =
            when (event?.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    normalizeTouchCoordinates(event.x, event.y)
                }

                MotionEvent.ACTION_UP -> {
                    TOUCH_EVENT_OUTSIDE
                }

                else -> null
            }

        if (position != null) {
            LibretroDroid.onTouchEvent(position.x, position.y)
        }

        return true
    }

    private fun clamp(
        x: Float,
        min: Float,
        max: Float,
    ) = minOf(maxOf(x, min), max)

    private fun normalizeTouchCoordinates(
        x: Float,
        y: Float,
    ): PointF {
        val x = clamp(2f * x / width - 1f, -1f, +1f)
        val y = clamp(2f * y / height - 1f, -1f, +1f)
        return PointF(x, y)
    }

    fun serializeState(useEmulationThread: Boolean = true): ByteArray {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.serializeState()
        }
    }

    fun setCheat(
        index: Int,
        enable: Boolean,
        code: String,
        useEmulationThread: Boolean = true,
    ) {
        runOnEmulationThread(useEmulationThread) {
            LibretroDroid.setCheat(index, enable, code)
        }
    }

    fun resetCheat(useEmulationThread: Boolean = true) {
        runOnEmulationThread(useEmulationThread) {
            LibretroDroid.resetCheat()
        }
    }

    fun setHardcoreMode(
        enabled: Boolean,
        useEmulationThread: Boolean = true,
    ): Boolean {
        return runOnEmulationThreadBounded(useEmulationThread, 8000L, false) {
            LibretroDroid.setHardcoreMode(enabled)
        }
    }

    /** Returns 0 if pause is allowed, or remaining frames (>0) required before pausing is allowed. */
    fun canPauseAchievements(): Int {
        return LibretroDroid.canPauseAchievements()
    }

    fun idleAchievements() {
        LibretroDroid.idleAchievements()
    }

    fun unserializeState(
        data: ByteArray,
        useEmulationThread: Boolean = true,
    ): Boolean {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.unserializeState(data)
        }
    }

    fun serializeSRAM(useEmulationThread: Boolean = true): ByteArray {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.serializeSRAM()
        }
    }

    /** The cartridge clock, to save next to the battery save; empty when the game has none. */
    fun serializeRTC(useEmulationThread: Boolean = true): ByteArray {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.serializeRTC()
        }
    }

    fun unserializeSRAM(
        data: ByteArray,
        useEmulationThread: Boolean = true,
    ): Boolean {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.unserializeSRAM(data)
        }
    }

    fun reset(useEmulationThread: Boolean = true) =
        runOnEmulationThread(useEmulationThread) {
            LibretroDroid.reset()
        }

    fun getGLRetroEvents(): Flow<GLRetroEvents> {
        return retroGLEventsSubject
    }

    fun getGLRetroErrors(): Flow<Int> {
        return retroGLIssuesErrors
    }

    fun getRumbleEvents(): Flow<RumbleEvent> {
        return rumbleEventsSubject
    }

    fun getAchievementEvents(): Flow<AchievementEvent> {
        return AchievementsBridge.events()
    }

    fun getAchievementsSnapshot(): AchievementsSnapshot {
        return LibretroDroid.getAchievementsSnapshot()
    }

    fun getControllers(): Array<Array<Controller>> {
        return LibretroDroid.getControllers()
    }

    fun setControllerType(
        port: Int,
        type: Int,
    ) {
        LibretroDroid.setControllerType(port, type)
    }

    fun getVariables(): Array<Variable> {
        return LibretroDroid.getVariables()
    }

    fun updateVariables(vararg variables: Variable) {
        variables.forEach {
            LibretroDroid.updateVariable(it)
        }
    }

    fun getAvailableDisks(useEmulationThread: Boolean = true): Int {
        return runOnEmulationThreadBounded(useEmulationThread, 1000L, 0) {
            LibretroDroid.availableDisks()
        }
    }

    fun getCurrentDisk(useEmulationThread: Boolean = true): Int {
        return runOnEmulationThreadBounded(useEmulationThread, 1000L, 0) {
            LibretroDroid.currentDisk()
        }
    }

    fun changeDisk(
        index: Int,
        useEmulationThread: Boolean = true,
    ) {
        runOnEmulationThread(useEmulationThread) { LibretroDroid.changeDisk(index) }
    }

    private fun getGLESVersion(context: Context): Int {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return if (activityManager.deviceConfigurationInfo.reqGlEsVersion >= 0x30000) {
            3
        } else {
            2
        }
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent?,
    ): Boolean {
        val mappedKey = GamepadsManager.getGamepadKeyEvent(keyCode)
        val port = (event?.device?.controllerNumber ?: 0) - 1

        if (event != null && port >= 0 && keyCode in GamepadsManager.GAMEPAD_KEYS) {
            sendKeyEvent(KeyEvent.ACTION_DOWN, mappedKey, port)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent?,
    ): Boolean {
        val mappedKey = GamepadsManager.getGamepadKeyEvent(keyCode)
        val port = (event?.device?.controllerNumber ?: 0) - 1

        if (event != null && port >= 0 && keyCode in GamepadsManager.GAMEPAD_KEYS) {
            sendKeyEvent(KeyEvent.ACTION_UP, mappedKey, port)
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        val port = (event?.device?.controllerNumber ?: 0) - 1
        if (port >= 0) {
            when (event?.source) {
                InputDevice.SOURCE_JOYSTICK -> {
                    sendMotionEvent(
                        MOTION_SOURCE_DPAD,
                        event.getAxisValue(MotionEvent.AXIS_HAT_X),
                        event.getAxisValue(MotionEvent.AXIS_HAT_Y),
                        port,
                    )
                    sendMotionEvent(
                        MOTION_SOURCE_ANALOG_LEFT,
                        event.getAxisValue(MotionEvent.AXIS_X),
                        event.getAxisValue(MotionEvent.AXIS_Y),
                        port,
                    )
                    sendMotionEvent(
                        MOTION_SOURCE_ANALOG_RIGHT,
                        event.getAxisValue(MotionEvent.AXIS_Z),
                        event.getAxisValue(MotionEvent.AXIS_RZ),
                        port,
                    )
                }
            }
        }
        return super.onGenericMotionEvent(event)
    }

    // These functions are called only after the GLSurfaceView has been created.
    private inner class RenderLifecycleObserver : LifecycleObserver {
        @OnLifecycleEvent(Lifecycle.Event.ON_RESUME)
        private fun resume() =
            catchExceptions {
                LibretroDroid.resume()
                onResume()
                isEmulationReady = true
            }

        @OnLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        private fun pause() =
            catchExceptions {
                isEmulationReady = false
                onPause()
                LibretroDroid.pause()
            }
    }

    inner class Renderer : GLSurfaceView.Renderer {
        override fun onDrawFrame(gl: GL10) =
            catchExceptions {
                if (isEmulationReady && !emulationHeld) {
                    LibretroDroid.step(this@GLRetroView)
                    lifecycle?.coroutineScope?.launch {
                        retroGLEventsSubject.emit(GLRetroEvents.FrameRendered)
                    }
                }
            }

        override fun onSurfaceChanged(
            gl: GL10,
            width: Int,
            height: Int,
        ) = catchExceptions {
            Thread.currentThread().priority = (Thread.NORM_PRIORITY + 1).coerceAtMost(Thread.MAX_PRIORITY)
            LibretroDroid.onSurfaceChanged(width, height)
        }

        override fun onSurfaceCreated(
            gl: GL10,
            config: EGLConfig,
        ) = catchExceptions {
            Thread.currentThread().priority = (Thread.NORM_PRIORITY + 1).coerceAtMost(Thread.MAX_PRIORITY)
            initializeCore()
            lifecycle?.coroutineScope?.launch {
                retroGLEventsSubject.emit(GLRetroEvents.SurfaceCreated)
            }
        }
    }

    // These functions are called from the GL thread.
    private fun initializeCore() =
        catchExceptions {
            if (isGameLoaded) return@catchExceptions
            when {
                data.gameFilePath != null -> loadGameFromPath(data.gameFilePath!!)
                data.gameFileBytes != null -> loadGameFromBytes(data.gameFileBytes!!)
                data.gameVirtualFiles.isNotEmpty() -> loadGameFromVirtualFiles(data.gameVirtualFiles)
            }
            data.saveRAMState?.let {
                LibretroDroid.unserializeSRAM(data.saveRAMState)
                data.saveRAMState = null
            }
            data.rtcState?.let {
                LibretroDroid.unserializeRTC(it)
                data.rtcState = null
            }
            LibretroDroid.onSurfaceCreated()
            isGameLoaded = true

            KtUtils.runOnUIThread {
                lifecycle?.addObserver(RenderLifecycleObserver())
            }
        }

    private fun loadGameFromVirtualFiles(virtualFiles: List<VirtualFile>) {
        val detachedVirtualFiles =
            virtualFiles
                .map { DetachedVirtualFile(it.virtualPath, it.fileDescriptor.detachFd()) }
        LibretroDroid.loadGameFromVirtualFiles(detachedVirtualFiles)
    }

    private fun loadGameFromBytes(gameFileBytes: ByteArray) {
        LibretroDroid.loadGameFromBytes(gameFileBytes)
    }

    private fun loadGameFromPath(gameFilePath: String) {
        LibretroDroid.loadGameFromPath(gameFilePath)
    }

    private fun catchExceptions(block: () -> Unit) {
        try {
            if (isAborted) return
            block()
        } catch (e: RetroException) {
            GlobalScope.launch {
                retroGLIssuesErrors.emit(e.errorCode)
            }
            isAborted = true
        } catch (e: Exception) {
            Log.e(TAG_LOG, "Error in GLRetroView", e)
            GlobalScope.launch {
                retroGLIssuesErrors.emit(LibretroDroid.ERROR_GENERIC)
            }
        }
    }

    private fun <T> runOnEmulationThread(
        useEmulationThread: Boolean,
        block: () -> T,
    ): T {
        if (!useEmulationThread || Thread.currentThread().name.startsWith("GLThread")) {
            return block()
        }

        val latch = CountDownLatch(1)
        var result: T? = null
        queueEvent {
            result = block()
            latch.countDown()
        }

        latch.awaitUninterruptibly()
        return result!!
    }

    private fun <T> runOnEmulationThreadBounded(
        useEmulationThread: Boolean,
        timeoutMs: Long,
        fallback: T,
        block: () -> T,
    ): T {
        if (!useEmulationThread || Thread.currentThread().name.startsWith("GLThread")) {
            return block()
        }
        if (!isGameLoaded || isDestroyed.get()) {
            return fallback
        }

        val latch = CountDownLatch(1)
        val expired = AtomicBoolean(false)
        var result: T? = null
        queueEvent {
            if (!expired.get()) {
                result = block()
            }
            latch.countDown()
        }

        return if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            result ?: fallback
        } else {
            expired.set(true)
            fallback
        }
    }

    private fun buildShader(config: ShaderConfig): GLRetroShader {
        return when (config) {
            is ShaderConfig.Default -> GLRetroShader(LibretroDroid.SHADER_DEFAULT)
            is ShaderConfig.CRT -> GLRetroShader(LibretroDroid.SHADER_CRT)
            is ShaderConfig.LCD -> GLRetroShader(LibretroDroid.SHADER_LCD)
            is ShaderConfig.Sharp -> GLRetroShader(LibretroDroid.SHADER_SHARP)
            is ShaderConfig.CUT ->
                GLRetroShader(
                    LibretroDroid.SHADER_UPSCALE_CUT,
                    buildParams(
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_USE_DYNAMIC_BLEND to
                            toParam(config.useDynamicBlend),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MIN_CONTRAST_EDGE to
                            toParam(config.blendMinContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MAX_CONTRAST_EDGE to
                            toParam(config.blendMaxContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MIN_SHARPNESS to
                            toParam(config.blendMinSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MAX_SHARPNESS to
                            toParam(config.blendMaxSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_STATIC_BLEND_SHARPNESS to
                            toParam(config.staticSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_EDGE_USE_FAST_LUMA to
                            toParam(config.edgeUseFastLuma),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_EDGE_MIN_VALUE to
                            toParam(config.edgeMinValue),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_EDGE_MIN_CONTRAST to
                            toParam(config.edgeMinContrast),
                    ),
                )

            is ShaderConfig.CUT2 ->
                GLRetroShader(
                    LibretroDroid.SHADER_UPSCALE_CUT2,
                    buildParams(
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_USE_DYNAMIC_BLEND to
                            toParam(config.useDynamicBlend),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MIN_CONTRAST_EDGE to
                            toParam(config.blendMinContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MAX_CONTRAST_EDGE to
                            toParam(config.blendMaxContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MIN_SHARPNESS to
                            toParam(config.blendMinSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MAX_SHARPNESS to
                            toParam(config.blendMaxSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_STATIC_BLEND_SHARPNESS to
                            toParam(config.staticSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_EDGE_USE_FAST_LUMA to
                            toParam(config.edgeUseFastLuma),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_SOFT_EDGES_SHARPENING to
                            toParam(config.softEdgesSharpening),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_SOFT_EDGES_SHARPENING_AMOUNT to
                            toParam(config.softEdgesSharpeningAmount),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_HARD_EDGES_SEARCH_MAX_ERROR to
                            toParam(config.hardEdgesSearchMaxError),
                    ),
                )

            is ShaderConfig.CUT3 ->
                GLRetroShader(
                    LibretroDroid.SHADER_UPSCALE_CUT3,
                    buildParams(
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_USE_DYNAMIC_BLEND to
                            toParam(config.useDynamicBlend),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MIN_CONTRAST_EDGE to
                            toParam(config.blendMinContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MAX_CONTRAST_EDGE to
                            toParam(config.blendMaxContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MIN_SHARPNESS to
                            toParam(config.blendMinSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MAX_SHARPNESS to
                            toParam(config.blendMaxSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_STATIC_BLEND_SHARPNESS to
                            toParam(config.staticSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_EDGE_USE_FAST_LUMA to
                            toParam(config.edgeUseFastLuma),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_SOFT_EDGES_SHARPENING to
                            toParam(config.softEdgesSharpening),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_SOFT_EDGES_SHARPENING_AMOUNT to
                            toParam(config.softEdgesSharpeningAmount),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_HARD_EDGES_SEARCH_MAX_ERROR to
                            toParam(config.hardEdgesSearchMaxError),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_HARD_EDGES_SEARCH_MAX_DISTANCE to
                            toParam(config.hardEdgesSearchMaxDistance),
                    ),
                )
        }
    }

    private fun toParam(param: Float): String {
        return param.toString()
    }

    private fun toParam(param: Boolean): String {
        return if (param) {
            "1"
        } else {
            "0"
        }
    }

    private fun toParam(param: Int): String {
        return param.toString()
    }

    private fun buildParams(vararg pairs: Pair<String, String?>): Map<String, String> {
        return pairs
            .filter { (key, value) -> value != null }
            .associate { (key, value) -> key to value!! }
    }

    /** This function gets called from the jni side.*/
    private fun sendRumbleEvent(
        port: Int,
        strengthWeak: Float,
        strengthStrong: Float,
    ) {
        lifecycle?.coroutineScope?.launch {
            rumbleEventsSubject.emit(RumbleEvent(port, strengthWeak, strengthStrong))
        }
    }

    private fun refreshAspectRatio() {
        runOnEmulationThread(true) {
            LibretroDroid.refreshAspectRatio()
        }
    }

    sealed class GLRetroEvents {
        object FrameRendered : GLRetroEvents()

        object SurfaceCreated : GLRetroEvents()
    }

    companion object {
        private val TAG_LOG = GLRetroView::class.java.simpleName

        const val MOTION_SOURCE_DPAD = LibretroDroid.MOTION_SOURCE_DPAD
        const val MOTION_SOURCE_ANALOG_LEFT = LibretroDroid.MOTION_SOURCE_ANALOG_LEFT
        const val MOTION_SOURCE_ANALOG_RIGHT = LibretroDroid.MOTION_SOURCE_ANALOG_RIGHT
        const val MOTION_SOURCE_POINTER = LibretroDroid.MOTION_SOURCE_POINTER

        const val ERROR_LOAD_LIBRARY = LibretroDroid.ERROR_LOAD_LIBRARY
        const val ERROR_LOAD_GAME = LibretroDroid.ERROR_LOAD_GAME
        const val ERROR_GL_NOT_COMPATIBLE = LibretroDroid.ERROR_GL_NOT_COMPATIBLE
        const val ERROR_SERIALIZATION = LibretroDroid.ERROR_SERIALIZATION
        const val ERROR_CHEAT = LibretroDroid.ERROR_CHEAT

        const val AUDIO_FILTER_OFF = LibretroDroid.AUDIO_FILTER_OFF
        const val AUDIO_FILTER_SMOOTH = LibretroDroid.AUDIO_FILTER_SMOOTH
        const val AUDIO_FILTER_GAME_BOY = LibretroDroid.AUDIO_FILTER_GAME_BOY
        const val AUDIO_FILTER_GAME_BOY_COLOR = LibretroDroid.AUDIO_FILTER_GAME_BOY_COLOR
        const val ERROR_GENERIC = LibretroDroid.ERROR_GENERIC

        const val FAST_FORWARD_AUDIO_KEEP_PITCH = LibretroDroid.FAST_FORWARD_AUDIO_KEEP_PITCH
        const val FAST_FORWARD_AUDIO_CLASSIC = LibretroDroid.FAST_FORWARD_AUDIO_CLASSIC
        const val FAST_FORWARD_AUDIO_MUTE = LibretroDroid.FAST_FORWARD_AUDIO_MUTE

        private val TOUCH_EVENT_OUTSIDE = PointF(-10f, 10f)
    }
}
