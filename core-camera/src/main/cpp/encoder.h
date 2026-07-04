#pragma once

#include <cstdint>

#include <media/NdkMediaCodec.h>
#include <media/NdkMediaMuxer.h>

struct ANativeWindow;

// HEVC surface-input encoder + MP4 muxer, all NDK (no JVM involvement on the
// hot path). Presentation timestamps come from eglPresentationTimeANDROID.
class VideoEncoder {
public:
    bool start(const char* path, int width, int height, int fps, int bitrateBps);
    ANativeWindow* inputWindow() { return window_; }

    // Pump any pending output packets into the muxer. Call after every frame.
    void drain(bool endOfStream);

    // Signal EOS, drain, finalize the file. Returns frames written.
    int64_t stop();

    int64_t framesWritten() const { return framesWritten_; }

private:
    AMediaCodec* codec_ = nullptr;
    AMediaMuxer* muxer_ = nullptr;
    ANativeWindow* window_ = nullptr;
    int fd_ = -1;
    ssize_t track_ = -1;
    bool muxerStarted_ = false;
    int64_t framesWritten_ = 0;
};
