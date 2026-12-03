# ============================================================
# CELLULE 1 — Environnement, versions épinglées, GPU/CPU
# ============================================================
import sys, os, subprocess, platform, json, math, random, time, csv, zipfile, shutil, urllib.request, hashlib
from pathlib import Path
from importlib.metadata import version, PackageNotFoundError

MIN_PY = (3, 11)
MAX_PY = (3, 14)
assert MIN_PY <= sys.version_info[:2] < MAX_PY, (
    f"Python {sys.version_info.major}.{sys.version_info.minor} détecté. "
    "Ce notebook cible Python 3.11 à 3.13 (Colab 2026 : 3.12)."
)

PINS = {
    "numpy": "2.2.6",
    "scipy": "1.16.3",
    "scikit-learn": "1.7.2",
    "matplotlib": "3.10.9",
    "soundfile": "0.14.0",
    "tqdm": "4.70.1",
    "flatbuffers": "25.12.19",
    "protobuf": "6.31.1",
    "tensorflow-cpu": "2.21.0",
    "tf-keras": "2.21.0",
    "mediapipe": "1.2.3",
}


def _installed(pkg):
    try:
        return version(pkg)
    except PackageNotFoundError:
        return None


missing = [f"{p}=={v}" for p, v in PINS.items() if _installed(p) != v]
if missing:
    print("Installation des versions épinglées :", missing)
    subprocess.check_call(
        [sys.executable, "-m", "pip", "install", "-q", "--upgrade", "pip", "setuptools", "wheel"]
    )
    subprocess.check_call([sys.executable, "-m", "pip", "install", "-q", *missing])
else:
    print("Toutes les versions épinglées sont déjà installées.")

# PortAudio / OpenGL sont nécessaires à l'import de MediaPipe sur Linux.
if shutil.which("apt-get"):
    subprocess.run(
        ["apt-get", "install", "-y", "-qq", "libportaudio2", "libsndfile1", "libgl1", "libglib2.0-0"],
        check=False,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )

os.environ.setdefault("TF_CPP_MIN_LOG_LEVEL", "2")
os.environ.setdefault("MPLCONFIGDIR", "/tmp/matplotlib")

import numpy as np
import scipy
import scipy.signal
import scipy.optimize
import sklearn
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import soundfile as sf
from tqdm.auto import tqdm

try:
    import tensorflow as tf
except Exception as exc:
    raise RuntimeError(
        "TensorFlow n'a pas pu être importé. Si pip vient d'installer ou de mettre à jour "
        "TensorFlow, redémarrez l'exécution Colab (Exécution > Redémarrer) puis relancez "
        "la cellule 1."
    ) from exc

import tf_keras

try:
    import mediapipe as mp
except Exception:
    if shutil.which("apt-get"):
        subprocess.run(["apt-get", "update", "-qq"], check=False)
        subprocess.run(
            ["apt-get", "install", "-y", "-qq", "libportaudio2", "libsndfile1", "libgl1", "libglib2.0-0"],
            check=False,
        )
    import mediapipe as mp

gpus = tf.config.list_physical_devices("GPU")
for gpu in gpus:
    try:
        tf.config.experimental.set_memory_growth(gpu, True)
    except Exception:
        pass

print("=" * 62)
print(f"Python        : {platform.python_version()}")
print(f"Plateforme    : {platform.platform()}")
print(f"TensorFlow    : {tf.__version__}")
print(f"tf-keras      : {tf_keras.__version__}")
print(f"Keras (tf)    : {tf.keras.__version__}")
print(f"MediaPipe     : {mp.__version__}")
print(f"NumPy         : {np.__version__}")
print(f"SciPy         : {scipy.__version__}")
print(f"scikit-learn  : {sklearn.__version__}")
print(f"matplotlib    : {matplotlib.__version__}")
print(f"GPU           : {[g.name for g in gpus] if gpus else 'aucun (CPU)'}")
print("=" * 62)

assert tf.__version__.startswith("2.21."), (
    "TensorFlow 2.21.0 est requis. Si pip vient d'installer une autre version, "
    "redémarrez l'exécution Colab puis relancez la cellule 1."
)
assert tf_keras.__version__.startswith("2.21."), (
    "tf-keras 2.21.0 est requis. Redémarrez l'exécution Colab si pip vient de l'installer."
)
assert mp.__version__ == "1.2.3", "MediaPipe 1.2.3 est requis."



# ============================================================
# CELLULE 2 — Configuration, chemins, graines
# ============================================================
import importlib.util
IN_COLAB = importlib.util.find_spec("google.colab") is not None

ROOT = Path("/content/baby_cry") if IN_COLAB else Path.cwd() / "baby_cry_work"
DATA = ROOT / "data"
ART = ROOT / "artifacts"
CACHE = ROOT / "cache"
for _p in (ROOT, DATA, ART, CACHE):
    _p.mkdir(parents=True, exist_ok=True)

SAMPLE_RATE = 16000
WIN_SECONDS = 0.975
WIN_SAMPLES = int(round(SAMPLE_RATE * WIN_SECONDS))  # 15 600
HOP_SECONDS = 0.5
HOP_SAMPLES = int(round(SAMPLE_RATE * HOP_SECONDS))  # 8 000
MAX_WINDOWS_PER_RECORDING = 4
SEED = 1337

LABELS = ["hungry", "tired", "belly_pain", "burping", "discomfort", "no_cry"]
LABELS_FR = ["Faim", "Fatigue", "Douleur / ventre", "Rot", "Inconfort", "Pas de pleurs"]
LABEL_TO_INDEX = {name: i for i, name in enumerate(LABELS)}
NUM_CLASSES = len(LABELS)

# Indices AudioSet YAMNet : 19 Crying/sobbing, 20 Baby cry, 21 Whimper, 22 Wail.
CRY_INDICES = [19, 20, 21, 22]
BABY_CRY_INDEX = 20

# Négatifs ESC-50 : 10 clips par catégorie, catégorie crying_baby exclue.
ESC_NEGATIVES_PER_CLASS = 10
ESC_EXCLUDED_CATEGORIES = {"crying_baby"}

# Le corpus est trop petit pour un fine-tuning complet de YAMNet.
FINE_TUNE_YAMNET = False

random.seed(SEED)
np.random.seed(SEED)
tf.random.set_seed(SEED)


def json_safe(obj):
    """Convertit récursivement les types NumPy en types JSON natifs."""
    if isinstance(obj, dict):
        return {str(k): json_safe(v) for k, v in obj.items()}
    if isinstance(obj, (list, tuple)):
        return [json_safe(v) for v in obj]
    if isinstance(obj, np.generic):
        return obj.item()
    if isinstance(obj, np.ndarray):
        return obj.tolist()
    return obj

CONFIG = {
    "seed": SEED,
    "sample_rate": SAMPLE_RATE,
    "window_seconds": WIN_SECONDS,
    "window_samples": WIN_SAMPLES,
    "hop_seconds": HOP_SECONDS,
    "hop_samples": HOP_SAMPLES,
    "max_windows_per_recording": MAX_WINDOWS_PER_RECORDING,
    "labels": LABELS,
    "labels_fr": LABELS_FR,
    "cry_indices": CRY_INDICES,
    "baby_cry_index": BABY_CRY_INDEX,
    "esc_negatives_per_class": ESC_NEGATIVES_PER_CLASS,
    "esc_excluded_categories": sorted(ESC_EXCLUDED_CATEGORIES),
    "fine_tune_yamnet": FINE_TUNE_YAMNET,
    "peak_normalization": 0.95,
    "versions": {
        "python": platform.python_version(),
        "tensorflow": tf.__version__,
        "tf_keras": tf_keras.__version__,
        "mediapipe": mp.__version__,
        "numpy": np.__version__,
        "scipy": scipy.__version__,
        "scikit_learn": sklearn.__version__,
        "matplotlib": matplotlib.__version__,
    },
    "medical_disclaimer": (
        "Aide indicative, ne remplace pas un avis médical. Si le bébé semble souffrir, "
        "a de la fièvre ou pleure de façon inhabituelle, consultez un professionnel de santé."
    ),
}

with open(ART / "config.json", "w", encoding="utf-8") as f:
    json.dump(CONFIG, f, ensure_ascii=False, indent=2)

print(f"Racine de travail : {ROOT}")
print(json.dumps(CONFIG, ensure_ascii=False, indent=2))



# ============================================================
# CELLULE 3 — YAMNet officiel : code, poids, carte de classes
# ============================================================
YAMNET_SRC = ROOT / "yamnet_src"
YAMNET_SRC.mkdir(parents=True, exist_ok=True)

YAMNET_COMMIT = "c14bf9ad91962cf189f9f58db2132c06247fcd53"
YAMNET_FILES = {
    "yamnet.py": f"https://raw.githubusercontent.com/tensorflow/models/{YAMNET_COMMIT}/research/audioset/yamnet/yamnet.py",
    "features.py": f"https://raw.githubusercontent.com/tensorflow/models/{YAMNET_COMMIT}/research/audioset/yamnet/features.py",
    "params.py": f"https://raw.githubusercontent.com/tensorflow/models/{YAMNET_COMMIT}/research/audioset/yamnet/params.py",
    "yamnet_class_map.csv": f"https://raw.githubusercontent.com/tensorflow/models/{YAMNET_COMMIT}/research/audioset/yamnet/yamnet_class_map.csv",
}
YAMNET_H5 = YAMNET_SRC / "yamnet.h5"
YAMNET_TFLITE = YAMNET_SRC / "yamnet.tflite"
YAMNET_H5_SHA256 = "13c3308955bbfaef262f175ac9c40e47b134573a93984f009220dd7cc12a1744"
YAMNET_TFLITE_SHA256 = "e193da5676a2fdb7a3702c10fba62aa27d76f64e4534467443811c1a2ff1667d"


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download(url, dest, min_size=1, expected_sha256=None):
    dest = Path(dest)
    if dest.exists() and dest.stat().st_size >= min_size:
        print(f"Déjà présent : {dest.name} ({dest.stat().st_size / 1e6:.2f} Mo)")
    else:
        print(f"Téléchargement : {url}")
        tmp = dest.with_suffix(dest.suffix + ".part")
        with urllib.request.urlopen(url, timeout=120) as response, open(tmp, "wb") as f:
            total = int(response.headers.get("Content-Length", 0))
            with tqdm(total=total, unit="B", unit_scale=True, desc=dest.name) as pbar:
                while True:
                    chunk = response.read(1024 * 256)
                    if not chunk:
                        break
                    f.write(chunk)
                    pbar.update(len(chunk))
        tmp.replace(dest)
        if dest.stat().st_size < min_size:
            raise RuntimeError(f"Téléchargement incomplet ou corrompu : {dest}")
        print(f"OK : {dest.name} ({dest.stat().st_size / 1e6:.2f} Mo)")
    if expected_sha256:
        actual = sha256_file(dest)
        print(f"SHA256 {dest.name} : {actual}")
        if actual.lower() != expected_sha256.lower():
            raise RuntimeError(
                f"SHA256 inattendu pour {dest.name} : {actual} au lieu de {expected_sha256}."
            )
    return dest


