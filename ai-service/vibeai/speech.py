"""Speech-to-text with Whisper.cpp (spec §8.2). Audio is held in memory for one request and never stored or logged."""
import asyncio
import io
import logging
import os
import re
import threading
import wave

import numpy as np

log = logging.getLogger("vibeai.speech")

MODEL = os.getenv("VIBEAI_WHISPER_MODEL", "base")
MODELS_DIR = os.getenv("VIBEAI_WHISPER_DIR", "/models")
THREADS = int(os.getenv("VIBEAI_WHISPER_THREADS", "4"))
MAX_SECONDS = 30
RATE = 16_000
MIN_RMS = 0.004  # quieter than this is silence; Whisper invents words for silence

# Whisper's habitual inventions on silence or noise, plus its non-speech tags.
_NOISE = re.compile(r"\[[^\]]*\]|\([^)]*\)|♪+", re.UNICODE)
_HALLUCINATIONS = {"thank you.", "thanks for watching!", "thank you for watching.", "you", "bye.", "."}


class SpeechError(ValueError):
    """The audio can't be used: the message is safe to show."""


_model = None
_lock = threading.Lock()


def _load():
    global _model
    if _model is None:
        from pywhispercpp.model import Model  # imported lazily: the service runs without it

        os.makedirs(MODELS_DIR, exist_ok=True)
        log.info("loading whisper model %s", MODEL)
        _model = Model(MODEL, models_dir=MODELS_DIR, n_threads=THREADS, print_progress=False,
                       print_realtime=False, redirect_whispercpp_logs_to=None)
    return _model


def decode_wav(data: bytes) -> np.ndarray:
    """16-bit PCM WAV, any rate from 8 to 48 kHz, mono or stereo → 16 kHz mono float32."""
    try:
        with wave.open(io.BytesIO(data)) as w:
            if w.getsampwidth() != 2:
                raise SpeechError("Audio must be 16-bit PCM WAV")
            rate, channels, frames = w.getframerate(), w.getnchannels(), w.getnframes()
            if not 8_000 <= rate <= 48_000:
                raise SpeechError("Unsupported sample rate")
            if frames / rate > MAX_SECONDS + 0.5:
                raise SpeechError(f"Recordings can be up to {MAX_SECONDS} seconds")
            pcm = np.frombuffer(w.readframes(frames), dtype="<i2").astype(np.float32) / 32768.0
    except (wave.Error, EOFError) as e:
        raise SpeechError("Audio must be a WAV file") from e
    if channels > 1:
        pcm = pcm.reshape(-1, channels).mean(axis=1)
    if rate != RATE and len(pcm):
        n = int(len(pcm) * RATE / rate)
        pcm = np.interp(np.linspace(0, len(pcm) - 1, n), np.arange(len(pcm)), pcm).astype(np.float32)
    return pcm


def clean(text: str) -> str:
    text = re.sub(r"\s+", " ", _NOISE.sub(" ", text)).strip()
    return "" if text.lower() in _HALLUCINATIONS else text


def _transcribe(pcm: np.ndarray) -> str:
    if len(pcm) < RATE // 2:
        raise SpeechError("That was too short to hear")
    if float(np.sqrt(np.mean(pcm ** 2))) < MIN_RMS:
        raise SpeechError("I couldn't hear anything")
    with _lock:  # one transcription at a time keeps CPU use predictable
        segments = _load().transcribe(pcm, language="auto", translate=False, no_context=True)
    return clean(" ".join(s.text for s in segments))


async def transcribe(data: bytes) -> str:
    pcm = decode_wav(data)
    text = await asyncio.to_thread(_transcribe, pcm)
    if not text:
        raise SpeechError("I couldn't make out any words")
    return text
