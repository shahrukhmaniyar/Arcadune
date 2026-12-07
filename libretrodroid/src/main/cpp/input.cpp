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

#include "input.h"

#include <chrono>
#include <cmath>

#include <android/input.h>
#include <android/keycodes.h>

#include "../../libretro-common/include/libretro.h"

namespace libretrodroid {

int16_t Input::getInputState(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port >= 4 || port < 0) return 0;

    // Cores may ask with a subclass of a device (a light gun type, say): answer for its base type.
    switch (device & RETRO_DEVICE_MASK) {
        case RETRO_DEVICE_JOYPAD: {
            switch (id) {
                case RETRO_DEVICE_ID_JOYPAD_LEFT: {
                    bool axis = pads[port].dpadXAxis == -1;
                    bool buttons = anyPressed(
                        port,
                        RETRO_DEVICE_ID_JOYPAD_LEFT,
                        Input::RETRO_DEVICE_ID_JOYPAD_DOWN_LEFT,
                        Input::RETRO_DEVICE_ID_JOYPAD_UP_LEFT
                    );
                    return axis || buttons;
                }
                case RETRO_DEVICE_ID_JOYPAD_RIGHT: {
                    bool axis = pads[port].dpadXAxis == 1;
                    bool buttons = anyPressed(
                        port,
                        RETRO_DEVICE_ID_JOYPAD_RIGHT,
                        Input::RETRO_DEVICE_ID_JOYPAD_UP_RIGHT,
                        Input::RETRO_DEVICE_ID_JOYPAD_DOWN_RIGHT
                    );
                    return axis || buttons;
                }
                case RETRO_DEVICE_ID_JOYPAD_UP: {
                    bool axis = pads[port].dpadYAxis == -1;
                    bool buttons = anyPressed(
                        port,
                        RETRO_DEVICE_ID_JOYPAD_UP,
                        Input::RETRO_DEVICE_ID_JOYPAD_UP_LEFT,
                        Input::RETRO_DEVICE_ID_JOYPAD_UP_RIGHT
                    );
                    return axis || buttons;
                }
                case RETRO_DEVICE_ID_JOYPAD_DOWN: {
                    bool axis = pads[port].dpadYAxis == 1;
                    bool buttons = anyPressed(
                        port,
                        RETRO_DEVICE_ID_JOYPAD_DOWN,
                        Input::RETRO_DEVICE_ID_JOYPAD_DOWN_LEFT,
                        Input::RETRO_DEVICE_ID_JOYPAD_DOWN_RIGHT
                    );
                    return axis || buttons;
                }
                default:
                    return anyPressed(port, id);
            }
        }

        case RETRO_DEVICE_ANALOG: {
            switch (index) {
                case RETRO_DEVICE_INDEX_ANALOG_LEFT:
                    switch (id) {
                        case RETRO_DEVICE_ID_ANALOG_X:
                            return (int16_t) (pads[port].joypadLeftXAxis * MAX_RANGE_MOTION);
                        case RETRO_DEVICE_ID_ANALOG_Y:
                            return (int16_t) (pads[port].joypadLeftYAxis * MAX_RANGE_MOTION);
                        default:
                            return 0;
                    }
                case RETRO_DEVICE_INDEX_ANALOG_RIGHT:
                    switch (id) {
                        case RETRO_DEVICE_ID_ANALOG_X:
                            return (int16_t) (pads[port].joypadRightXAxis * MAX_RANGE_MOTION);
                        case RETRO_DEVICE_ID_ANALOG_Y:
                            return (int16_t) (pads[port].joypadRightYAxis * MAX_RANGE_MOTION);
                        default:
                            return 0;
                    }
                default:
                    return 0;
            }
        }

        case RETRO_DEVICE_POINTER: {
            // TODO... Here we should hanlde multitouch...
            if (index > 0) {
                return 0;
            }

            switch (id) {
                case RETRO_DEVICE_ID_POINTER_PRESSED: {
                    bool isXActive = pads[port].pointerScreenXAxis >= 0;
                    bool isYActive = pads[port].pointerScreenYAxis >= 0;
                    return (int16_t) (isXActive && isYActive ? 1 : 0);
                }

                case RETRO_DEVICE_ID_POINTER_X:
                    return (int16_t) (2.0 * (pads[port].pointerScreenXAxis - 0.5f) * MAX_RANGE_MOTION);

                case RETRO_DEVICE_ID_POINTER_Y:
                    return (int16_t) (2.0 * (pads[port].pointerScreenYAxis - 0.5f) * MAX_RANGE_MOTION);

                default:
                    return 0;
            }
        }

        case RETRO_DEVICE_LIGHTGUN:
            return getLightGunState(port, id);

        default:
            return 0;
    }
}

