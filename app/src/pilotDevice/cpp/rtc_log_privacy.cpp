#include <android/log.h>
#include <jni.h>
#include <string_view>

namespace {
// The pinned Android WebRTC build emits native "(line ...)" messages tagged
// by source file even with LS_NONE. Those messages can include ICE credentials.
// Core-Telecom also logs call and route identifiers from its session classes.
// Preserve other Android logging and the severity of call warnings and errors.
void pilotLogger(const __android_log_message* entry) {
    const std::string_view tag(entry->tag ? entry->tag : "");
    const std::string_view body(entry->message ? entry->message : "");
    const bool rtc = tag.size() > 3 && tag.substr(tag.size() - 3) == ".cc" &&
                     body.substr(0, 6) == "(line ";
    const bool telecom = tag == "CallSession" || tag == "ClientTransactionalServiceWrapper" ||
                         tag == "CallEndpointUuidTracker" || tag == "JetpackConnectionService" ||
                         tag == "TelecomFramework" || tag == "CallSessionLegacy" || tag == "CallSessionTransactional";
    if (!rtc && !telecom) {
        __android_log_logd_logger(entry);
    } else if (entry->priority >= ANDROID_LOG_WARN) {
        auto safe = *entry;
        safe.message = "Private call diagnostic redacted";
        __android_log_logd_logger(&safe);
    }
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_scamcallmonitor_pilot_PeerService_protectDiagnostics(JNIEnv*, jobject) {
    __android_log_set_logger(pilotLogger);
}