for _name, _url in YAMNET_FILES.items():
    download(_url, YAMNET_SRC / _name, min_size=1000)
download(
    "https://storage.googleapis.com/audioset/yamnet.h5",
    YAMNET_H5,
    min_size=15_000_000,
    expected_sha256=YAMNET_H5_SHA256,
)
download(
    "https://storage.googleapis.com/audioset/yamnet.tflite",
    YAMNET_TFLITE,
    min_size=15_000_000,
    expected_sha256=YAMNET_TFLITE_SHA256,
)

sys.path.insert(0, str(YAMNET_SRC))
import importlib
import params as yamnet_params
import yamnet as yamnet_model

importlib.reload(yamnet_params)
importlib.reload(yamnet_model)

yamnet_params_obj = yamnet_params.Params(tflite_compatible=True)
yamnet = yamnet_model.yamnet_frames_model(yamnet_params_obj)
yamnet.load_weights(str(YAMNET_H5))
yamnet.trainable = False
print(f"YAMNet chargé : {yamnet.count_params():,} paramètres.")

with open(YAMNET_SRC / "yamnet_class_map.csv", encoding="utf-8") as f:
    _reader = csv.DictReader(f)
    class_names = [row["display_name"] for row in _reader]

assert len(class_names) == 521, f"Carte de classes inattendue : {len(class_names)} classes."
assert class_names[BABY_CRY_INDEX] == "Baby cry, infant cry", (
    f"Index Baby cry inattendu : {BABY_CRY_INDEX} -> {class_names[BABY_CRY_INDEX]}"
)
print("Indices YAMNet utilisés :")
for _idx in CRY_INDICES:
    print(f"  {_idx:3d} : {class_names[_idx]}")


def yamnet_top(wave, k=5):
    scores, _embeddings, _spectrogram = yamnet(tf.constant(wave, dtype=tf.float32), training=False)
    mean_scores = tf.reduce_mean(scores, axis=0).numpy()
    top = np.argsort(mean_scores)[-k:][::-1]
    return [(class_names[i], float(mean_scores[i])) for i in top]


_rng_yamnet = np.random.default_rng(SEED)
_check_waves = {
    "silence": np.zeros(WIN_SAMPLES, dtype=np.float32),
    "bruit blanc": _rng_yamnet.uniform(-1, 1, WIN_SAMPLES).astype(np.float32),
    "sinus 440 Hz": np.sin(2 * np.pi * 440 * np.arange(WIN_SAMPLES) / SAMPLE_RATE).astype(np.float32),
}
for _name, _wave in _check_waves.items():
    print(f"Contrôle YAMNet — {_name} : {yamnet_top(_wave, k=3)}")

# Contrôle de cohérence avec le TFLite YAMNet officiel.
_interp = tf.lite.Interpreter(model_path=str(YAMNET_TFLITE))
_interp.allocate_tensors()
_inp = _interp.get_input_details()[0]
_outs = _interp.get_output_details()
print(f"YAMNet TFLite — entrée : {_inp['shape']} {_inp['dtype']}")
print(f"YAMNet TFLite — sorties : {[(o['name'], o['shape']) for o in _outs]}")

_wave = _check_waves["sinus 440 Hz"]
_target_shape = [1, WIN_SAMPLES] if len(_inp["shape"]) == 2 else [WIN_SAMPLES]
_interp.resize_tensor_input(_inp["index"], _target_shape, strict=False)
_interp.allocate_tensors()
_interp.set_tensor(_inp["index"], _wave.reshape(_target_shape).astype(np.float32))
_interp.invoke()
_scores_tflite = _interp.get_tensor(_outs[0]["index"]).reshape(-1)
_tf_scores = yamnet(tf.constant(_wave, dtype=tf.float32), training=False)[0].numpy().reshape(-1)
_cosine = float(
    np.dot(_tf_scores, _scores_tflite)
    / (np.linalg.norm(_tf_scores) * np.linalg.norm(_scores_tflite) + 1e-12)
)
_top5_tflite = np.argsort(_scores_tflite)[-5:][::-1]
_top5_tf = np.argsort(_tf_scores)[-5:][::-1]
print(f"Similarité cosinus scores TF vs TFLite officiel : {_cosine:.6f}")
print("Top-5 TFLite :", [(class_names[i], float(_scores_tflite[i])) for i in _top5_tflite])
print("Top-5 TF     :", [(class_names[i], float(_tf_scores[i])) for i in _top5_tf])
if _cosine < 0.95 or _top5_tflite[0] != _top5_tf[0]:
    print(
        "ATTENTION : les scores du modèle TF et du TFLite officiel diffèrent. "
        "Le notebook continue avec le modèle TF, mais vérifiez les poids YAMNet "
        "avant d'interpréter les métriques."
    )
print(
    "Note : le TFLite officiel exposé ici ne renvoie que les 521 scores AudioSet, "
    "pas les embeddings. Les embeddings sont calculés par le modèle TF reconstruit."
)



# ============================================================
# CELLULE 4 — Téléchargement de Donate-a-Cry et ESC-50
# ============================================================
DONATE_ZIP = DATA / "donateacry-corpus-master.zip"
ESC_ZIP = DATA / "ESC-50-master.zip"

download(
    "https://github.com/gveres/donateacry-corpus/archive/refs/heads/master.zip",
    DONATE_ZIP,
    min_size=1_000_000,
)
download(
    "https://github.com/karolpiczak/ESC-50/archive/refs/heads/master.zip",
    ESC_ZIP,
    min_size=100_000_000,
)


def unzip_once(zip_path, destination, marker_name=".extracted"):
    destination = Path(destination)
    marker = destination / marker_name
    if marker.exists():
        print(f"Déjà extrait : {destination}")
        return destination
    destination.mkdir(parents=True, exist_ok=True)
    print(f"Extraction de {zip_path.name} vers {destination} ...")
    with zipfile.ZipFile(zip_path) as zf:
        zf.extractall(destination)
    marker.write_text("ok", encoding="utf-8")
    print("Extraction terminée.")
    return destination


unzip_once(DONATE_ZIP, DATA, marker_name="donateacry.extracted")
unzip_once(ESC_ZIP, DATA, marker_name="esc50.extracted")

DONATE_ROOT = DATA / "donateacry-corpus-master" / "donateacry_corpus_cleaned_and_updated_data"
ESC_ROOT = DATA / "ESC-50-master"
ESC_CSV = ESC_ROOT / "meta" / "esc50.csv"
ESC_AUDIO = ESC_ROOT / "audio"

if not DONATE_ROOT.exists():
    raise FileNotFoundError(f"Dossier Donate-a-Cry introuvable : {DONATE_ROOT}")
if not ESC_CSV.exists() or not ESC_AUDIO.exists():
    raise FileNotFoundError(f"Structure ESC-50 invalide : {ESC_ROOT}")

_donate_wavs = sorted(DONATE_ROOT.glob("*/*.wav"))
_esc_wavs = sorted(ESC_AUDIO.glob("*.wav"))
print(f"Donate-a-Cry : {len(_donate_wavs)} fichiers WAV.")
print(f"ESC-50       : {len(_esc_wavs)} fichiers WAV.")
print(f"Espace disque utilisé sous {DATA} : {sum(p.stat().st_size for p in DATA.rglob('*') if p.is_file()) / 1e9:.2f} Go.")



# ============================================================
# CELLULE 5 — Audit du corpus, fenêtrage, manifeste
# ============================================================
ALL_WINDOWS = []
ALL_LABELS = []
ALL_GROUPS = []
ALL_SOURCES = []
ALL_PATHS = []
ALL_STARTS = []
ALL_WINDOW_INDEX = []
ALL_DURATIONS = []
FILE_RECORDS = []


def load_audio_16k(path):
    """Lit un WAV, convertit en mono et rééchantillonne à 16 kHz."""
    wav, sr = sf.read(str(path), dtype="float32", always_2d=False)
    if wav.ndim == 2:
        wav = wav.mean(axis=1)
    wav = np.asarray(wav, dtype=np.float32)
    sr = int(round(float(sr)))
    if sr != SAMPLE_RATE:
        gcd = math.gcd(sr, SAMPLE_RATE)
        up = SAMPLE_RATE // gcd
        down = sr // gcd
        wav = scipy.signal.resample_poly(wav, up, down).astype(np.float32)
    if wav.size == 0:
        raise ValueError("Fichier audio vide.")
    peak = float(np.max(np.abs(wav)))
    if peak > 1.0:
        wav = wav / peak
    return wav, sr


def normalize_window(wav, target_peak=0.95):
    wav = np.asarray(wav, dtype=np.float32)
    peak = float(np.max(np.abs(wav))) if wav.size else 0.0
    if peak > 1e-6:
        wav = (wav / peak) * target_peak
    return wav.astype(np.float32)


def make_windows(wav, max_windows, rng):
    """Découpe une forme d'onde en fenêtres de 0,975 s (hop 0,5 s), avec padding centré si nécessaire."""
    if len(wav) < WIN_SAMPLES:
        pad = WIN_SAMPLES - len(wav)
        left = pad // 2
        padded = np.pad(wav, (left, pad - left), mode="constant")
        return [(normalize_window(padded), 0, 0)]

    starts = list(range(0, len(wav) - WIN_SAMPLES + 1, HOP_SAMPLES))
    last = len(wav) - WIN_SAMPLES
    if last not in starts:
        starts.append(last)
    starts = sorted(set(starts))

    if len(starts) > max_windows:
        chosen = sorted(rng.choice(starts, size=max_windows, replace=False).tolist())
    else:
        chosen = starts

    windows = []
    for win_idx, start in enumerate(chosen):
        chunk = wav[start:start + WIN_SAMPLES]
        windows.append((normalize_window(chunk), int(start), int(win_idx)))
    return windows


def add_windows(path, label_name, source, group, wav, orig_sr, windows):
    label = LABEL_TO_INDEX[label_name]
    duration = len(wav) / SAMPLE_RATE
    FILE_RECORDS.append({
        "path": str(path),
        "group": group,
        "source": source,
        "label": label_name,
        "duration_s": round(duration, 3),
        "orig_sr": orig_sr,
        "n_windows": len(windows),
    })
    for wav_win, start, win_idx in windows:
        ALL_WINDOWS.append(wav_win)
        ALL_LABELS.append(label)
        ALL_GROUPS.append(group)
        ALL_SOURCES.append(source)
        ALL_PATHS.append(str(path))
        ALL_STARTS.append(start)
        ALL_WINDOW_INDEX.append(win_idx)
        ALL_DURATIONS.append(duration)


rng = np.random.default_rng(SEED)