/**
 * A light gun aimed with the touch screen: the finger shows where it points and pulls the trigger. The aim stays
 * where the last finger was after it lifts, because a light gun game checks what the gun sees on the frames after
 * the trigger is pulled (the NES Zapper and the Light Phaser wait for the target to flash white). The trigger is
 * held for at least [LIGHT_GUN_MIN_TRIGGER_MS], so even a quick tap lasts a few frames. The gun's other buttons
 * are the RetroPad buttons of its port and of port 1 (where the on-screen controls are): A and B for its two side
 * buttons (the Super Scope's Cursor and Turbo), X to fire off the screen, Start and Select.
 */
int16_t Input::getLightGunState(unsigned port, unsigned id) {
    const float aimX = lightGunAimX.load();
    const float aimY = lightGunAimY.load();
    const bool onScreen = aimX >= 0.0F && aimX <= 1.0F && aimY >= 0.0F && aimY <= 1.0F;

    switch (id) {
        case RETRO_DEVICE_ID_LIGHTGUN_SCREEN_X:
            return onScreen ? (int16_t) (2.0F * (aimX - 0.5F) * MAX_RANGE_MOTION) : 0;
        case RETRO_DEVICE_ID_LIGHTGUN_SCREEN_Y:
            return onScreen ? (int16_t) (2.0F * (aimY - 0.5F) * MAX_RANGE_MOTION) : 0;
        case RETRO_DEVICE_ID_LIGHTGUN_IS_OFFSCREEN:
            return (int16_t) (onScreen ? 0 : 1);
        case RETRO_DEVICE_ID_LIGHTGUN_TRIGGER: {
            if (lightGunTouching.load()) return 1;
            const int64_t heldFor = nowMillis() - lightGunPressedAtMs.load();
            return (int16_t) (heldFor >= 0 && heldFor < LIGHT_GUN_MIN_TRIGGER_MS ? 1 : 0);
        }
        case RETRO_DEVICE_ID_LIGHTGUN_RELOAD:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_X);
        case RETRO_DEVICE_ID_LIGHTGUN_AUX_A:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_A);
        case RETRO_DEVICE_ID_LIGHTGUN_AUX_B:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_B);
        case RETRO_DEVICE_ID_LIGHTGUN_AUX_C:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_Y);
        case RETRO_DEVICE_ID_LIGHTGUN_PAUSE:
        case RETRO_DEVICE_ID_LIGHTGUN_START:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_START);
        case RETRO_DEVICE_ID_LIGHTGUN_SELECT:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_SELECT);
        case RETRO_DEVICE_ID_LIGHTGUN_DPAD_UP:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_UP);
        case RETRO_DEVICE_ID_LIGHTGUN_DPAD_DOWN:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_DOWN);
        case RETRO_DEVICE_ID_LIGHTGUN_DPAD_LEFT:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_LEFT);
        case RETRO_DEVICE_ID_LIGHTGUN_DPAD_RIGHT:
            return gunButton(port, RETRO_DEVICE_ID_JOYPAD_RIGHT);
        default:
            // RETRO_DEVICE_ID_LIGHTGUN_X / _Y ask how far a mouse-like gun moved: an aimed gun never does.
            return 0;
    }
}

int16_t Input::gunButton(unsigned port, unsigned joypadId) const {
    return (int16_t) (anyPressed(port, joypadId) || anyPressed(0, joypadId) ? 1 : 0);
}

int64_t Input::nowMillis() {
    return std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now().time_since_epoch()
    ).count();
}

