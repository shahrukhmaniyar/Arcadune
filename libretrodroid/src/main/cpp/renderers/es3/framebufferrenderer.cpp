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

#include "framebufferrenderer.h"
#include "es3utils.h"
#include "../../log.h"

#include <stdexcept>

namespace libretrodroid {

FramebufferRenderer::FramebufferRenderer(
    unsigned width,
    unsigned height,
    bool depth,
    bool stencil,
    ShaderManager::Chain shaders
) {
    this->depth = depth;
    this->stencil = stencil;
    this->width = width;
    this->height = height;
    this->shaders = std::move(shaders);

    initializeBuffers();
}

void FramebufferRenderer::onNewFrame(const void *data, unsigned width, unsigned height, size_t pitch) {
    Renderer::onNewFrame(data, width, height, pitch);

    // The framebuffer starts at the game's base size, but a core may draw its frames at another size (SwanStation
    // draws at its display resolution) and says so here. Sized differently, the picture was clipped or only part of
    // it filled the screen; from the next frame on, the framebuffer matches what the core reports.
    bool refused = width == refusedWidth && height == refusedHeight;
    if (width > 0 && height > 0 && !refused && (width != this->width || height != this->height)) {
        updateRenderedResolution(width, height);
    }

    if (isDirty) {
        initializeBuffers();
        isDirty = false;
    }
}

void FramebufferRenderer::initializeBuffers() {
    std::unique_ptr<ES3Utils::Framebuffers> newPasses = std::make_unique<ES3Utils::Framebuffers>();
    std::unique_ptr<ES3Utils::Framebuffer> newFramebuffer;
    try {
        newPasses = ES3Utils::buildShaderPasses(width, height, shaders);
        newFramebuffer = ES3Utils::createFramebuffer(width, height, shaders.linearTexture, false, depth, stencil);
    } catch (const std::runtime_error &e) {
        // A frame bigger than the GPU can draw into (a high resolution scale on a 640-wide screen) closed the
        // game. With a working size from before, keep it: the picture may be cropped, but the game goes on and
        // this size is not tried again.
        if (builtWidth == 0 || builtHeight == 0) throw;
        LOGE("Keeping the %ux%u framebuffer, %ux%u is too big", builtWidth, builtHeight, width, height);
        for (auto &pass : *newPasses) ES3Utils::deleteFramebuffer(std::move(pass));
        refusedWidth = width;
        refusedHeight = height;
        width = builtWidth;
        height = builtHeight;
        return;
    }

    framebuffers = std::move(newPasses);
    if (framebuffer != nullptr && framebuffer->framebuffer != 0) {
        // Some cores (YabaSanshiro) ask for the framebuffer once and keep drawing into it. A new framebuffer
        // here left them drawing into the old one, and the screen stayed black. The new picture memory is
        // put into the framebuffer the core already has, so its number never changes.
        unsigned int keptName = framebuffer->framebuffer;
        glBindFramebuffer(GL_FRAMEBUFFER, keptName);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, newFramebuffer->texture, 0);
        if (newFramebuffer->depth.has_value()) {
            glFramebufferRenderbuffer(
                GL_FRAMEBUFFER,
                stencil ? GL_DEPTH_STENCIL_ATTACHMENT : GL_DEPTH_ATTACHMENT,
                GL_RENDERBUFFER,
                newFramebuffer->depth.value()
            );
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glDeleteFramebuffers(1, &newFramebuffer->framebuffer);
        newFramebuffer->framebuffer = keptName;
        framebuffer->framebuffer = 0;
    }
    ES3Utils::deleteFramebuffer(std::move(framebuffer));
    framebuffer = std::move(newFramebuffer);
    builtWidth = width;
    builtHeight = height;
}

uintptr_t FramebufferRenderer::getTexture() {
    return framebuffer->texture;
}

uintptr_t FramebufferRenderer::getFramebuffer() {
    return framebuffer->framebuffer;
}

void FramebufferRenderer::setPixelFormat(int pixelFormat) {
    // TODO... Here we should handle 32bit framebuffers.
}

void FramebufferRenderer::updateRenderedResolution(unsigned int width, unsigned int height) {
    if (this->width != width || this->height != height) {
        this->width = width;
        this->height = height;
        isDirty = true;
    }
}

bool FramebufferRenderer::rendersInVideoCallback() {
    return true;
}

void FramebufferRenderer::setShaders(ShaderManager::Chain shaders) {
    if (shaders != this->shaders) {
        this->shaders = shaders;
        isDirty = true;
    }
}

Renderer::PassData FramebufferRenderer::getPassData(unsigned int layer) {
    PassData result;

    if (layer >= 0 && layer < framebuffers->size()) {
        result.framebuffer = framebuffers->at(layer)->framebuffer;
        result.width = framebuffers->at(layer)->width;
        result.height = framebuffers->at(layer)->height;
    }

    if (layer > 0 && layer < framebuffers->size() + 1) {
        result.texture = framebuffers->at(layer - 1)->texture;
    }

    return result;
}

} //namespace libretrodroid