print("Lecture de Donate-a-Cry ...")
for class_dir in sorted(DONATE_ROOT.iterdir()):
    if not class_dir.is_dir():
        continue
    label_name = class_dir.name
    if label_name not in LABEL_TO_INDEX or label_name == "no_cry":
        continue
    for path in sorted(class_dir.glob("*.wav")):
        try:
            wav, orig_sr = load_audio_16k(path)
            windows = make_windows(wav, MAX_WINDOWS_PER_RECORDING, rng)
            add_windows(path, label_name, "donateacry", path.stem, wav, orig_sr, windows)
        except Exception as exc:
            print(f"Fichier ignoré ({path.name}) : {exc}")

print("Lecture des négatifs ESC-50 ...")
with open(ESC_CSV, newline="", encoding="utf-8") as f:
    esc_rows = list(csv.DictReader(f))

esc_by_category = {}
esc_excluded = 0
for row in esc_rows:
    category = row["category"]
    if category in ESC_EXCLUDED_CATEGORIES:
        esc_excluded += 1
        continue
    esc_by_category.setdefault(category, []).append(row)

selected_esc = []
for category in sorted(esc_by_category):
    items = sorted(esc_by_category[category], key=lambda r: r["filename"])
    if len(items) > ESC_NEGATIVES_PER_CLASS:
        indices = rng.choice(len(items), size=ESC_NEGATIVES_PER_CLASS, replace=False)
        items = [items[i] for i in sorted(indices)]
    selected_esc.extend(items)

print(f"ESC-50 : {esc_excluded} clips de la catégorie 'crying_baby' exclus.")
print(f"ESC-50 : {len(selected_esc)} clips négatifs sélectionnés sur {len(esc_rows)}.")

for row in tqdm(selected_esc, desc="ESC-50 négatifs"):
    path = ESC_AUDIO / row["filename"]
    try:
        wav, orig_sr = load_audio_16k(path)
        windows = make_windows(wav, MAX_WINDOWS_PER_RECORDING, rng)
        add_windows(path, "no_cry", "esc50", f"esc50_{path.stem}", wav, orig_sr, windows)
    except Exception as exc:
        print(f"Fichier ESC-50 ignoré ({path.name}) : {exc}")

if not ALL_WINDOWS:
    raise RuntimeError("Aucune fenêtre audio collectée.")

print("\nRépartition des fichiers et fenêtres :")
for i, label in enumerate(LABELS):
    files = [r for r in FILE_RECORDS if r["label"] == label]
    wins = sum(1 for y in ALL_LABELS if y == i)
    print(f"  {label:12s} : {len(files):4d} fichiers, {wins:5d} fenêtres")

cry_counts = [sum(1 for y in ALL_LABELS if y == i) for i in range(5)]
ratio = max(cry_counts) / max(1, min(cry_counts))
print(f"Déséquilibre max/min sur les 5 causes : {ratio:.1f}x")

with open(ART / "file_records.csv", "w", newline="", encoding="utf-8") as f:
    writer = csv.DictWriter(f, fieldnames=list(FILE_RECORDS[0].keys()))
    writer.writeheader()
    writer.writerows(FILE_RECORDS)

with open(ART / "dataset_summary.csv", "w", newline="", encoding="utf-8") as f:
    writer = csv.writer(f)
    writer.writerow(["label", "files", "windows"])
    for i, label in enumerate(LABELS):
        files = sum(1 for r in FILE_RECORDS if r["label"] == label)
        wins = sum(1 for y in ALL_LABELS if y == i)
        writer.writerow([label, files, wins])

with open(ART / "windows_manifest.csv", "w", newline="", encoding="utf-8") as f:
    writer = csv.writer(f)
    writer.writerow(["path", "group", "source", "label", "start_sample", "window_index", "duration_s"])
    for i in range(len(ALL_WINDOWS)):
        writer.writerow([
            ALL_PATHS[i],
            ALL_GROUPS[i],
            ALL_SOURCES[i],
            LABELS[ALL_LABELS[i]],
            ALL_STARTS[i],
            ALL_WINDOW_INDEX[i],
            round(ALL_DURATIONS[i], 3),
        ])

print(f"Total : {len(ALL_WINDOWS)} fenêtres, environ {len(ALL_WINDOWS) * WIN_SAMPLES * 4 / 1e6:.0f} Mo en RAM.")
print(f"Manifeste : {ART / 'windows_manifest.csv'}")



# ============================================================
# CELLULE 6 — Split stratifié par groupe, sans fuite de fenêtres
# ============================================================
assert len(ALL_GROUPS) == len(ALL_LABELS) == len(ALL_WINDOWS), "Tableaux de fenêtres incohérents."

group_to_label = {}
for group, label in zip(ALL_GROUPS, ALL_LABELS):
    if group in group_to_label:
        assert group_to_label[group] == label, f"Groupe {group} avec deux labels différents."
    else:
        group_to_label[group] = label

split_of_group = {}
split_rng = np.random.default_rng(SEED + 1)
split_counts = {}

for label_idx, label_name in enumerate(LABELS):
    groups = sorted([g for g, y in group_to_label.items() if y == label_idx])
    split_rng.shuffle(groups)
    n = len(groups)
    if n >= 5:
        n_val = max(1, int(round(0.15 * n)))
        n_test = max(1, int(round(0.15 * n)))
    elif n >= 3:
        n_val, n_test = 1, 1
    elif n == 2:
        n_val, n_test = 0, 1
    else:
        n_val, n_test = 0, 0
    n_train = n - n_val - n_test
    if n_train < 1:
        n_val = max(0, n_val - 1)
        n_train = n - n_val - n_test

    test_groups = groups[:n_test]
    val_groups = groups[n_test:n_test + n_val]
    train_groups = groups[n_test + n_val:]

    for g in test_groups:
        split_of_group[g] = "test"
    for g in val_groups:
        split_of_group[g] = "val"
    for g in train_groups:
        split_of_group[g] = "train"

    split_counts[label_name] = {"train": len(train_groups), "val": len(val_groups), "test": len(test_groups)}
    print(f"{label_name:12s} : {len(train_groups):3d} train / {len(val_groups):3d} val / {len(test_groups):3d} test groupes")

# Vérification stricte : aucun groupe dans deux splits.
_seen = {}
for g, s in split_of_group.items():
    assert g not in _seen, f"Fuite de groupe : {g} dans {_seen[g]} et {s}."
    _seen[g] = s

train_idx = [i for i, g in enumerate(ALL_GROUPS) if split_of_group[g] == "train"]
val_idx = [i for i, g in enumerate(ALL_GROUPS) if split_of_group[g] == "val"]
test_idx = [i for i, g in enumerate(ALL_GROUPS) if split_of_group[g] == "test"]
assert train_idx and val_idx and test_idx, "Un split est vide."

print("\nFenêtres par split :")
for split_name, indices in [("train", train_idx), ("val", val_idx), ("test", test_idx)]:
    counts = np.bincount([ALL_LABELS[i] for i in indices], minlength=NUM_CLASSES)
    print(f"  {split_name:5s} : {len(indices):5d} fenêtres | " + ", ".join(f"{LABELS[j]}={counts[j]}" for j in range(NUM_CLASSES)))
    if np.any(counts == 0):
        print(f"    ATTENTION : classes absentes de {split_name} : {[LABELS[j] for j in range(NUM_CLASSES) if counts[j] == 0]}")

# Contrôle de fuite de contributeur (plus strict que la fuite de fenêtres).
contrib_splits = {}
for g, s in split_of_group.items():
    if g.startswith("esc50_"):
        continue
    contributor = g[:36]
    contrib_splits.setdefault(contributor, set()).add(s)
leaked_contributors = {c: s for c, s in contrib_splits.items() if len(s) > 1}
print(f"Contributeurs Donate-a-Cry présents dans plusieurs splits : {len(leaked_contributors)}")
if leaked_contributors:
    print("  Note : le split garantit l'absence de fuite de fenêtres, pas l'absence de fuite de locuteur.")
    print("  Pour un split locuteur strict, remplacer group par le contributeur dans la cellule 6.")

with open(ART / "splits.json", "w", encoding="utf-8") as f:
    json.dump({
        "seed": SEED + 1,
        "counts": split_counts,
        "group_to_split": split_of_group,
        "window_counts": {
            "train": len(train_idx),
            "val": len(val_idx),
            "test": len(test_idx),
        },
    }, f, ensure_ascii=False, indent=2)

with open(ART / "window_splits.csv", "w", newline="", encoding="utf-8") as f:
    writer = csv.writer(f)
    writer.writerow(["path", "group", "source", "label", "split", "start_sample", "window_index"])
    for i in range(len(ALL_WINDOWS)):
        writer.writerow([
            ALL_PATHS[i],
            ALL_GROUPS[i],
            ALL_SOURCES[i],
            LABELS[ALL_LABELS[i]],
            split_of_group[ALL_GROUPS[i]],
            ALL_STARTS[i],
            ALL_WINDOW_INDEX[i],
        ])

print(f"Splits sauvegardés : {ART / 'splits.json'}")



# ============================================================
# CELLULE 7 — Extraction des embeddings YAMNet (données propres)
# ============================================================
FEAT_DIM = 1024 + len(CRY_INDICES)


@tf.function(input_signature=[tf.TensorSpec([WIN_SAMPLES], tf.float32)])
def embed_one(wave):
    scores, embeddings, _spectrogram = yamnet(wave, training=False)
    emb_mean = tf.reduce_mean(embeddings, axis=0)
    cry_scores = tf.reduce_mean(tf.gather(scores, CRY_INDICES, axis=1), axis=0)
    return tf.concat([emb_mean, cry_scores], axis=0)


def extract_features(indices, desc):
    features = np.empty((len(indices), FEAT_DIM), dtype=np.float32)
    for row, idx in enumerate(tqdm(indices, desc=desc)):
        features[row] = embed_one(tf.constant(ALL_WINDOWS[idx], dtype=tf.float32)).numpy()
    return features


CACHE_CLEAN = CACHE / "features_clean.npz"
if CACHE_CLEAN.exists():
    with np.load(CACHE_CLEAN) as data:
        X_train = data["X_train"]
        y_train = data["y_train"]
        groups_train = data["groups_train"]
        X_val = data["X_val"]
        y_val = data["y_val"]
        groups_val = data["groups_val"]
        X_test = data["X_test"]
        y_test = data["y_test"]
        groups_test = data["groups_test"]
    if X_train.shape[1] != FEAT_DIM:
        raise RuntimeError(f"Cache incompatible : {X_train.shape[1]} features au lieu de {FEAT_DIM}.")
    print(f"Cache chargé : {CACHE_CLEAN}")
