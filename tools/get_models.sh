#!/bin/bash
# The two recognition models are not in git: downloads them and checks that they are the tested ones.
set -e; cd "$(dirname "$0")/../app/src/main/assets"; B=https://storage.googleapis.com/mediapipe-models
curl -fL -o hand.task $B/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task
curl -fL -o pose.task $B/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task
sha256sum -c <<'S'
fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1  hand.task
59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a  pose.task
S
