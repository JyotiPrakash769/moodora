"""Mood interpretation through a small local model served by Ollama (spec §12.2, stage 1)."""
import json
import os

import httpx
from pydantic import ValidationError

from .schema import MoodInterpretation

OLLAMA_URL = os.getenv("OLLAMA_URL", "http://localhost:11434")
MODEL = os.getenv("VIBEAI_MODEL", "qwen2.5:3b-instruct")

SYSTEM = """You are VibeAI, the interpretation step of an entertainment recommender.
Convert the user's message into JSON with exactly these keys:
current_mood, desired_mood, content_type (movie|series|drama|anime|documentary|any), genres (list),
countries (ISO-3166 alpha-2 list), languages (ISO-639-1 list), intensity (low|moderate|high|null),
ending (happy|bittersweet|tragic|ambiguous|any), avoid (list), spoilers (bool), clarification (string|null).
Rules: current_mood is how they feel now; desired_mood is how they want to feel afterwards — never assume
they are the same, and never assume a sad person wants something cheerful. Use null when not stated.
Only set clarification if the request is too vague to recommend anything. Do not diagnose anyone.
Output JSON only."""


async def interpret(text: str, timeout: float = 30.0) -> MoodInterpretation | None:
    """Returns None when the model is unavailable or answers with something unusable."""
    payload = {
        "model": MODEL,
        "format": "json",
        "stream": False,
        "options": {"temperature": 0.1},
        "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": text}],
    }
    try:
        async with httpx.AsyncClient(timeout=timeout) as client:
            r = await client.post(f"{OLLAMA_URL}/api/chat", json=payload)
            r.raise_for_status()
            data = json.loads(r.json()["message"]["content"])
        return MoodInterpretation.model_validate({**data, "engine": "llm"})
    except (httpx.HTTPError, KeyError, json.JSONDecodeError, ValidationError):
        return None


async def available() -> bool:
    try:
        async with httpx.AsyncClient(timeout=2.0) as client:
            r = await client.get(f"{OLLAMA_URL}/api/tags")
            return r.status_code == 200
    except httpx.HTTPError:
        return False