else:
    if "ALL_WINDOWS" not in globals():
        raise RuntimeError("Exécutez d'abord les cellules 5 et 6 (aucune fenêtre en mémoire).")
    y_train = np.array([ALL_LABELS[i] for i in train_idx], dtype=np.int64)
    y_val = np.array([ALL_LABELS[i] for i in val_idx], dtype=np.int64)
    y_test = np.array([ALL_LABELS[i] for i in test_idx], dtype=np.int64)
    groups_train = np.array([ALL_GROUPS[i] for i in train_idx])
    groups_val = np.array([ALL_GROUPS[i] for i in val_idx])
    groups_test = np.array([ALL_GROUPS[i] for i in test_idx])
    X_train = extract_features(train_idx, "YAMNet train")
    X_val = extract_features(val_idx, "YAMNet val")
    X_test = extract_features(test_idx, "YAMNet test")
    np.savez(
        CACHE_CLEAN,
        X_train=X_train, y_train=y_train, groups_train=groups_train,
        X_val=X_val, y_val=y_val, groups_val=groups_val,
        X_test=X_test, y_test=y_test, groups_test=groups_test,
    )
    print(f"Cache sauvegardé : {CACHE_CLEAN}")

for split_name, X, y in [("train", X_train, y_train), ("val", X_val, y_val), ("test", X_test, y_test)]:
    counts = np.bincount(y, minlength=NUM_CLASSES)
    print(f"{split_name:5s} : X={X.shape} | " + ", ".join(f"{LABELS[j]}={counts[j]}" for j in range(NUM_CLASSES)))

print("\nScore YAMNet 'Baby cry, infant cry' moyen par classe (train) :")
for label_idx, label_name in enumerate(LABELS):
    mask = y_train == label_idx
    if mask.any():
        print(f"  {label_name:12s} : {float(X_train[mask, 1024 + CRY_INDICES.index(BABY_CRY_INDEX)].mean()):.4f}")

feature_stats = {
    "shape_train": list(X_train.shape),
    "shape_val": list(X_val.shape),
    "shape_test": list(X_test.shape),
    "feature_dim": FEAT_DIM,
    "cry_indices": CRY_INDICES,
    "baby_cry_feature_position": 1024 + CRY_INDICES.index(BABY_CRY_INDEX),
}
with open(ART / "feature_stats.json", "w", encoding="utf-8") as f:
    json.dump(feature_stats, f, ensure_ascii=False, indent=2)



# ============================================================
# CELLULE 8 — Augmentation audio, train uniquement
# ============================================================
CACHE_AUG = CACHE / "features_augmented.npz"
aug_rng = np.random.default_rng(SEED + 3)


def rms(x):
    return float(np.sqrt(np.mean(np.asarray(x, dtype=np.float64) ** 2) + 1e-12))


def time_shift(wav, max_shift):
    shift = int(aug_rng.integers(-max_shift, max_shift + 1))
    if shift == 0:
        return wav
    out = np.zeros_like(wav)
    if shift > 0:
        out[shift:] = wav[:-shift]
    else:
        out[:shift] = wav[-shift:]
    return out


def pitch_shift_light(wav, semitones):
    factor = 2.0 ** (semitones / 12.0)
    new_len = max(1, int(round(len(wav) / factor)))
    resampled = scipy.signal.resample(wav, new_len).astype(np.float32)
    if len(resampled) >= len(wav):
        start = (len(resampled) - len(wav)) // 2
        return resampled[start:start + len(wav)]
    pad = len(wav) - len(resampled)
    left = pad // 2
    return np.pad(resampled, (left, pad - left), mode="constant")


def mix_noise(wav, noise, snr_db):
    signal_rms = rms(wav)
    noise_rms = rms(noise)
    target_noise_rms = signal_rms / (10.0 ** (snr_db / 20.0))
    noise = noise * (target_noise_rms / (noise_rms + 1e-12))
    out = wav + noise
    peak = float(np.max(np.abs(out))) if out.size else 0.0
    if peak > 0.99:
        out = out / peak * 0.99
    return out.astype(np.float32)


def augment_one(wav, noise_pool):
    out = np.asarray(wav, dtype=np.float32).copy()
    out *= 10.0 ** (aug_rng.uniform(-6.0, 6.0) / 20.0)
    out = time_shift(out, int(0.2 * SAMPLE_RATE))
    if aug_rng.random() < 0.5:
        out = pitch_shift_light(out, aug_rng.uniform(-2.0, 2.0))
    if noise_pool and aug_rng.random() < 0.5:
        noise = noise_pool[int(aug_rng.integers(len(noise_pool)))]
        out = mix_noise(out, noise, aug_rng.uniform(5.0, 15.0))
    return normalize_window(out)


def extract_features_from_waves(waves, desc):
    features = np.empty((len(waves), FEAT_DIM), dtype=np.float32)
    for row, wave in enumerate(tqdm(waves, desc=desc)):
        features[row] = embed_one(tf.constant(wave, dtype=tf.float32)).numpy()
    return features


if CACHE_AUG.exists():
    with np.load(CACHE_AUG) as data:
        X_train_aug = data["X_train_aug"]
        y_train_aug = data["y_train_aug"]
    print(f"Cache d'augmentation chargé : {CACHE_AUG}")
else:
    if "ALL_WINDOWS" not in globals():
        raise RuntimeError("Exécutez d'abord les cellules 5 à 7.")
    noise_pool = [ALL_WINDOWS[i] for i in train_idx if ALL_LABELS[i] == LABEL_TO_INDEX["no_cry"]]
    print(f"Réserve de bruit pour l'augmentation : {len(noise_pool)} fenêtres no_cry du train.")
    aug_waves = []
    for idx in tqdm(train_idx, desc="Augmentation audio train"):
        aug_waves.append(augment_one(ALL_WINDOWS[idx], noise_pool))
    X_train_aug = extract_features_from_waves(aug_waves, "YAMNet train augmenté")
    y_train_aug = y_train.copy()
    np.savez(CACHE_AUG, X_train_aug=X_train_aug, y_train_aug=y_train_aug)
    del aug_waves
    print(f"Cache d'augmentation sauvegardé : {CACHE_AUG}")

print(f"Train propre   : {X_train.shape}")
print(f"Train augmenté : {X_train_aug.shape}")
print("Distribution train après augmentation :")
counts_aug = np.bincount(y_train_aug, minlength=NUM_CLASSES)
for j, label_name in enumerate(LABELS):
    print(f"  {label_name:12s} : {counts_aug[j]}")



# ============================================================
# CELLULE 9 — Normalisation et poids de classes
# ============================================================
from sklearn.utils.class_weight import compute_class_weight

if "X_train" not in globals():
    with np.load(CACHE / "features_clean.npz") as data:
        X_train = data["X_train"]; y_train = data["y_train"]
        X_val = data["X_val"]; y_val = data["y_val"]
        X_test = data["X_test"]; y_test = data["y_test"]
if "X_train_aug" not in globals():
    with np.load(CACHE / "features_augmented.npz") as data:
        X_train_aug = data["X_train_aug"]; y_train_aug = data["y_train_aug"]

X_train_all = np.concatenate([X_train, X_train_aug], axis=0)
y_train_all = np.concatenate([y_train, y_train_aug], axis=0)

feat_mean = X_train_all.mean(axis=0).astype(np.float32)
feat_std = X_train_all.std(axis=0).astype(np.float32)
feat_std = np.where(feat_std < 1e-6, 1.0, feat_std).astype(np.float32)

X_train_norm = (X_train_all - feat_mean) / feat_std
X_val_norm = (X_val - feat_mean) / feat_std
X_test_norm = (X_test - feat_mean) / feat_std

classes = np.arange(NUM_CLASSES)
class_weights = compute_class_weight(
    class_weight="balanced",
    classes=classes,
    y=y_train_all,
)
class_weights = np.clip(class_weights, 0.2, 12.0).astype(np.float32)
class_weight_dict = {int(i): float(w) for i, w in enumerate(class_weights)}

w_train = class_weights[y_train_all].astype(np.float32)
w_val = class_weights[y_val].astype(np.float32)

np.savez(
    CACHE / "preprocessing.npz",
    feat_mean=feat_mean,
    feat_std=feat_std,
    class_weights=class_weights,
)
with open(ART / "preprocessing.json", "w", encoding="utf-8") as f:
    json.dump({
        "feature_dim": int(X_train_all.shape[1]),
        "train_windows_before_aug": int(len(X_train)),
        "train_windows_after_aug": int(len(X_train_all)),
        "class_weights": class_weight_dict,
        "normalization": "z-score appris sur train + train augmenté uniquement",
    }, f, ensure_ascii=False, indent=2)

print("Poids de classes (bornés à [0.2, 12.0]) :")
for j, label_name in enumerate(LABELS):
    print(f"  {label_name:12s} : {class_weights[j]:.3f}")
print(f"X_train_all : {X_train_all.shape}")
print(f"X_val_norm  : {X_val_norm.shape}")
print(f"X_test_norm : {X_test_norm.shape}")



# ============================================================
# CELLULE 10 — Entraînement de la tête Dense (YAMNet gelé)
# ============================================================
tf.random.set_seed(SEED)
rng = np.random.default_rng(SEED + 2)


def build_head(input_dim):
    inputs = tf_keras.Input(shape=(input_dim,), name="features")
    x = tf_keras.layers.Dense(
        256, activation="relu", kernel_regularizer=tf_keras.regularizers.l2(1e-4)
    )(inputs)
    x = tf_keras.layers.BatchNormalization()(x)
    x = tf_keras.layers.Dropout(0.35)(x)
    x = tf_keras.layers.Dense(
        128, activation="relu", kernel_regularizer=tf_keras.regularizers.l2(1e-4)
    )(x)
    x = tf_keras.layers.Dropout(0.25)(x)
    logits = tf_keras.layers.Dense(NUM_CLASSES, name="logits")(x)
    return tf_keras.Model(inputs, logits, name="baby_cry_head")


head = build_head(X_train_all.shape[1])
head.compile(
    optimizer=tf_keras.optimizers.Adam(learning_rate=1e-3, clipnorm=1.0),
    loss=tf_keras.losses.SparseCategoricalCrossentropy(from_logits=True),
    metrics=["accuracy"],
)
head.summary()

checkpoint_path = ART / "head_best.weights.h5"
callbacks = [
    tf_keras.callbacks.EarlyStopping(
        monitor="val_loss", patience=12, restore_best_weights=True, min_delta=1e-4, verbose=1
    ),
    tf_keras.callbacks.ReduceLROnPlateau(
        monitor="val_loss", factor=0.5, patience=5, min_lr=1e-5, verbose=1
    ),
    tf_keras.callbacks.ModelCheckpoint(
        filepath=str(checkpoint_path), monitor="val_loss", save_best_only=True,
        save_weights_only=True, verbose=1
    ),
]

history = head.fit(
    X_train_norm,
    y_train_all,
    sample_weight=w_train,
    validation_data=(X_val_norm, y_val, w_val),
    epochs=80,
    batch_size=64,
    callbacks=callbacks,
    verbose=2,
)

