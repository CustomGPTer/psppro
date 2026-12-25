// PSPPro bridge: native calls used by the PSPPro front end (uk.jj.psppro.engine.EngineBridge).

#include <jni.h>
#include <mutex>
#include <string>
#include <memory>
#include <android/log.h>

#include "Common/File/Path.h"
#include "Common/File/AndroidStorage.h"
#include "Common/Log/LogManager.h"
#include "Common/Thread/ThreadManager.h"
#include "Common/TimeUtil.h"
#include "Core/Loaders.h"
#include "Core/ELF/ParamSFO.h"
#include "UI/GameInfoCache.h"

std::string GetJavaString(JNIEnv *env, jstring jstr);
int PSPPro_BlockedNetworkAttempts();

static std::mutex g_queryLock;
static jobject g_queryActivity = nullptr;
static GameInfoCache *g_queryCache = nullptr;

static jbyteArray ToBytes(JNIEnv *env, const std::string &data) {
	if (data.empty()) return nullptr;
	jbyteArray arr = env->NewByteArray((jsize)data.size());
	env->SetByteArrayRegion(arr, 0, (jsize)data.size(), (const jbyte *)data.data());
	return arr;
}

static jobject BoxInt(JNIEnv *env, int v) {
	jclass c = env->FindClass("java/lang/Integer");
	jmethodID m = env->GetStaticMethodID(c, "valueOf", "(I)Ljava/lang/Integer;");
	return env->CallStaticObjectMethod(c, m, v);
}

static jobject BoxLong(JNIEnv *env, jlong v) {
	jclass c = env->FindClass("java/lang/Long");
	jmethodID m = env->GetStaticMethodID(c, "valueOf", "(J)Ljava/lang/Long;");
	return env->CallStaticObjectMethod(c, m, v);
}

