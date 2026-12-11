#!/bin/bash
# Telegyou: стабильность голосовых (не ставить на паузу от мелких уведомлений) + секунды везде.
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

# 2) ChatMessageCell: отображение секунд во времени сообщения при включённой настройке «Секунды везде»
cell_path = B + "ui/Cells/ChatMessageCell.java"
cs = open(cell_path, encoding="utf-8").read()
old_time = "        String baseTime = LocaleController.getInstance().getFormatterDay().format((long) (message.messageOwner.date) * 1000);"
new_time = "        String baseTime = org.telegram.messenger.TelegyouTheme.showSeconds() ? new java.text.SimpleDateFormat(\"HH:mm:ss\", java.util.Locale.getDefault()).format(new java.util.Date((long) (message.messageOwner.date) * 1000L)) : LocaleController.getInstance().getFormatterDay().format((long) (message.messageOwner.date) * 1000);"
if "TelegyouTheme.showSeconds()" not in cs:
    if cs.count(old_time) == 1:
        cs = cs.replace(old_time, new_time, 1)
        open(cell_path, "w", encoding="utf-8").write(cs)
        print("seconds: секунды в сообщениях подключены")
    else:
        print("WARNING seconds: baseTime в ChatMessageCell не найден")
PY
