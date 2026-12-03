#!/bin/bash
set -euo pipefail
# Exécuter depuis la racine du projet (contient train_server.py et venv/).
# Le service systemd doit définir WorkingDirectory sur ce dossier.

export DEBIAN_FRONTEND=noninteractive
export PIP_DISABLE_PIP_VERSION_CHECK=1
export PIP_NO_CACHE_DIR=1
export TF_CPP_MIN_LOG_LEVEL=2
export TF_NUM_INTRAOP_THREADS=1
export TF_NUM_INTEROP_THREADS=1
export OMP_NUM_THREADS=1
export OPENBLAS_NUM_THREADS=1
export MKL_NUM_THREADS=1

echo "[setup] swap $(date -Is)"
if ! swapon --show | grep -q '/swapfile'; then
  if [ ! -f /swapfile ]; then
    fallocate -l 4G /swapfile || dd if=/dev/zero of=/swapfile bs=1M count=4096 status=none
    chmod 600 /swapfile
    mkswap /swapfile
  fi
  swapon /swapfile
  grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
free -h
df -h /

echo "[setup] apt $(date -Is)"
apt-get update -qq
apt-get install -y -qq python3-venv python3-pip libportaudio2 libsndfile1 libgl1 libglib2.0-0 libegl1 libgles2

echo "[setup] venv $(date -Is)"
if [ ! -d venv ]; then
  python3 -m venv venv
fi
./venv/bin/python -m pip install -q --upgrade pip setuptools wheel

echo "[setup] python packages $(date -Is)"
./venv/bin/python -m pip install -q \
  numpy==2.2.6 \
  scipy==1.16.3 \
  scikit-learn==1.7.2 \
  matplotlib==3.10.9 \
  soundfile==0.14.0 \
  tqdm==4.70.1 \
  flatbuffers==25.12.19 \
  protobuf==6.31.1
./venv/bin/python -m pip install -q tensorflow-cpu==2.21.0
./venv/bin/python -m pip install -q --no-deps tf-keras==2.21.0
./venv/bin/python -m pip install -q mediapipe==1.2.3

echo "[setup] verify $(date -Is)"
./venv/bin/python - <<'PY'
import tensorflow as tf
import tf_keras
import mediapipe as mp
import numpy
import scipy
import sklearn
import matplotlib
print("TensorFlow", tf.__version__)
print("tf-keras", tf_keras.__version__)
print("mediapipe", mp.__version__)
print("numpy", numpy.__version__)
print("scipy", scipy.__version__)
print("sklearn", sklearn.__version__)
print("matplotlib", matplotlib.__version__)
print("GPU", tf.config.list_physical_devices("GPU"))
PY

echo "[train] start $(date -Is)"
exec ./venv/bin/python train_server.py
