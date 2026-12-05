import io
import wave

import numpy as np
import pytest

from vibeai import speech


def wav(samples: np.ndarray, rate=16_000, channels=1) -> bytes:
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(channels); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes((np.clip(samples, -1, 1) * 32767).astype("<i2").tobytes())
    return buf.getvalue()


def test_resamples_and_downmixes_to_16k_mono():
    tone = np.sin(np.linspace(0, 2000, 48_000 * 2)).astype(np.float32) * 0.3  # 1 s stereo at 48 kHz
    pcm = speech.decode_wav(wav(tone, rate=48_000, channels=2))
    assert len(pcm) == 16_000 and pcm.dtype == np.float32


def test_rejects_long_or_odd_audio():
    with pytest.raises(speech.SpeechError, match="30 seconds"):
        speech.decode_wav(wav(np.zeros(16_000 * 31)))
    with pytest.raises(speech.SpeechError, match="WAV"):
        speech.decode_wav(b"not audio at all")


def test_silence_never_reaches_the_model():
    with pytest.raises(speech.SpeechError, match="hear anything"):
        speech._transcribe(np.zeros(16_000 * 2, dtype=np.float32))


def test_strips_whisper_noise_and_hallucinations():
    assert speech.clean(" [BLANK_AUDIO] I want something  hopeful (music) ") == "I want something hopeful"
    assert speech.clean("Thank you.") == ""
