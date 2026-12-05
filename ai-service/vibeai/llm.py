"""Mood interpretation through a small local model served by Ollama (spec §12.2, stage 1)."""
import json
import logging
import os
from collections import Counter

import httpx
from pydantic import ValidationError

from . import guard, merge
from .schema import EMOTIONS, MoodInterpretation, TitleFacts

OLLAMA_URL = os.getenv("OLLAMA_URL", "http://localhost:11434")
log = logging.getLogger("uvicorn.error")
MODEL = os.getenv("VIBEAI_MODEL", "qwen2.5:3b-instruct")
EMBED_MODEL = os.getenv("VIBEAI_EMBED_MODEL", "paraphrase-multilingual")
# Loading a model takes tens of seconds on a laptop GPU; keep both warm between requests.
KEEP_ALIVE = os.getenv("VIBEAI_KEEP_ALIVE", "30m")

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
        return MoodInterpretation.model_validate({**merge.normalise(data), "engine": "llm"})
    except (httpx.HTTPError, KeyError, json.JSONDecodeError, ValidationError):
        return None


async def _chat(system: str, user: str, timeout: float, temperature: float, max_tokens: int) -> dict | None:
    payload = {
        "model": MODEL,
        "format": "json",
        "stream": False,
        "keep_alive": KEEP_ALIVE,
        "options": {"temperature": temperature, "num_predict": max_tokens},
        "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}],
    }
    try:
        async with httpx.AsyncClient(timeout=timeout) as client:
            r = await client.post(f"{OLLAMA_URL}/api/chat", json=payload)
            r.raise_for_status()
            data = json.loads(r.json()["message"]["content"])
        return data if isinstance(data, dict) else None
    except (httpx.HTTPError, KeyError, json.JSONDecodeError):
        return None


# ---------------------------------------------------------------- embeddings (spec §12.2, stage 3)

async def embed(texts: list[str], timeout: float = 90.0) -> list[list[float]] | None:
    try:
        async with httpx.AsyncClient(timeout=timeout) as client:
            r = await client.post(f"{OLLAMA_URL}/api/embed", json={"model": EMBED_MODEL, "input": texts, "keep_alive": KEEP_ALIVE})
            r.raise_for_status()
            vectors = r.json()["embeddings"]
        return vectors if len(vectors) == len(texts) else None
    except (httpx.HTTPError, KeyError, json.JSONDecodeError):
        return None


# ---------------------------------------------------------------- emotional profiles (spec §5.1, stage 2)

PROFILE_SYSTEM = f"""You rate the emotional character of a film or series for a recommender.
Return JSON with exactly these integer keys, each 0-10: {", ".join(EMOTIONS)}.
Scale: 0 = absent, 3 = a little, 5 = noticeable, 7 = strong, 10 = defining.
pacing: 0 = very slow and contemplative, 10 = relentless. complexity: 0 = simple, 10 = demanding.
heaviness = how emotionally draining it is. intensity = overall emotional force.
Judge the overall viewing experience from the facts given and the title's general reputation.
Be calibrated: most titles score 0-3 on most keys. Output JSON only."""


def _facts(t: TitleFacts) -> str:
    parts = [f"Title: {t.title}" + (f" ({t.year})" if t.year else ""), f"Format: {t.type}"]
    if t.genres:
        parts.append("Genres: " + ", ".join(t.genres))
    if t.synopsis:
        parts.append("Synopsis: " + t.synopsis)
    return "\n".join(parts)


async def profile(t: TitleFacts, timeout: float = 60.0) -> dict[str, int] | None:
    data = await _chat(PROFILE_SYSTEM, _facts(t), timeout, temperature=0.1, max_tokens=220)
    if not data:
        return None
    scores = {}
    for k in EMOTIONS:
        v = data.get(k)
        if isinstance(v, (int, float)) and not isinstance(v, bool):
            scores[k] = max(0, min(10, round(v)))
    # A partial answer is still useful (the backend fills gaps from its rule-based profile), an empty one isn't.
    return scores if len(scores) >= len(EMOTIONS) // 2 else None


# ---------------------------------------------------------------- explanations (spec §4.4)

EXPLAIN_SYSTEM = """You write one-sentence recommendation notes for a film and series app.
For each title, say in under 22 words why its feel suits what the person wants.
Describe tone and mood only. Use only the facts given: never invent characters, events or relationships,
never hint at how the story ends, no twists, no plot beyond the synopsis' opening situation.
Do not repeat the title. Do not diagnose or mention mental health. Warm, plain English.
Return JSON: {"notes": {"<id>": "<sentence>", ...}} with one entry per id."""


async def explain(want: str, items: list[TitleFacts], timeout: float = 30.0) -> dict[str, str]:
    lines = [f"The person wants: {want}", ""]
    for t in items:
        lines.append(f"id: {t.id}\n{_facts(t)}" + (f"\nFeel: {', '.join(t.traits)}" if t.traits else ""))
        lines.append("")
    data = await _chat(EXPLAIN_SYSTEM, "\n".join(lines), timeout, temperature=0.3, max_tokens=45 * len(items) + 30)
    notes = (data or {}).get("notes")
    if not isinstance(notes, dict):
        return {}
    by_id = {t.id: t for t in items}
    out, rejected = {}, Counter()
    for k, v in notes.items():
        if k in by_id and isinstance(v, str):
            text = guard.clean(v)
            reason = guard.rejection(text) or guard.mix_up(text, by_id[k].title, [t.title for t in items])
            if reason:
                rejected[reason] += 1
            else:
                out[k] = text
    missing = len(items) - len(out) - sum(rejected.values())
    if rejected or missing:
        log.info("explain: %d of %d used; rejected %s; %d missing", len(out), len(items), dict(rejected), missing)
    return out


async def available() -> bool:
    try:
        async with httpx.AsyncClient(timeout=2.0) as client:
            r = await client.get(f"{OLLAMA_URL}/api/tags")
            return r.status_code == 200
    except httpx.HTTPError:
        return False