if not checkpoint_path.exists():
    raise RuntimeError("Aucun checkpoint n'a été sauvegardé : vérifiez la loss de validation.")
head.load_weights(str(checkpoint_path))

with open(ART / "head_summary.txt", "w", encoding="utf-8") as f:
    head.summary(print_fn=lambda line: f.write(line + "\n"))

history_dict = {key: [float(x) for x in values] for key, values in history.history.items()}
with open(ART / "history.json", "w", encoding="utf-8") as f:
    json.dump(history_dict, f, ensure_ascii=False, indent=2)

fig, axes = plt.subplots(1, 2, figsize=(12, 4))
axes[0].plot(history_dict["loss"], label="train")
axes[0].plot(history_dict["val_loss"], label="validation")
axes[0].set_title("Pertes pondérées")
axes[0].set_xlabel("époque")
axes[0].set_ylabel("loss")
axes[0].legend()
axes[0].grid(alpha=0.3)
axes[1].plot(history_dict["accuracy"], label="train")
axes[1].plot(history_dict["val_accuracy"], label="validation")
axes[1].set_title("Exactitude")
axes[1].set_xlabel("époque")
axes[1].set_ylabel("accuracy")
axes[1].legend()
axes[1].grid(alpha=0.3)
fig.tight_layout()
fig.savefig(ART / "learning_curves.png", dpi=150)
plt.close(fig)
print(f"Courbes sauvegardées : {ART / 'learning_curves.png'}")



# ============================================================
# CELLULE 11 — Calibration température + seuils cry/cause sur validation
# ============================================================
from sklearn.metrics import precision_recall_curve, auc


def softmax_np(logits, temperature=1.0):
    z = np.asarray(logits, dtype=np.float64) / float(temperature)
    z = z - z.max(axis=1, keepdims=True)
    exp_z = np.exp(z)
    return exp_z / np.clip(exp_z.sum(axis=1, keepdims=True), 1e-12, None)


val_logits = head.predict(X_val_norm, verbose=0).astype(np.float64)


def val_nll(log_temperature):
    temperature = float(np.exp(log_temperature))
    probs = softmax_np(val_logits, temperature)
    true_probs = probs[np.arange(len(y_val)), y_val]
    return float(-np.mean(np.log(np.clip(true_probs, 1e-12, 1.0))))


_nll_before = val_nll(0.0)
_opt = scipy.optimize.minimize_scalar(
    val_nll, bounds=(np.log(0.2), np.log(5.0)), method="bounded"
)
TEMPERATURE = float(np.exp(_opt.x))
_nll_after = val_nll(np.log(TEMPERATURE))
val_probs = softmax_np(val_logits, TEMPERATURE)
print(f"Température calibrée : {TEMPERATURE:.4f}")
print(f"NLL validation : avant={_nll_before:.4f}, après={_nll_after:.4f}")

# --- Seuil de détection des pleurs (p_cry = 1 - p_no_cry) ---
y_cry_val = (y_val < 5).astype(np.int64)
p_cry_val = 1.0 - val_probs[:, 5]
cry_precision, cry_recall, cry_thresholds = precision_recall_curve(y_cry_val, p_cry_val)
cry_f1 = 2.0 * cry_precision * cry_recall / np.clip(cry_precision + cry_recall, 1e-12, None)
cry_auc = float(auc(cry_recall, cry_precision))
_best_i = int(np.argmax(cry_f1[:-1]))
BEST_CRY_THRESHOLD = float(cry_thresholds[_best_i])
BEST_CRY_F1 = float(cry_f1[_best_i])
BEST_CRY_PREC = float(cry_precision[_best_i])
BEST_CRY_REC = float(cry_recall[_best_i])

_prec90 = np.where(cry_precision[:-1] >= 0.90)[0]
if len(_prec90):
    _i90 = int(_prec90[np.argmax(cry_recall[:-1][_prec90])])
    CRY_THRESHOLD_90 = float(cry_thresholds[_i90])
else:
    CRY_THRESHOLD_90 = BEST_CRY_THRESHOLD

CRY_THRESHOLD = 0.65 if abs(BEST_CRY_THRESHOLD - 0.65) <= 0.05 else BEST_CRY_THRESHOLD
print(f"Seuil cry optimal F1 : {BEST_CRY_THRESHOLD:.3f} (F1={BEST_CRY_F1:.3f}, précision={BEST_CRY_PREC:.3f}, rappel={BEST_CRY_REC:.3f})")
print(f"Seuil cry précision>=0.90 : {CRY_THRESHOLD_90:.3f}")
print(f"Seuil cry retenu : {CRY_THRESHOLD:.3f} (0.65 conservé : {abs(CRY_THRESHOLD - 0.65) < 1e-9})")
print(f"AUC précision/rappel cry : {cry_auc:.3f}")

# --- Seuil de confiance de la cause (top-1 renormalisé sur les 5 causes) ---
cry_val_indices = np.where(y_val < 5)[0]
if len(cry_val_indices) == 0:
    raise RuntimeError("Aucun échantillon de pleurs dans la validation : impossible de calibrer la cause.")
cause_probs_val = val_probs[cry_val_indices, :5]
cause_probs_val = cause_probs_val / np.clip(cause_probs_val.sum(axis=1, keepdims=True), 1e-12, None)
cause_top_conf = cause_probs_val.max(axis=1)
cause_top_pred = cause_probs_val.argmax(axis=1)
cause_correct = (cause_top_pred == y_val[cry_val_indices])

cause_thresholds = np.arange(0.30, 0.901, 0.01)
cause_precisions = []
cause_coverages = []
cause_scores = []
for t in cause_thresholds:
    accepted = cause_top_conf >= t
    coverage = float(accepted.mean())
    if accepted.sum() == 0:
        precision = 0.0
    else:
        precision = float(cause_correct[accepted].mean())
    cause_precisions.append(precision)
    cause_coverages.append(coverage)
    cause_scores.append(precision * coverage if coverage >= 0.5 else -1.0)
_best_cause_i = int(np.argmax(cause_scores))
BEST_CAUSE_THRESHOLD = float(cause_thresholds[_best_cause_i])
if cause_scores[_best_cause_i] < 0:
    BEST_CAUSE_THRESHOLD = 0.65
CAUSE_THRESHOLD = 0.65 if abs(BEST_CAUSE_THRESHOLD - 0.65) <= 0.05 else BEST_CAUSE_THRESHOLD

def cause_metrics_at(t):
    accepted = cause_top_conf >= t
    if accepted.sum() == 0:
        return 0.0, 0.0, 0.0
    return float(accepted.mean()), float(cause_correct[accepted].mean()), float(cause_correct.mean())

for t in sorted({0.65, CAUSE_THRESHOLD}):
    cov, prec, overall = cause_metrics_at(t)
    print(f"Seuil cause {t:.3f} : couverture={cov:.3f}, précision des causes acceptées={prec:.3f}, accuracy cause globale={overall:.3f}")
print(f"Seuil cause retenu : {CAUSE_THRESHOLD:.3f} (0.65 conservé : {abs(CAUSE_THRESHOLD - 0.65) < 1e-9})")

fig, axes = plt.subplots(1, 2, figsize=(12, 4))
axes[0].plot(cry_recall, cry_precision, label="courbe PR")
axes[0].scatter([cry_recall[_best_i]], [cry_precision[_best_i]], color="red", label=f"seuil {CRY_THRESHOLD:.2f}")
axes[0].axhline(0.90, color="gray", linestyle="--", linewidth=1, label="précision 0.90")
axes[0].set_xlabel("rappel")
axes[0].set_ylabel("précision")
axes[0].set_title("Détection des pleurs (validation)")
axes[0].legend()
axes[0].grid(alpha=0.3)
axes[1].plot(cause_thresholds, cause_precisions, label="précision acceptée")
axes[1].plot(cause_thresholds, cause_coverages, label="couverture")
axes[1].axvline(CAUSE_THRESHOLD, color="red", linestyle="--", label=f"seuil {CAUSE_THRESHOLD:.2f}")
axes[1].set_xlabel("seuil de confiance cause")
axes[1].set_ylabel("valeur")
axes[1].set_title("Confiance de la cause (validation)")
axes[1].legend()
axes[1].grid(alpha=0.3)
fig.tight_layout()
fig.savefig(ART / "precision_recall_cry.png", dpi=150)
plt.close(fig)

calibration = {
    "temperature": TEMPERATURE,
    "nll_before": _nll_before,
    "nll_after": _nll_after,
    "cry_threshold": CRY_THRESHOLD,
    "cry_threshold_optimal_f1": BEST_CRY_THRESHOLD,
    "cry_threshold_precision_90": CRY_THRESHOLD_90,
    "cry_f1_at_optimal": BEST_CRY_F1,
    "cry_precision_at_optimal": BEST_CRY_PREC,
    "cry_recall_at_optimal": BEST_CRY_REC,
    "cry_pr_auc": cry_auc,
    "cause_threshold": CAUSE_THRESHOLD,
    "cause_threshold_optimal": BEST_CAUSE_THRESHOLD,
    "cause_threshold_kept_065": bool(abs(CAUSE_THRESHOLD - 0.65) < 1e-9),
    "validation_cry_samples": int(len(cry_val_indices)),
}
with open(ART / "calibration.json", "w", encoding="utf-8") as f:
    json.dump(calibration, f, ensure_ascii=False, indent=2)
print(f"Calibration sauvegardée : {ART / 'calibration.json'}")



# ============================================================
# CELLULE 12 — Évaluation float32 sur le test (jamais utilisé avant)
# ============================================================
from sklearn.metrics import (
    accuracy_score, classification_report, confusion_matrix, f1_score,
    precision_score, recall_score, roc_auc_score
)


def plot_confusion(cm, labels, title, path, figsize=(7, 6)):
    fig, ax = plt.subplots(figsize=figsize)
    im = ax.imshow(cm, cmap="Blues")
    ax.set_xticks(range(len(labels)))
    ax.set_xticklabels(labels, rotation=45, ha="right")
    ax.set_yticks(range(len(labels)))
    ax.set_yticklabels(labels)
    threshold = cm.max() / 2.0 if cm.size else 0.0
    for i in range(cm.shape[0]):
        for j in range(cm.shape[1]):
            ax.text(
                j, i, str(int(cm[i, j])), ha="center", va="center",
                color="white" if cm[i, j] > threshold else "black", fontsize=9
            )
    ax.set_xlabel("Prédit")
    ax.set_ylabel("Vrai")
    ax.set_title(title)
    fig.colorbar(im, ax=ax)
    fig.tight_layout()
    fig.savefig(path, dpi=150)
    plt.close(fig)


test_logits = head.predict(X_test_norm, verbose=0).astype(np.float64)
test_probs = softmax_np(test_logits, TEMPERATURE)
y_pred_6 = test_probs.argmax(axis=1)

