#!/bin/sh
# Makes the narrator's lines that have no number in them: src/main/resources/story/voice.bin and voice.txt.
# Run it after scripts/speak.py. It needs ffmpeg.
cd "$(dirname "$0")/.." && exec ./mvnw -q test -Dtest=VoiceTest -Dvoice=make
