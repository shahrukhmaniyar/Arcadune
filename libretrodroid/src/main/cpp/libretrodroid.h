/*
 *     Copyright (C) 2019  Filippo Scognamiglio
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

#ifndef LIBRETRODROID_LIBRETRODROID_H
#define LIBRETRODROID_LIBRETRODROID_H

#include <jni.h>

#include <EGL/egl.h>

#include <string>
#include <vector>
#include <unordered_map>
#include <unordered_set>
#include <mutex>
#include <atomic>
#include <chrono>
#include <memory>
#include <optional>

#include "log.h"
#include "core.h"
#include "audio.h"
#include "video.h"
#include "renderers/renderer.h"
#include "fpssync.h"
#include "input.h"
#include "rumble.h"
#include "shadermanager.h"
#include "utils/javautils.h"
#include "environment.h"
#include "vfs/vfsfile.h"
#include "renderers/es3/framebufferrenderer.h"
#include "renderers/es2/imagerendereres2.h"
#include "renderers/es3/imagerendereres3.h"
#include "utils/rect.h"
#include "achievements.h"

namespace libretrodroid {

class LibretroDroid {
public:
    static LibretroDroid& getInstance()
    {
        static LibretroDroid instance;
        return instance;
    }
    LibretroDroid(LibretroDroid const&) = delete;
    void operator=(LibretroDroid const&) = delete;

    void setViewport(Rect viewportRect);

private:
    LibretroDroid() {}

public:
    void setCheat(unsigned index, bool enabled, const std::string& code);
    void resetCheat();

    std::pair<int8_t*, size_t> serializeState();
    bool unserializeState(int8_t *data, size_t size);

    std::pair<int8_t *, size_t> serializeSRAM();
    jboolean unserializeSRAM(int8_t *data, size_t size);
    std::vector<int8_t> serializeRTC();
    bool unserializeRTC(const int8_t *data, size_t size);

    void onSurfaceCreated();
    void onSurfaceChanged(unsigned int width, unsigned int height);

    void create(
        unsigned int GLESVersion,
        const std::string& soFilePath,
        const std::string& systemDir,
        const std::string& savesDir,
        std::vector<Variable> variables,
        const ShaderManager::Config& shaderConfig,
        float refreshRate,
        bool lowLatencyAudio,
        bool enableVirtualFileSystem,
        bool enableMicrophone,
        bool duplicateFrames,
        std::optional<ImmersiveMode::Config> immersiveModeConfig,
        const std::string& language
    );
    void resume();
    void step();
    void pause();
    void destroy();

    void reset();

    void loadGameFromPath(const std::string &gamePath);
    void loadGameFromBytes(const int8_t *data, size_t size);
    void loadGameFromVirtualFiles(std::vector<VFSFile> virtualFiles);

    void onKeyEvent(unsigned int port, int action, int keyCode);
    void onMotionEvent(unsigned int port, unsigned int source, float xAxis, float yAxis);
    void onTouchEvent(float xAxis, float yAxis);

    void refreshAspectRatio();
    float getAspectRatio();

    bool requiresVideoRefresh() const;
    void clearRequiresVideoRefresh();

    std::vector<Variable> getVariables();
    void updateVariable(const Variable& variable);

    std::vector<std::vector<struct Controller>> getControllers();
    void setControllerType(unsigned int port, unsigned int type);

    int availableDisks();
    int currentDisk();
    void changeDisk(unsigned int index);

    void setRumbleEnabled(bool enabled);
    bool isRumbleEnabled() const;
    void handleRumbleUpdates(const std::function<void(int, float, float)> &handler);

    void setFrameSpeed(unsigned int speed);
    void setFastForwardAudioMode(int mode);

    void setAudioEnabled(bool enabled);

    void setShaderConfig(ShaderManager::Config shaderConfig);

    void setViewportAlignment(unsigned int viewportAlignment);
    // Below 0: the game's own shape. 0: stretch to the viewport. Above 0: that width / height ratio.
    void setAspectRatioOverride(float ratio);
    void setAudioFilter(int mode);
    int getAudioDropoutCount();
    void setScreenRegions(const std::vector<VideoLayout::ScreenRegion>& regions);
    void setImmersiveBackgroundVisible(bool visible);

    void configureAchievements(const AchievementsConfig& config);
    bool setHardcoreMode(bool enabled);
    bool canPauseAchievements(int* outFramesRemaining = nullptr);
    void idleAchievements();
    void completeAchievementHttpRequest(
        uint64_t requestId,
        int httpStatusCode,
        const char* responseBody,
        size_t responseLength
    );
    NativeAchievementsSnapshot captureAchievementsSnapshot();

    void resetGlobalVariables();

    // Handle callbacks
    void handleVideoRefresh(const void *data, unsigned width, unsigned height, size_t pitch);
    size_t handleAudioCallback(const int16_t* data, size_t frames);
    int16_t handleSetInputState(unsigned port, unsigned device, unsigned index, unsigned id);
    uintptr_t handleGetCurrentFrameBuffer();

private:
    enum class LoadedGameMode {
        NONE,
        PATH,
        BYTES,
        VIRTUAL_FILES
    };

    void updateAudioSampleRateMultiplier();
    float findDefaultAspectRatio(const retro_system_av_info &system_av_info);
    void afterGameLoad();
    void refreshAvAndAudioLocked();
    void buildTimingAndAudioLocked(double fps, double sampleRate);
    void applyTimingLocked(double fps, double sampleRate);
    void recreateVideoSurfaceLocked();
    std::vector<int8_t> captureSramVectorLocked();
    void restoreSramVectorLocked(const std::vector<int8_t>& sram);
    std::vector<int8_t> captureMemoryVectorLocked(unsigned id);
    void restoreMemoryVectorLocked(unsigned id, const std::vector<int8_t>& memory);
    bool reloadCurrentGameIntoCoreLocked();
    bool performCleanHardcoreRestartLocked();

protected:
    static void callback_hw_video_refresh(const void *data, unsigned width, unsigned height, size_t pitch);
    static size_t callback_set_audio_sample_batch(const int16_t* data, size_t frames);
    static void callback_audio_sample(int16_t left, int16_t right);
    static int16_t callback_set_input_state(unsigned port, unsigned device, unsigned index, unsigned id);
    static uintptr_t callback_get_current_framebuffer();
    static void callback_retro_set_input_poll();

private:
    unsigned int frameSpeed = 1;
    bool skipVideoFrame = false;
    int fastForwardAudioMode = Audio::FF_AUDIO_KEEP_PITCH;
    bool audioEnabled = true;
    bool preferLowLatencyAudio = false;
    bool rumbleEnabled = false;

    ShaderManager::Config fragmentShaderConfig = ShaderManager::Config {
        ShaderManager::Type::SHADER_DEFAULT, { }
    };

    Rect viewportRect = Rect(0.0F, 0.0F, 1.0F, 1.0F);
    unsigned int viewportAlignment = V_ALIGN_CENTER;
    std::vector<VideoLayout::ScreenRegion> screenRegions;
    float screenRefreshRate = 60.0;
    // The frame rate and sound rate the timing and the sound stream were last built for.
    double contentFps = 0;
    double contentSampleRate = 0;

    // Pacing by sound (see updateSoundPacingLocked).
    std::atomic<long long> soundFramesProduced { 0 };
    bool soundPaced = false;
    long long paceWindowRuns = 0;
    long long paceWindowSound = 0;
    // How far the game is ahead of the frames due, in frames, and how many frames one run covers.
    double soundAheadFrames = 0;
    double framesPerRun = 1;
    // Whether the core showed a picture from its frame callback during this step (see step).
    bool pictureDrawnThisStep = false;
    static constexpr long long PACE_WINDOW_RUNS = 60;
    static constexpr double SOUND_PACED_ABOVE = 1.3;
    static constexpr double SOUND_PACED_BELOW = 1.15;
    static constexpr double WHOLE_FRAMES_TOLERANCE = 0.15;
    static constexpr double MAX_FRAMES_BEHIND = 6;
    void updateSoundPacingLocked(long long runSound);
    void resetSoundPacingLocked();
    int openglESVersion = 2;
    bool skipDuplicateFrames = false;
    bool immersiveModeEnabled = false;
    bool immersiveBackgroundVisible = true;
    ImmersiveMode::Config immersiveModeConfig {};

    float defaultAspectRatio = 1.0;
    float aspectRatioOverride = -1.0F;
    int audioFilter = 0;
    bool dirtyVideo = false;
    bool gameLoaded = false;
    bool sramLoadFailedSizeMismatch_ = false;

    std::string coreSoFilePath_;
    LoadedGameMode loadedGameMode_ = LoadedGameMode::NONE;
    std::string loadedGamePath_;
    std::vector<int8_t> pristineRomBytes_;
    std::vector<int8_t> activeRomBytes_;
    std::string activeGamePathCString_;
    unsigned int lastSurfaceWidth_ = 0;
    unsigned int lastSurfaceHeight_ = 0;
    std::unordered_map<unsigned int, unsigned int> controllerTypes_;

    std::mutex coreLock;

    std::unique_ptr<Core> core;
    std::unique_ptr<Audio> audio;
    std::unique_ptr<Video> video;
    std::unique_ptr<FPSSync> fpsSync;
    std::unique_ptr<Input> input;
    std::unique_ptr<Rumble> rumble;
};

} //namespace libretrodroid

#endif //LIBRETRODROID_LIBRETRODROID_H