acc_6 = float(accuracy_score(y_test, y_pred_6))
f1_6 = float(f1_score(y_test, y_pred_6, average="macro", zero_division=0))
print("=" * 62)
print(f"6 classes — accuracy={acc_6:.4f}, F1 macro={f1_6:.4f}")
report_6 = classification_report(
    y_test, y_pred_6, labels=np.arange(NUM_CLASSES),
    target_names=LABELS_FR, output_dict=True, zero_division=0, digits=4
)
print(classification_report(
    y_test, y_pred_6, labels=np.arange(NUM_CLASSES),
    target_names=LABELS_FR, zero_division=0, digits=4
))
cm_6 = confusion_matrix(y_test, y_pred_6, labels=np.arange(NUM_CLASSES))
plot_confusion(cm_6, LABELS_FR, "Matrice de confusion — 6 classes", ART / "confusion_matrix_6_classes.png")

# --- Cause parmi les 5, uniquement sur les vrais pleurs ---
cry_test_mask = y_test < 5
cause_probs_test = test_probs[cry_test_mask, :5]
cause_probs_test = cause_probs_test / np.clip(cause_probs_test.sum(axis=1, keepdims=True), 1e-12, None)
y_true_cause = y_test[cry_test_mask]
y_pred_cause = cause_probs_test.argmax(axis=1)
cause_top_conf_test = cause_probs_test.max(axis=1)
cause_correct_test = (y_pred_cause == y_true_cause)

acc_cause = float(accuracy_score(y_true_cause, y_pred_cause))
f1_cause = float(f1_score(y_true_cause, y_pred_cause, average="macro", zero_division=0))
print("=" * 62)
print(f"5 causes (échantillons de pleurs uniquement) — accuracy={acc_cause:.4f}, F1 macro={f1_cause:.4f}")
report_cause = classification_report(
    y_true_cause, y_pred_cause, labels=np.arange(5),
    target_names=LABELS_FR[:5], output_dict=True, zero_division=0, digits=4
)
print(classification_report(
    y_true_cause, y_pred_cause, labels=np.arange(5),
    target_names=LABELS_FR[:5], zero_division=0, digits=4
))
cm_cause = confusion_matrix(y_true_cause, y_pred_cause, labels=np.arange(5))
plot_confusion(cm_cause, LABELS_FR[:5], "Matrice de confusion — 5 causes", ART / "confusion_matrix_5_causes.png")

# --- Détection binaire des pleurs avec le seuil calibré ---
y_cry_test = (y_test < 5).astype(np.int64)
p_cry_test = 1.0 - test_probs[:, 5]
y_pred_cry = (p_cry_test >= CRY_THRESHOLD).astype(np.int64)
cry_prec_test = float(precision_score(y_cry_test, y_pred_cry, zero_division=0))
cry_rec_test = float(recall_score(y_cry_test, y_pred_cry, zero_division=0))
cry_f1_test = float(f1_score(y_cry_test, y_pred_cry, average="binary", zero_division=0))
cm_cry = confusion_matrix(y_cry_test, y_pred_cry, labels=[0, 1])
plot_confusion(cm_cry, ["Pas de pleurs", "Pleurs"], "Détection binaire — test", ART / "confusion_matrix_cry.png", figsize=(5, 4))
print(f"Détection des pleurs au seuil {CRY_THRESHOLD:.3f} : F1={cry_f1_test:.4f}")
print(f"Matrice binaire : TN={cm_cry[0,0]}, FP={cm_cry[0,1]}, FN={cm_cry[1,0]}, TP={cm_cry[1,1]}")

# --- Baseline YAMNet seule : score AudioSet de pleurs ---
yamnet_cry_scores = X_test[:, 1024:1028]
baseline = {}
for j, idx in enumerate(CRY_INDICES):
    baseline[class_names[idx]] = float(roc_auc_score(y_cry_test, yamnet_cry_scores[:, j]))
baseline["max_des_4_scores"] = float(roc_auc_score(y_cry_test, yamnet_cry_scores.max(axis=1)))
print("Baseline YAMNet (AUROC cry vs no_cry) :")
for name, value in baseline.items():
    print(f"  {name:22s} : {value:.4f}")

accepted_cause = cause_top_conf_test >= CAUSE_THRESHOLD
if accepted_cause.sum():
    cause_cov_test = float(accepted_cause.mean())
    cause_prec_test = float(cause_correct_test[accepted_cause].mean())
else:
    cause_cov_test = 0.0
    cause_prec_test = 0.0
print(f"Cause au seuil {CAUSE_THRESHOLD:.3f} : couverture={cause_cov_test:.3f}, précision des acceptées={cause_prec_test:.3f}")

test_metrics = {
    "float32": {
        "accuracy_6_classes": acc_6,
        "f1_macro_6_classes": f1_6,
        "accuracy_5_causes": acc_cause,
        "f1_macro_5_causes": f1_cause,
        "cry_f1": cry_f1_test,
        "cry_precision": cry_prec_test,
        "cry_recall": cry_rec_test,
        "cry_threshold": CRY_THRESHOLD,
        "cause_threshold": CAUSE_THRESHOLD,
        "cause_coverage": cause_cov_test,
        "cause_precision_accepted": cause_prec_test,
        "confusion_6_classes": cm_6.tolist(),
        "confusion_5_causes": cm_cause.tolist(),
        "confusion_cry": cm_cry.tolist(),
        "classification_report_6_classes": json_safe(report_6),
        "classification_report_5_causes": json_safe(report_cause),
        "yamnet_baseline_auroc": baseline,
    }
}
with open(ART / "test_metrics.json", "w", encoding="utf-8") as f:
    json.dump(test_metrics, f, ensure_ascii=False, indent=2)

print("=" * 62)
print("Rappel honnête : Donate-a-Cry est petit et auto-annoté. Un F1 macro faible")
print("signifie que la classification des causes n'est pas fiable, pas que le pipeline")
print("est cassé. Ne pas utiliser cette application comme diagnostic médical.")



# ============================================================
# CELLULE 13 — Modèle complet YAMNet + tête et conversion TFLite
# ============================================================
if "ALL_WINDOWS" not in globals():
    raise RuntimeError("Exécutez d'abord les cellules 5 à 12.")
if "TEMPERATURE" not in globals():
    raise RuntimeError("Exécutez d'abord la cellule 11 (calibration).")


class BabyCryModule(tf.Module):
    """Enveloppe YAMNet gelé + tête Dense, avec normalisation et température intégrées."""

    def __init__(self, yamnet_model, head_model, feat_mean, feat_std, temperature):
        super().__init__()
        self.yamnet = yamnet_model
        self.head = head_model
        self.feat_mean = tf.constant(feat_mean, dtype=tf.float32)
        self.feat_std = tf.constant(feat_std, dtype=tf.float32)
        self.temperature = tf.constant(float(temperature), dtype=tf.float32)

    @tf.function(input_signature=[tf.TensorSpec([1, WIN_SAMPLES], tf.float32, name="waveform")])
    def __call__(self, waveform):
        wave = tf.squeeze(waveform, axis=0)
        scores, embeddings, _spectrogram = self.yamnet(wave, training=False)
        emb_mean = tf.reduce_mean(embeddings, axis=0)
        cry_scores = tf.reduce_mean(tf.gather(scores, CRY_INDICES, axis=1), axis=0)
        features = tf.concat([emb_mean, cry_scores], axis=0)
        features = (features - self.feat_mean) / self.feat_std
        logits = self.head(features[None, :], training=False)
        probabilities = tf.nn.softmax(logits / self.temperature, axis=-1)
        return {"probabilities": probabilities}


SAVED_MODEL_DIR = ART / "saved_model"
if SAVED_MODEL_DIR.exists():
    shutil.rmtree(SAVED_MODEL_DIR)

module = BabyCryModule(yamnet, head, feat_mean, feat_std, TEMPERATURE)
tf.saved_model.save(
    module,
    str(SAVED_MODEL_DIR),
    signatures={"serving_default": module.__call__.get_concrete_function()},
)
print(f"SavedModel sauvegardé : {SAVED_MODEL_DIR}")

# Vérification : le modèle complet doit reproduire les probabilités de la tête.
_sample_idx = 0
_sample_wave = ALL_WINDOWS[test_idx[_sample_idx]]
_module_out = module(tf.constant(_sample_wave[None, :], dtype=tf.float32))["probabilities"].numpy()[0]
_expected = test_probs[_sample_idx]
_max_diff = float(np.max(np.abs(_module_out - _expected)))
print(f"Écart max SavedModel vs tête sur un échantillon : {_max_diff:.3e}")
assert _max_diff < 1e-4, "Le modèle complet ne reproduit pas la tête."

CANDIDATES_DIR = ART / "candidates"
CANDIDATES_DIR.mkdir(parents=True, exist_ok=True)
candidates = {}
conversion_log = {}


def convert_model(name, configure):
    start = time.perf_counter()
    try:
        converter = tf.lite.TFLiteConverter.from_saved_model(
            str(SAVED_MODEL_DIR), signature_keys=["serving_default"]
        )
        configure(converter)
        data = converter.convert()
        path = CANDIDATES_DIR / f"{name}.tflite"
        path.write_bytes(data)
        size_mb = len(data) / 1e6
        candidates[name] = data
        conversion_log[name] = {"ok": True, "size_mb": size_mb, "seconds": time.perf_counter() - start}
        print(f"{name:8s} : OK, {size_mb:.2f} Mo, {time.perf_counter() - start:.1f} s")
    except Exception as exc:
        conversion_log[name] = {"ok": False, "error": str(exc), "seconds": time.perf_counter() - start}
        print(f"{name:8s} : ÉCHEC — {exc}")


def configure_float32(converter):
    converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]


def configure_float16(converter):
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.target_spec.supported_types = [tf.float16]


def configure_dynamic(converter):
    converter.optimizations = [tf.lite.Optimize.DEFAULT]


_rep_indices = train_idx[:120]


def representative_dataset():
    for idx in _rep_indices:
        yield [ALL_WINDOWS[idx][None, :].astype(np.float32)]


def configure_int8(converter):
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.representative_dataset = representative_dataset
    converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
    converter.inference_input_type = tf.float32
    converter.inference_output_type = tf.float32


convert_model("float32", configure_float32)
convert_model("float16", configure_float16)
convert_model("dynamic", configure_dynamic)
convert_model("int8", configure_int8)

if not candidates:
    raise RuntimeError("Aucune conversion TFLite n'a réussi. Consultez conversion_log.json.")

with open(ART / "conversion_log.json", "w", encoding="utf-8") as f:
    json.dump(conversion_log, f, ensure_ascii=False, indent=2)

print("Candidats disponibles :")
for name, data in candidates.items():
    print(f"  {name:8s} : {len(data) / 1e6:.2f} Mo")



# ============================================================
# CELLULE 14 — Évaluation des candidats TFLite et sélection
# ============================================================
from sklearn.metrics import precision_score, recall_score