int Input::convertAndroidToLibretroKey(int keyCode) const {
    switch (keyCode) {
        case AKEYCODE_BUTTON_START:
            return RETRO_DEVICE_ID_JOYPAD_START;
        case AKEYCODE_BUTTON_SELECT:
            return RETRO_DEVICE_ID_JOYPAD_SELECT;
        case AKEYCODE_BUTTON_A:
            return RETRO_DEVICE_ID_JOYPAD_A;
        case AKEYCODE_BUTTON_X:
            return RETRO_DEVICE_ID_JOYPAD_X;
        case AKEYCODE_BUTTON_Y:
            return RETRO_DEVICE_ID_JOYPAD_Y;
        case AKEYCODE_BUTTON_B:
            return RETRO_DEVICE_ID_JOYPAD_B;
        case AKEYCODE_BUTTON_L1:
            return RETRO_DEVICE_ID_JOYPAD_L;
        case AKEYCODE_BUTTON_L2:
            return RETRO_DEVICE_ID_JOYPAD_L2;
        case AKEYCODE_BUTTON_R1:
            return RETRO_DEVICE_ID_JOYPAD_R;
        case AKEYCODE_BUTTON_R2:
            return RETRO_DEVICE_ID_JOYPAD_R2;
        case AKEYCODE_BUTTON_THUMBL:
            return RETRO_DEVICE_ID_JOYPAD_L3;
        case AKEYCODE_BUTTON_THUMBR:
            return RETRO_DEVICE_ID_JOYPAD_R3;
        case AKEYCODE_DPAD_UP:
            return RETRO_DEVICE_ID_JOYPAD_UP;
        case AKEYCODE_DPAD_DOWN:
            return RETRO_DEVICE_ID_JOYPAD_DOWN;
        case AKEYCODE_DPAD_LEFT:
            return RETRO_DEVICE_ID_JOYPAD_LEFT;
        case AKEYCODE_DPAD_RIGHT:
            return RETRO_DEVICE_ID_JOYPAD_RIGHT;
        case AKEYCODE_DPAD_UP_RIGHT:
            return Input::RETRO_DEVICE_ID_JOYPAD_UP_RIGHT;
        case AKEYCODE_DPAD_UP_LEFT:
            return Input::RETRO_DEVICE_ID_JOYPAD_UP_LEFT;
        case AKEYCODE_DPAD_DOWN_RIGHT:
            return Input::RETRO_DEVICE_ID_JOYPAD_DOWN_RIGHT;
        case AKEYCODE_DPAD_DOWN_LEFT:
            return Input::RETRO_DEVICE_ID_JOYPAD_DOWN_LEFT;
        default:
            return UNKNOWN_KEY;
    }
}

void Input::onKeyEvent(unsigned int port, int action, int keyCode) {
    int retroKeyCode = convertAndroidToLibretroKey(keyCode);
    if (retroKeyCode == UNKNOWN_KEY) {
        return;
    }

    if (action == AKEY_EVENT_ACTION_DOWN) {
        pads[port].pressedKeys.insert(retroKeyCode);
    } else if (action == AKEY_EVENT_ACTION_UP) {
        pads[port].pressedKeys.erase(retroKeyCode);
    }
}

void Input::onMotionEvent(int port, int motionSource, float xAxis, float yAxis) {
    switch (motionSource) {
        case Input::MOTION_SOURCE_DPAD:
            pads[port].dpadXAxis = (int) round(xAxis);
            pads[port].dpadYAxis = (int) round(yAxis);
            break;

        case Input::MOTION_SOURCE_ANALOG_LEFT:
            pads[port].joypadLeftXAxis = xAxis;
            pads[port].joypadLeftYAxis = yAxis;
            break;

        case Input::MOTION_SOURCE_ANALOG_RIGHT:
            pads[port].joypadRightXAxis = xAxis;
            pads[port].joypadRightYAxis = yAxis;
            break;

        case Input::MOTION_SOURCE_POINTER: {
            pads[port].pointerScreenXAxis = xAxis;
            pads[port].pointerScreenYAxis = yAxis;

            // The touch screen also aims the light gun (only the first finger reaches here).
            const bool touching = xAxis >= 0.0F && xAxis <= 1.0F && yAxis >= 0.0F && yAxis <= 1.0F;
            if (touching) {
                lightGunAimX.store(xAxis);
                lightGunAimY.store(yAxis);
                if (!lightGunTouching.exchange(true)) {
                    lightGunPressedAtMs.store(nowMillis());
                }
            } else {
                lightGunTouching.store(false);
            }
            break;
        }
    }
}

void Input::clearAll() {
    for (auto &pad : pads) {
        pad.pressedKeys.clear();
        pad.dpadXAxis = 0;
        pad.dpadYAxis = 0;
        pad.joypadLeftXAxis = 0.0f;
        pad.joypadLeftYAxis = 0.0f;
        pad.joypadRightXAxis = 0.0f;
        pad.joypadRightYAxis = 0.0f;
        pad.pointerScreenXAxis = -1.0f;
        pad.pointerScreenYAxis = -1.0f;
    }
    lightGunAimX.store(-1.0F);
    lightGunAimY.store(-1.0F);
    lightGunTouching.store(false);
    lightGunPressedAtMs.store(INT64_MIN / 2);
}

template<typename... T>
bool Input::anyPressed(unsigned int port, unsigned int id, T &... args) const {
    return anyPressed(port, id) || anyPressed(port, args...);
}

bool Input::anyPressed(unsigned int port, unsigned int id) const {
    return pads[port].pressedKeys.count(id) > 0;
}

} //namespace libretrodroid
