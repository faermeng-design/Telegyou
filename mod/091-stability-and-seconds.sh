#!/bin/bash
# Telegyou: стабильность голосовых (не ставить на паузу от мелких уведомлений).
set -e
python3 - <<'PY'
B = "TMessagesProj/src/main/java/org/telegram/"

# 1) MediaController: не ставить голосовое/кружок на паузу при AUDIOFOCUS_LOSS_TRANSIENT, если нет звонка
mc_path = B + "messenger/MediaController.java"
mc = open(mc_path, encoding="utf-8", errors="surrogateescape").read()
old_focus = """            } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                audioFocus = AUDIO_NO_FOCUS_NO_DUCK;
                if (isPlayingMessage(getPlayingMessageObject()) && !isMessagePaused()) {
                    pauseMessage(playingMessageObject);
                    resumeAudioOnFocusGain = true;
                }
            }"""
new_focus = """            } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                if (!callInProgress && isPlayingMessage(getPlayingMessageObject()) && (playingMessageObject.isVoice() || playingMessageObject.isRoundVideo())) {
                    audioFocus = AUDIO_NO_FOCUS_CAN_DUCK;
                } else {
                    audioFocus = AUDIO_NO_FOCUS_NO_DUCK;
                    if (isPlayingMessage(getPlayingMessageObject()) && !isMessagePaused()) {
                        pauseMessage(playingMessageObject);
                        resumeAudioOnFocusGain = true;
                    }
                }
            }"""
if "AUDIO_NO_FOCUS_CAN_DUCK;\n                } else {" not in mc:
    if mc.count(old_focus) == 1:
        mc = mc.replace(old_focus, new_focus, 1)
        open(mc_path, "w", encoding="utf-8", errors="surrogateescape").write(mc)
        print("voice: защита от случайных пауз голосовых подключена")
    else:
        print("WARNING voice: AUDIOFOCUS_LOSS_TRANSIENT не найден")
PY