if "val_probs" not in globals():
    raise RuntimeError("Exécutez d'abord la cellule 11 (probabilités de validation).")


def tflite_predict(model_bytes, waves):
    interpreter = tf.lite.Interpreter(model_content=model_bytes, num_threads=4)
    input_detail = interpreter.get_input_details()[0]
    output_detail = interpreter.get_output_details()[0]
    interpreter.allocate_tensors()
    probabilities = np.empty((len(waves), NUM_CLASSES), dtype=np.float32)
    for row, wave in enumerate(waves):
        x = np.asarray(wave, dtype=np.float32).reshape(input_detail["shape"])
        interpreter.set_tensor(input_detail["index"], x)
        interpreter.invoke()
        probabilities[row] = interpreter.get_tensor(output_detail["index"]).reshape(-1)
    return probabilities


def metrics_from_probs(y_true, probs, cry_threshold, cause_threshold):
    y_pred = probs.argmax(axis=1)
    f1_6 = float(f1_score(y_true, y_pred, average="macro", zero_division=0))
    acc_6 = float(accuracy_score(y_true, y_pred))
    cry_mask = y_true < 5
    if cry_mask.any():
        cause = probs[cry_mask, :5]
        cause = cause / np.clip(cause.sum(axis=1, keepdims=True), 1e-12, None)
        y_true_cause = y_true[cry_mask]
        y_pred_cause = cause.argmax(axis=1)
        f1_cause = float(f1_score(y_true_cause, y_pred_cause, average="macro", zero_division=0))
        conf = cause.max(axis=1)
        correct = (y_pred_cause == y_true_cause)
        accepted = conf >= cause_threshold
        cause_cov = float(accepted.mean())
        cause_prec = float(correct[accepted].mean()) if accepted.any() else 0.0
    else:
        f1_cause, cause_cov, cause_prec = 0.0, 0.0, 0.0
    y_cry = (y_true < 5).astype(np.int64)
    p_cry = 1.0 - probs[:, 5]
    y_pred_cry = (p_cry >= cry_threshold).astype(np.int64)
    cry_f1 = float(f1_score(y_cry, y_pred_cry, average="binary", zero_division=0))
    cry_prec = float(precision_score(y_cry, y_pred_cry, zero_division=0))
    cry_rec = float(recall_score(y_cry, y_pred_cry, zero_division=0))
    return {
        "accuracy_6": acc_6,
        "f1_6": f1_6,
        "f1_cause": f1_cause,
        "cause_coverage": cause_cov,
        "cause_precision_accepted": cause_prec,
        "cry_f1": cry_f1,
        "cry_precision": cry_prec,
        "cry_recall": cry_rec,
    }


waves_val = [ALL_WINDOWS[i] for i in val_idx]
waves_test = [ALL_WINDOWS[i] for i in test_idx]

val_float_pred = val_probs.argmax(axis=1)
val_f1_float = float(f1_score(y_val, val_float_pred, average="macro", zero_division=0))
_val_cry_mask = y_val < 5
_val_cause_probs = val_probs[_val_cry_mask, :5]
_val_cause_probs = _val_cause_probs / np.clip(_val_cause_probs.sum(axis=1, keepdims=True), 1e-12, None)
val_f1_cause_float = float(f1_score(
    y_val[_val_cry_mask], _val_cause_probs.argmax(axis=1), average="macro", zero_division=0
))
print(f"Référence float32 validation : F1 macro 6 classes = {val_f1_float:.4f}, F1 macro 5 causes = {val_f1_cause_float:.4f}")

quant_report = {}
for name, data in candidates.items():
    val_probs_tflite = tflite_predict(data, waves_val)
    m = metrics_from_probs(y_val, val_probs_tflite, CRY_THRESHOLD, CAUSE_THRESHOLD)
    m["size_mb"] = len(data) / 1e6
    quant_report[name] = {"val": m, "size_mb": m["size_mb"]}
    print(f"{name:8s} : {m['size_mb']:5.2f} Mo | val F1 6={m['f1_6']:.4f} | val F1 cause={m['f1_cause']:.4f} | val F1 cry={m['cry_f1']:.4f}")

eligible = [
    (name, data, quant_report[name]["size_mb"])
    for name, data in candidates.items()
    if quant_report[name]["size_mb"] < 10.0
    and quant_report[name]["val"]["f1_6"] >= val_f1_float - 0.02
    and quant_report[name]["val"]["f1_cause"] >= val_f1_cause_float - 0.03
]
if eligible:
    selected_name, selected_data, selected_size = min(eligible, key=lambda item: item[2])
else:
    fallback = [
        (name, data, quant_report[name]["size_mb"])
        for name, data in candidates.items()
        if quant_report[name]["size_mb"] < 10.0
        and quant_report[name]["val"]["f1_6"] >= val_f1_float - 0.03
        and quant_report[name]["val"]["f1_cause"] >= val_f1_cause_float - 0.05
    ]
    if not fallback:
        raise RuntimeError(
            "Aucun modèle quantifié < 10 Mo ne conserve un F1 raisonnable. "
            "Vérifiez les logs de conversion et le corpus avant de continuer."
        )
    selected_name, selected_data, selected_size = min(fallback, key=lambda item: item[2])

print(f"\nModèle sélectionné : {selected_name} ({selected_size:.2f} Mo)")

selected_test_probs = tflite_predict(selected_data, waves_test)
selected_metrics = metrics_from_probs(y_test, selected_test_probs, CRY_THRESHOLD, CAUSE_THRESHOLD)
print("Métriques test du modèle sélectionné :")
for key, value in selected_metrics.items():
    print(f"  {key:28s} : {value:.4f}" if isinstance(value, float) else f"  {key:28s} : {value}")

# Latence sur CPU Colab : mesure indicative, à refaire sur appareil à l'étape 3.
interpreter = tf.lite.Interpreter(model_content=selected_data, num_threads=4)
input_detail = interpreter.get_input_details()[0]
output_detail = interpreter.get_output_details()[0]
interpreter.allocate_tensors()
_lat_wave = waves_test[0]
for _ in range(5):
    interpreter.set_tensor(input_detail["index"], _lat_wave.reshape(input_detail["shape"]).astype(np.float32))
    interpreter.invoke()
latencies = []
for _ in range(50):
    interpreter.set_tensor(input_detail["index"], _lat_wave.reshape(input_detail["shape"]).astype(np.float32))
    t0 = time.perf_counter()
    interpreter.invoke()
    latencies.append((time.perf_counter() - t0) * 1000.0)
lat_mean = float(np.mean(latencies))
lat_p95 = float(np.percentile(latencies, 95))
print(f"Latence CPU Colab : moyenne={lat_mean:.1f} ms, p95={lat_p95:.1f} ms par fenêtre.")

fig, ax1 = plt.subplots(figsize=(8, 4))
names = list(candidates.keys())
sizes = [quant_report[n]["size_mb"] for n in names]
f1s = [quant_report[n]["val"]["f1_6"] for n in names]
ax1.bar(names, sizes, color="steelblue", alpha=0.7, label="taille (Mo)")
ax1.set_ylabel("Taille (Mo)")
ax1.set_ylim(0, max(sizes) * 1.2)
ax2 = ax1.twinx()
ax2.plot(names, f1s, "ro-", label="F1 macro validation")
ax2.set_ylabel("F1 macro validation")
ax2.set_ylim(max(0.0, min(f1s) - 0.05), min(1.0, max(f1s) + 0.05))
ax1.set_title("Compromis taille / précision des candidats TFLite")
fig.tight_layout()
fig.savefig(ART / "quantization_comparison.png", dpi=150)
plt.close(fig)

(ART / "selected_model.tflite").write_bytes(selected_data)
selection = {
    "selected": selected_name,
    "size_mb": selected_size,
    "val_f1_float32": val_f1_float,
    "val_f1_cause_float32": val_f1_cause_float,
    "selected_test_metrics": selected_metrics,
    "latency_cpu_ms_mean": lat_mean,
    "latency_cpu_ms_p95": lat_p95,
    "all_candidates": quant_report,
}
with open(ART / "selection.json", "w", encoding="utf-8") as f:
    json.dump(selection, f, ensure_ascii=False, indent=2)
print(f"Sélection sauvegardée : {ART / 'selection.json'}")



# ============================================================
# CELLULE 15 — Métadonnées MediaPipe et validation AudioClassifier
# ============================================================
# MediaPipe 1.2.3 (wheel Linux) peut omettre le module natif de version des
# métadonnées. Le writer Python ne l'utilise que pour lire la version minimale
# du parseur : on fournit un stub compatible si le module natif est absent.
import sys as _sys
import types as _types
try:
    from mediapipe.tasks.cc.metadata.python import _pywrap_metadata_version as _mp_version  # noqa: F401
except Exception:
    _mp_cc = _types.ModuleType("mediapipe.tasks.cc")
    _mp_meta = _types.ModuleType("mediapipe.tasks.cc.metadata")
    _mp_py = _types.ModuleType("mediapipe.tasks.cc.metadata.python")
    _mp_ver = _types.ModuleType("mediapipe.tasks.cc.metadata.python._pywrap_metadata_version")
    _mp_ver.GetMinimumMetadataParserVersion = lambda _buf: "1.5.0"
    _mp_cc.metadata = _mp_meta
    _mp_meta.python = _mp_py
    _mp_py._pywrap_metadata_version = _mp_ver
    _sys.modules["mediapipe.tasks.cc"] = _mp_cc
    _sys.modules["mediapipe.tasks.cc.metadata"] = _mp_meta
    _sys.modules["mediapipe.tasks.cc.metadata.python"] = _mp_py
    _sys.modules["mediapipe.tasks.cc.metadata.python._pywrap_metadata_version"] = _mp_ver

from mediapipe.tasks.python.metadata.metadata_writers import metadata_writer, metadata_info
from mediapipe.tasks.metadata import metadata_schema_py_generated as metadata_fb
from mediapipe.tasks.python.components.containers.audio_data import AudioData

if "selected_data" not in globals():
    selected_data = (ART / "selected_model.tflite").read_bytes()
    with open(ART / "selection.json", encoding="utf-8") as f:
        selection = json.load(f)
    selected_name = selection["selected"]

model_config = {
    "model_version": "1.0.0",
    "labels": LABELS,
    "labels_fr": LABELS_FR,
    "sample_rate": SAMPLE_RATE,
    "channels": 1,
    "window_samples": WIN_SAMPLES,
    "window_seconds": WIN_SECONDS,
    "hop_samples": HOP_SAMPLES,
    "hop_seconds": HOP_SECONDS,
    "cry_threshold": float(CRY_THRESHOLD),
    "cause_threshold": float(CAUSE_THRESHOLD),
    "temperature": float(TEMPERATURE),
    "temperature_baked_in": True,
    "normalization_baked_in": True,
    "normalization": {
        "method": "z-score",
        "mean": feat_mean.tolist(),
        "std": feat_std.tolist(),
    },
    "cry_probability_formula": "1 - p[no_cry]",
    "cause_probability_formula": "p[top_cause] / somme(p[0:5])",
    "input_preprocessing": "normaliser chaque fenêtre de 15 600 échantillons à un pic de 0,95 avant inférence",
    "smoothing": {"window": 3, "min_hits": 2},
    "quantization": selected_name,
    "medical_disclaimer": CONFIG["medical_disclaimer"],
}


