#include <android/log.h>
#include <jni.h>

#include <algorithm>
#include <cstdint>
#include <memory>
#include <optional>
#include <string>
#include <utility>

#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>

namespace {

constexpr auto kLogTag = "OverdriveDiscord";
constexpr auto kActivityName = "CommsCord";
constexpr auto kActivityIcon = "commscord";
constexpr jint kNoResult = 0;
constexpr jint kUpdateAccepted = 1;
constexpr jint kUpdateRejected = 2;
constexpr jsize kPresenceTextLimit = 128;

// JNI calls and the SDK callback pump are confined to the main thread by Kotlin.
std::unique_ptr<discordpp::Client> client;
jlong applicationId = 0;
std::uint64_t updateGeneration = 0;
jint updateResult = kNoResult;

void throwJava(JNIEnv* env, const char* exceptionName, const char* message) {
    if (jclass exception = env->FindClass(exceptionName)) {
        env->ThrowNew(exception, message);
    }
}

std::optional<std::string> toUtf8(JNIEnv* env, jstring value) {
    // JNI's GetStringUTFChars uses modified UTF-8. Java's UTF-8 encoder preserves
    // supplementary characters, such as emoji in an artist or track name.
    jclass stringClass = env->FindClass("java/lang/String");
    if (stringClass == nullptr) return std::nullopt;

    jmethodID getBytes = env->GetMethodID(stringClass, "getBytes", "(Ljava/lang/String;)[B");
    if (getBytes == nullptr) return std::nullopt;

    jstring charset = env->NewStringUTF("UTF-8");
    if (charset == nullptr) return std::nullopt;

    auto bytes = static_cast<jbyteArray>(env->CallObjectMethod(value, getBytes, charset));
    if (env->ExceptionCheck() || bytes == nullptr) return std::nullopt;

    // Read one byte beyond the RPC text budget so we can detect a split code point.
    const jsize length = std::min(env->GetArrayLength(bytes), kPresenceTextLimit + 1);
    std::string result(static_cast<std::size_t>(length), '\0');
    if (length > 0) {
        env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte*>(result.data()));
    }
    if (env->ExceptionCheck()) return std::nullopt;

    if (length > kPresenceTextLimit) {
        std::size_t end = kPresenceTextLimit;
        while (end > 0 && (static_cast<unsigned char>(result[end]) & 0xC0) == 0x80) {
            --end;
        }
        result.resize(end);
    }

    return result;
}

} // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_overdrive_app_discord_NativeDiscordBridge_initialize(JNIEnv* env, jclass, jlong id) {
    if (id <= 0) {
        throwJava(env, "java/lang/IllegalArgumentException", "Invalid Discord Application ID");
        return;
    }
    if (client) {
        if (id != applicationId) {
            throwJava(env, "java/lang/IllegalStateException", "Discord Application ID is already set");
        }
        return;
    }

    client = std::make_unique<discordpp::Client>();
    client->SetApplicationId(static_cast<std::uint64_t>(id));
    applicationId = id;
}

extern "C" JNIEXPORT void JNICALL
Java_com_overdrive_app_discord_NativeDiscordBridge_runCallbacks(JNIEnv*, jclass) {
    if (client) discordpp::RunCallbacks();
}

extern "C" JNIEXPORT void JNICALL
Java_com_overdrive_app_discord_NativeDiscordBridge_update(
    JNIEnv* env,
    jclass,
    jstring details,
    jstring state,
    jlong startedAtEpochSeconds
) {
    if (!client) {
        throwJava(env, "java/lang/IllegalStateException", "Initialize Discord before updating presence");
        return;
    }
    if (details == nullptr || startedAtEpochSeconds <= 0) {
        throwJava(env, "java/lang/IllegalArgumentException", "Presence requires details and a start time");
        return;
    }

    auto detailsUtf8 = toUtf8(env, details);
    if (!detailsUtf8) return;
    if (detailsUtf8->empty()) {
        throwJava(env, "java/lang/IllegalArgumentException", "Presence details cannot be empty");
        return;
    }

    std::optional<std::string> stateUtf8;
    if (state != nullptr) {
        stateUtf8 = toUtf8(env, state);
        if (!stateUtf8) return;
        if (stateUtf8->empty()) stateUtf8.reset();
    }

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetName(kActivityName);
    activity.SetDetails(std::move(detailsUtf8));
    activity.SetState(std::move(stateUtf8));

    discordpp::ActivityAssets assets;
    assets.SetLargeImage(kActivityIcon);
    assets.SetLargeText(kActivityName);
    activity.SetAssets(std::move(assets));

    discordpp::ActivityTimestamps timestamps;
    timestamps.SetStart(static_cast<std::uint64_t>(startedAtEpochSeconds) * 1'000);
    activity.SetTimestamps(std::move(timestamps));

    const auto generation = ++updateGeneration;
    updateResult = kNoResult;
    client->UpdateRichPresence(std::move(activity), [generation](const discordpp::ClientResult& result) {
        // A delayed result from before Stop cannot change the new session's status.
        if (generation != updateGeneration) return;

        updateResult = result.Successful() ? kUpdateAccepted : kUpdateRejected;
        if (updateResult == kUpdateRejected) {
            __android_log_print(ANDROID_LOG_WARN, kLogTag, "Discord rejected presence update (%d)", result.ErrorCode());
        }
    });
}

extern "C" JNIEXPORT jint JNICALL
Java_com_overdrive_app_discord_NativeDiscordBridge_takeUpdateResult(JNIEnv*, jclass) {
    return std::exchange(updateResult, kNoResult);
}

extern "C" JNIEXPORT void JNICALL
Java_com_overdrive_app_discord_NativeDiscordBridge_clear(JNIEnv*, jclass) {
    ++updateGeneration;
    updateResult = kNoResult;
    if (client) client->ClearRichPresence();
}