// Reads a game's own details (title, disc ID, region, icon, background art, preview tune) straight
// from the game file. Nothing leaves the phone. Returns Object[8]:
// [0] title String, [1] disc ID String, [2] region Integer, [3] file type Integer,
// [4] icon PNG byte[], [5] background PNG byte[], [6] preview tune AT3 byte[], [7] size on disk Long
extern "C" JNIEXPORT jobjectArray JNICALL
Java_uk_jj_psppro_engine_EngineBridge_queryGame(JNIEnv *env, jclass, jobject activity, jstring jpath, jboolean wantSound) {
	std::lock_guard<std::mutex> guard(g_queryLock);
	if (!g_threadManager.IsInitialized()) {
		g_threadManager.Init(2, 1);
		g_logManager.SetOutputsEnabled((LogOutput)0);
	}
	if (!g_queryActivity) {
		g_queryActivity = env->NewGlobalRef(activity);
		Android_StorageSetActivity(g_queryActivity);
		Android_RegisterStorageCallbacks(env, g_queryActivity);
	}
	if (!g_queryCache) g_queryCache = new GameInfoCache();

	Path path(GetJavaString(env, jpath));
	GameInfoFlags flags = GameInfoFlags::PARAM_SFO | GameInfoFlags::ICON | GameInfoFlags::PIC1 | GameInfoFlags::SIZE;
	if (wantSound) flags |= GameInfoFlags::SND;

	std::string title, id;
	int region = (int)GameRegion::UNKNOWN;
	int fileType = (int)IdentifiedFileType::ERROR_IDENTIFYING;
	std::string icon, pic1, snd;
	jlong size = 0;

	std::shared_ptr<GameInfo> info = g_queryCache->GetInfo(nullptr, path, flags);
	if (info) {
		int attempts = 1000;  // up to 10 seconds for slow cards / big CHD files
		while (!info->Ready(flags) && attempts-- > 0) sleep_ms(10, "psppro-query");
		{
			std::lock_guard<std::mutex> g(info->lock);
			fileType = (int)info->fileType;
			id = info->id;
			region = (int)info->region;
			icon = info->icon.data;
			pic1 = info->pic1.data;
			if (wantSound) snd = info->sndFileData;
			size = (jlong)info->gameSizeOnDisk;
		}
		title = info->GetTitle();
	}
	// Do not keep everything in memory: the front end keeps its own cache on disk.
	g_queryCache->Clear();

	jobjectArray result = env->NewObjectArray(8, env->FindClass("java/lang/Object"), nullptr);
	env->SetObjectArrayElement(result, 0, env->NewStringUTF(title.c_str()));
	env->SetObjectArrayElement(result, 1, env->NewStringUTF(id.c_str()));
	env->SetObjectArrayElement(result, 2, BoxInt(env, region));
	env->SetObjectArrayElement(result, 3, BoxInt(env, fileType));
	env->SetObjectArrayElement(result, 4, ToBytes(env, icon));
	env->SetObjectArrayElement(result, 5, ToBytes(env, pic1));
	env->SetObjectArrayElement(result, 6, ToBytes(env, snd));
	env->SetObjectArrayElement(result, 7, BoxLong(env, size));
	return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_blockedNetworkAttempts(JNIEnv *, jclass) {
	return PSPPro_BlockedNetworkAttempts();
}

// ---------------------------------------------------------------------------------------------
// Game screen: controls, pause and state. Called from the PSPPro controller overlay.

#include "Core/Core.h"
#include "Core/System.h"
#include "Core/HLE/sceCtrl.h"

static std::mutex g_bootErrorLock;
static std::string g_bootError;

void PSPPro_SetBootError(const std::string &error) {
	std::lock_guard<std::mutex> g(g_bootErrorLock);
	g_bootError = error;
}

// Press (down) and release (up) PSP buttons, as bit masks (CTRL_CROSS etc.).
extern "C" JNIEXPORT void JNICALL
Java_uk_jj_psppro_engine_EngineBridge_setButtons(JNIEnv *, jclass, jint down, jint up) {
	__CtrlUpdateButtons((u32)down, (u32)up);
}

// Left analogue stick, -1..1 on each axis, y up is positive.
extern "C" JNIEXPORT void JNICALL
Java_uk_jj_psppro_engine_EngineBridge_setAnalog(JNIEnv *, jclass, jfloat x, jfloat y) {
	__CtrlSetAnalogXY(CTRL_STICK_LEFT, x, y);
}

extern "C" JNIEXPORT void JNICALL
Java_uk_jj_psppro_engine_EngineBridge_pauseGame(JNIEnv *, jclass) {
	if (PSP_IsInited() && coreState == CORE_RUNNING_CPU) Core_Break(BreakReason::UIPause);
}

extern "C" JNIEXPORT void JNICALL
Java_uk_jj_psppro_engine_EngineBridge_resumeGame(JNIEnv *, jclass) {
	if (PSP_IsInited() && coreState == CORE_STEPPING_CPU && Core_BreakReason() == BreakReason::UIPause) Core_Resume();
}

// 0 = starting, 1 = running, 2 = paused, 3 = failed to start, 4 = off
extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_gameState(JNIEnv *, jclass) {
	switch (PSP_GetBootState()) {
	case BootState::Booting: return 0;
	case BootState::Failed: return 3;
	case BootState::Off: {
		std::lock_guard<std::mutex> g(g_bootErrorLock);
		return g_bootError.empty() ? 0 : 3;
	}
	case BootState::Complete:
		return coreState == CORE_STEPPING_CPU ? 2 : 1;
	}
	return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_uk_jj_psppro_engine_EngineBridge_bootError(JNIEnv *env, jclass) {
	std::lock_guard<std::mutex> g(g_bootErrorLock);
	return env->NewStringUTF(g_bootError.c_str());
}

// ---------------------------------------------------------------------------------------------
// Stage 3: save states, speed, rewind, graphics, cheats, preview tune.

#include <atomic>
#include <vector>
#include "Core/SaveState.h"
#include "Core/Config.h"
#include "Core/CoreParameter.h"
#include "Common/System/System.h"

bool PSPPro_DecodeAt3(const std::string &data, std::vector<int16_t> *out, int *sampleRate);

static std::atomic<int> g_opSeq{0};
static std::atomic<int> g_opDoneSeq{0};
static std::atomic<int> g_opOk{0};

static int StartOp() { return ++g_opSeq; }
static SaveState::Callback OpCallback(int seq) {
	return [seq](SaveState::Status status, std::string_view) {
		g_opOk = status == SaveState::Status::FAILURE ? 0 : 1;
		g_opDoneSeq = seq;
	};
}

extern "C" JNIEXPORT jstring JNICALL
Java_uk_jj_psppro_engine_EngineBridge_statePrefix(JNIEnv *env, jclass) {
	if (!PSP_IsInited()) return env->NewStringUTF("");
	return env->NewStringUTF(SaveState::GetGamePrefix(g_paramSFO).c_str());
}

// Returns an operation number; poll opResult() with it. -1 if the game isn't ready.
extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_saveSlot(JNIEnv *, jclass, jint slot) {
	if (!PSP_IsInited()) return -1;
	int seq = StartOp();
	SaveState::SaveSlot(SaveState::GetGamePrefix(g_paramSFO), slot, OpCallback(seq));
	return seq;
}

extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_loadSlot(JNIEnv *, jclass, jint slot) {
	if (!PSP_IsInited()) return -1;
	int seq = StartOp();
	SaveState::LoadSlot(SaveState::GetGamePrefix(g_paramSFO), slot, OpCallback(seq));
	return seq;
}

extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_undoLoad(JNIEnv *, jclass) {
	if (!PSP_IsInited()) return -1;
	std::string prefix = SaveState::GetGamePrefix(g_paramSFO);
	if (!SaveState::HasUndoLoad(prefix)) return -1;
	int seq = StartOp();
	if (!SaveState::UndoLoad(prefix, OpCallback(seq))) return -1;
	return seq;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_uk_jj_psppro_engine_EngineBridge_hasUndoLoad(JNIEnv *, jclass) {
	if (!PSP_IsInited()) return false;
	return SaveState::HasUndoLoad(SaveState::GetGamePrefix(g_paramSFO));
}

// 0 = still working, 1 = done OK, 2 = failed.
extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_opResult(JNIEnv *, jclass, jint seq) {
	if (g_opDoneSeq.load() != seq) return 0;
	return g_opOk.load() ? 1 : 2;
}

extern "C" JNIEXPORT void JNICALL
Java_uk_jj_psppro_engine_EngineBridge_setFastForward(JNIEnv *, jclass, jboolean on) {
	PSP_CoreParameter().fastForward = on;
}

extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_rewind(JNIEnv *, jclass) {
	if (!PSP_IsInited() || !SaveState::CanRewind()) return -1;
	int seq = StartOp();
	SaveState::Rewind(OpCallback(seq));
	return seq;
}

// Live graphics change from the in-game menu.
extern "C" JNIEXPORT void JNICALL
Java_uk_jj_psppro_engine_EngineBridge_applyGraphics(JNIEnv *env, jclass, jint resolution, jint texScale, jint aniso, jint frameSkip, jboolean autoSkip, jstring jshader, jboolean showFps) {
	bool resChanged = g_Config.iInternalResolution != resolution;
	g_Config.iInternalResolution = resolution;
	g_Config.iTexScalingLevel = texScale;
	g_Config.iAnisotropyLevel = aniso;
	g_Config.iFrameSkip = frameSkip;
	g_Config.bAutoFrameSkip = autoSkip;
	g_Config.iShowStatusFlags = showFps ? (int)ShowStatusFlags::FPS_COUNTER : 0;
	std::string shader = GetJavaString(env, jshader);
	g_Config.vPostShaderNames.clear();
	if (!shader.empty()) g_Config.vPostShaderNames.push_back(shader);
	System_PostUIMessage(UIMessage::POSTSHADER_UPDATED);
	System_PostUIMessage(UIMessage::GPU_CONFIG_CHANGED);
	if (resChanged) System_PostUIMessage(UIMessage::GPU_RENDER_RESIZED);
}

extern "C" JNIEXPORT void JNICALL
Java_uk_jj_psppro_engine_EngineBridge_setCheats(JNIEnv *, jclass, jboolean on) {
	g_Config.bEnableCheats = on;
	g_Config.bReloadCheats = true;
}

// Library: decode a preview tune to 16-bit stereo. Returns [sampleRate, samples...] packed as short[] (rate / 10).
extern "C" JNIEXPORT jshortArray JNICALL
Java_uk_jj_psppro_engine_EngineBridge_decodeTune(JNIEnv *env, jclass, jbyteArray jdata) {
	jsize n = env->GetArrayLength(jdata);
	std::string data((size_t)n, '\0');
	env->GetByteArrayRegion(jdata, 0, n, (jbyte *)&data[0]);
	std::vector<int16_t> pcm;
	int rate = 44100;
	if (!PSPPro_DecodeAt3(data, &pcm, &rate)) return nullptr;
	jshortArray out = env->NewShortArray((jsize)pcm.size() + 1);
	jshort header = (jshort)(rate / 10);
	env->SetShortArrayRegion(out, 0, 1, &header);
	env->SetShortArrayRegion(out, 1, (jsize)pcm.size(), pcm.data());
	return out;
}

// ---- Two-phone play ---------------------------------------------------------------------------
#include "Core/HLE/sceNet.h"
#include "Core/HLE/proAdhocServer.h"

// True while the game is linked to the other phone (save states and speed changes are held
// back then, so both phones stay in step).
extern "C" JNIEXPORT jboolean JNICALL
Java_uk_jj_psppro_engine_EngineBridge_linkActive(JNIEnv *, jclass) {
	if (!PSP_IsInited()) return false;
	return IsNetworkConnected();
}

// How many phones are connected to this phone's built-in game server (host only).
extern "C" JNIEXPORT jint JNICALL
Java_uk_jj_psppro_engine_EngineBridge_hostPlayers(JNIEnv *, jclass) {
	if (!PSP_IsInited() || !g_Config.bEnableAdhocServer) return 0;
	return (jint)_db_user_count;
}