class AudioInputTensorMd(metadata_info.TensorMd):
    """TensorMd avec AudioProperties (fréquence et canaux) renseignées."""

    def __init__(self, sample_rate, channels, **kwargs):
        super().__init__(content_type=metadata_fb.ContentProperties.AudioProperties, **kwargs)
        self.sample_rate = int(sample_rate)
        self.channels = int(channels)

    def create_metadata(self):
        tensor_md = super().create_metadata()
        tensor_md.content.contentProperties.sampleRate = self.sample_rate
        tensor_md.content.contentProperties.channels = self.channels
        return tensor_md


class JsonCustomMetadataMd(metadata_info.CustomMetadataMd):
    """CustomMetadata dont le champ data contient un JSON UTF-8."""

    def __init__(self, name, payload):
        super().__init__(name)
        self.payload = payload

    def create_metadata(self):
        custom_md = metadata_fb.CustomMetadataT()
        custom_md.name = self.name
        custom_md.data = list(self.payload.encode("utf-8"))
        return custom_md


# MediaPipe 1.2.3 n'expose pas de méthode publique add_audio_input.
# On utilise donc les champs internes _general_md et _input_mds, stables pour cette version épinglée.
writer = metadata_writer.MetadataWriter.create(selected_data)
writer._general_md = metadata_info.GeneralMd(
    name="Baby Cry Classifier",
    version="1.0.0",
    description=(
        "Classifieur hors-ligne de pleurs de bébé : 5 causes probables + absence de pleurs. "
        "Modèle expérimental, aide indicative uniquement."
    ),
    author="Projet Pleur Bébé",
    licenses="Code Apache-2.0; YAMNet Apache-2.0; Donate-a-Cry ODbL; ESC-50 CC BY-NC 3.0",
)
writer._input_mds = [
    AudioInputTensorMd(
        sample_rate=SAMPLE_RATE,
        channels=1,
        name="waveform",
        description="Fenêtre audio mono 16 kHz de 0,975 s (15 600 échantillons).",
    )
]
writer.add_classification_output(
    labels=metadata_writer.Labels().add(LABELS),
    score_thresholding=metadata_writer.ScoreThresholding(0.0),
    name="probabilities",
    description="Probabilités des 5 causes et de la classe no_cry.",
)
writer.add_custom_metadata(
    JsonCustomMetadataMd("baby_cry_config", json.dumps(model_config, ensure_ascii=False))
)

model_with_metadata, metadata_json = writer.populate()

FINAL_TFLITE = ART / "baby_cry_classifier.tflite"
FINAL_TFLITE.write_bytes(model_with_metadata)
final_size_mb = len(model_with_metadata) / 1e6
print(f"Modèle final : {FINAL_TFLITE} ({final_size_mb:.2f} Mo)")
assert final_size_mb < 10.0, f"Modèle final trop gros : {final_size_mb:.2f} Mo >= 10 Mo."

with open(ART / "labels.txt", "w", encoding="utf-8") as f:
    f.write("\n".join(LABELS))
with open(ART / "model_config.json", "w", encoding="utf-8") as f:
    json.dump(model_config, f, ensure_ascii=False, indent=2)
with open(ART / "metadata.json", "w", encoding="utf-8") as f:
    f.write(metadata_json)

_meta = json.loads(metadata_json)
print("Métadonnées (résumé) :")
print(json.dumps({
    "name": _meta.get("name"),
    "version": _meta.get("version"),
    "subgraphMetadata": _meta.get("subgraphMetadata"),
}, ensure_ascii=False, indent=2)[:4000])

# Vérification du flatbuffer TFLite et des formes.
_interp = tf.lite.Interpreter(model_content=model_with_metadata)
_interp.allocate_tensors()
_inp = _interp.get_input_details()[0]
_out = _interp.get_output_details()[0]
print(f"TFLite final — entrée : {_inp['shape']} {_inp['dtype']}")
print(f"TFLite final — sortie : {_out['shape']} {_out['dtype']}")

# Validation avec le même type de runtime que l'Android : MediaPipe AudioClassifier.
base_options = mp.tasks.BaseOptions(model_asset_buffer=model_with_metadata)
options = mp.tasks.audio.AudioClassifierOptions(
    base_options=base_options,
    max_results=NUM_CLASSES,
    score_threshold=0.0,
)
classifier = mp.tasks.audio.AudioClassifier.create_from_options(options)

mediapipe_demo = {}
try:
    _no_cry_idx = next(i for i in test_idx if ALL_LABELS[i] == LABEL_TO_INDEX["no_cry"])
    for name, idx in [("cry", test_idx[0]), ("no_cry", _no_cry_idx)]:
        wave = ALL_WINDOWS[idx]
        result = classifier.classify(AudioData.create_from_array(wave, SAMPLE_RATE))[0]
        categories = result.classifications[0].categories
        rows = [
            {"label": c.category_name, "score": float(c.score), "index": int(c.index)}
            for c in categories
        ]
        mediapipe_demo[name] = {"true_label": LABELS[ALL_LABELS[idx]], "categories": rows}
        print(f"MediaPipe {name} (vrai={LABELS[ALL_LABELS[idx]]}) :")
        for row in sorted(rows, key=lambda r: -r["score"]):
            print(f"  {str(row['label']):14s} {row['score']:.4f} (index {row['index']})")
        assert all(row["label"] is not None for row in rows), "Les labels ne sont pas lus dans les métadonnées."
        assert all(row["label"] in LABELS for row in rows), "Labels inattendus dans le résultat MediaPipe."
finally:
    classifier.close()

with open(ART / "mediapipe_demo.json", "w", encoding="utf-8") as f:
    json.dump(mediapipe_demo, f, ensure_ascii=False, indent=2)

print("Validation MediaPipe réussie : les métadonnées AudioProperties et les labels sont lus.")



# ============================================================
# CELLULE 16 — Rapport final, archive et téléchargement
# ============================================================
if "selected_data" not in globals():
    selected_data = (ART / "selected_model.tflite").read_bytes()
if "selection" not in globals():
    with open(ART / "selection.json", encoding="utf-8") as f:
        selection = json.load(f)
if "final_size_mb" not in globals():
    final_size_mb = (ART / "baby_cry_classifier.tflite").stat().st_size / 1e6
if "mediapipe_demo" not in globals():
    with open(ART / "mediapipe_demo.json", encoding="utf-8") as f:
        mediapipe_demo = json.load(f)
if "calibration" not in globals():
    with open(ART / "calibration.json", encoding="utf-8") as f:
        calibration = json.load(f)
if "test_metrics" not in globals():
    with open(ART / "test_metrics.json", encoding="utf-8") as f:
        test_metrics = json.load(f)

training_report = {
    "config": CONFIG,
    "final_model": {
        "file": "baby_cry_classifier.tflite",
        "size_mb": final_size_mb,
        "selected_candidate": selection["selected"],
        "input_shape": [1, WIN_SAMPLES],
        "sample_rate": SAMPLE_RATE,
        "labels": LABELS,
    },
    "calibration": calibration,
    "float32_test_metrics": test_metrics["float32"],
    "selected_tflite_test_metrics": selection["selected_test_metrics"],
    "latency_cpu_ms": {
        "mean": selection["latency_cpu_ms_mean"],
        "p95": selection["latency_cpu_ms_p95"],
    },
    "quantization": selection["all_candidates"],
    "mediapipe_validation": mediapipe_demo,
    "limits": [
        "Donate-a-Cry : 457 fichiers, labels auto-déclarés, classes très déséquilibrées.",
        "Classification des causes expérimentale, non validée cliniquement.",
        "Les seuils sont calibrés sur une petite validation.",
        "La latence mesurée sur CPU Colab doit être revérifiée sur l'appareil Android.",
    ],
}
with open(ART / "training_report.json", "w", encoding="utf-8") as f:
    json.dump(training_report, f, ensure_ascii=False, indent=2)

BUNDLE_DIR = ART / "bundle"
if BUNDLE_DIR.exists():
    shutil.rmtree(BUNDLE_DIR)
BUNDLE_DIR.mkdir(parents=True)

for item in [
    "baby_cry_classifier.tflite",
    "labels.txt",
    "model_config.json",
    "metadata.json",
    "training_report.json",
    "calibration.json",
    "dataset_summary.csv",
    "file_records.csv",
    "windows_manifest.csv",
    "window_splits.csv",
    "splits.json",
    "preprocessing.json",
    "selection.json",
    "conversion_log.json",
    "learning_curves.png",
    "confusion_matrix_6_classes.png",
    "confusion_matrix_5_causes.png",
    "confusion_matrix_cry.png",
    "precision_recall_cry.png",
    "quantization_comparison.png",
]:
    source = ART / item
    if source.exists():
        shutil.copy2(source, BUNDLE_DIR / item)

bundle_zip = ART / "baby_cry_classifier_bundle.zip"
if bundle_zip.exists():
    bundle_zip.unlink()
shutil.make_archive(str(ART / "baby_cry_classifier_bundle"), "zip", root_dir=str(BUNDLE_DIR))
print(f"Archive : {bundle_zip} ({bundle_zip.stat().st_size / 1e6:.2f} Mo)")

print("\nRésumé final :")
print(f"  Modèle             : {FINAL_TFLITE.name}")
print(f"  Taille             : {final_size_mb:.2f} Mo")
print(f"  Quantification     : {selected_name}")
print(f"  F1 macro 6 classes : {test_metrics['float32']['f1_macro_6_classes']:.4f} (float32 test)")
print(f"  F1 macro 5 causes  : {test_metrics['float32']['f1_macro_5_causes']:.4f} (float32 test)")
print(f"  Seuil cry          : {CRY_THRESHOLD:.3f}")
print(f"  Seuil cause        : {CAUSE_THRESHOLD:.3f}")
print(f"  Latence CPU Colab  : {selection['latency_cpu_ms_mean']:.1f} ms (moyenne), {selection['latency_cpu_ms_p95']:.1f} ms (p95)")

if IN_COLAB:
    from google.colab import files
    files.download(str(FINAL_TFLITE))
    files.download(str(bundle_zip))
else:
    print(f"Téléchargement manuel : {FINAL_TFLITE}")
    print(f"Téléchargement manuel : {bundle_zip}")

print("\nÉTAPE 1 terminée. Ne pas passer à l'ÉTAPE 2 sans validation explicite.")

