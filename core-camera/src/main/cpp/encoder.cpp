#include "encoder.h"

#include <fcntl.h>
#include <unistd.h>

#include <android/native_window.h>

#include "log_util.h"

namespace {
constexpr int64_t kDequeueTimeoutUs = 0;
constexpr int64_t kEosTimeoutUs = 100000;
constexpr int32_t kColorFormatSurface = 0x7F000789;  // COLOR_FormatSurface
}  // namespace

bool VideoEncoder::start(const char* path, int width, int height, int fps, int bitrateBps) {
    codec_ = AMediaCodec_createEncoderByType("video/hevc");
    if (!codec_) {
        LOGE("Encoder: no video/hevc encoder");
        return false;
    }

    AMediaFormat* fmt = AMediaFormat_new();
    AMediaFormat_setString(fmt, AMEDIAFORMAT_KEY_MIME, "video/hevc");
    AMediaFormat_setInt32(fmt, AMEDIAFORMAT_KEY_WIDTH, width);
    AMediaFormat_setInt32(fmt, AMEDIAFORMAT_KEY_HEIGHT, height);
    AMediaFormat_setInt32(fmt, AMEDIAFORMAT_KEY_COLOR_FORMAT, kColorFormatSurface);
    AMediaFormat_setInt32(fmt, AMEDIAFORMAT_KEY_BIT_RATE, bitrateBps);
    AMediaFormat_setInt32(fmt, AMEDIAFORMAT_KEY_FRAME_RATE, fps);
    AMediaFormat_setInt32(fmt, AMEDIAFORMAT_KEY_I_FRAME_INTERVAL, 1);

    media_status_t st = AMediaCodec_configure(codec_, fmt, nullptr, nullptr,
                                              AMEDIACODEC_CONFIGURE_FLAG_ENCODE);
    AMediaFormat_delete(fmt);
    if (st != AMEDIA_OK) {
        LOGE("Encoder: configure failed %d (%dx%d @%d)", st, width, height, fps);
        return false;
    }

    st = AMediaCodec_createInputSurface(codec_, &window_);
    if (st != AMEDIA_OK || !window_) {
        LOGE("Encoder: createInputSurface failed %d", st);
        return false;
    }

    fd_ = open(path, O_CREAT | O_TRUNC | O_RDWR, 0644);
    if (fd_ < 0) {
        LOGE("Encoder: cannot open %s", path);
        return false;
    }
    muxer_ = AMediaMuxer_new(fd_, AMEDIAMUXER_OUTPUT_FORMAT_MPEG_4);
    if (!muxer_) {
        LOGE("Encoder: muxer create failed");
        return false;
    }

    st = AMediaCodec_start(codec_);
    if (st != AMEDIA_OK) {
        LOGE("Encoder: start failed %d", st);
        return false;
    }
    framesWritten_ = 0;
    LOGI("Encoder: HEVC %dx%d @%dfps %.0f Mbps -> %s", width, height, fps,
         bitrateBps / 1e6, path);
    return true;
}

void VideoEncoder::drain(bool endOfStream) {
    if (!codec_) return;
    const int64_t timeout = endOfStream ? kEosTimeoutUs : kDequeueTimeoutUs;
    while (true) {
        AMediaCodecBufferInfo info;
        ssize_t idx = AMediaCodec_dequeueOutputBuffer(codec_, &info, timeout);
        if (idx == AMEDIACODEC_INFO_TRY_AGAIN_LATER) {
            if (!endOfStream) break;
            LOGW("Encoder: EOS drain timeout");
            break;
        } else if (idx == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
            AMediaFormat* ofmt = AMediaCodec_getOutputFormat(codec_);
            track_ = AMediaMuxer_addTrack(muxer_, ofmt);
            AMediaFormat_delete(ofmt);
            AMediaMuxer_start(muxer_);
            muxerStarted_ = true;
        } else if (idx == AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED) {
            // ignore
        } else if (idx >= 0) {
            if ((info.flags & AMEDIACODEC_BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 &&
                muxerStarted_) {
                size_t bufSize = 0;
                uint8_t* buf = AMediaCodec_getOutputBuffer(codec_, idx, &bufSize);
                if (buf) {
                    AMediaMuxer_writeSampleData(muxer_, track_, buf, &info);
                    framesWritten_++;
                }
            }
            AMediaCodec_releaseOutputBuffer(codec_, idx, false);
            if (info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) break;
        }
    }
}

int64_t VideoEncoder::stop() {
    if (codec_) {
        AMediaCodec_signalEndOfInputStream(codec_);
        drain(true);
        AMediaCodec_stop(codec_);
        AMediaCodec_delete(codec_);
        codec_ = nullptr;
    }
    if (muxer_) {
        if (muxerStarted_) AMediaMuxer_stop(muxer_);
        AMediaMuxer_delete(muxer_);
        muxer_ = nullptr;
        muxerStarted_ = false;
    }
    if (fd_ >= 0) {
        close(fd_);
        fd_ = -1;
    }
    if (window_) {
        ANativeWindow_release(window_);
        window_ = nullptr;
    }
    LOGI("Encoder: stopped, %lld frames written", static_cast<long long>(framesWritten_));
    return framesWritten_;
}
