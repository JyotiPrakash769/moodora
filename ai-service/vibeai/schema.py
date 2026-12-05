"""Structured interpretation of a mood request (spec §12.1, step 2)."""
from typing import Literal

from pydantic import BaseModel, Field

Intensity = Literal["low", "moderate", "high"]
Ending = Literal["happy", "bittersweet", "tragic", "ambiguous", "any"]


class InterpretRequest(BaseModel):
    text: str = Field(min_length=1, max_length=2000)


class MoodInterpretation(BaseModel):
    current_mood: str | None = None
    desired_mood: str | None = None
    content_type: Literal["movie", "series", "drama", "anime", "documentary", "any"] = "any"
    genres: list[str] = []
    countries: list[str] = []
    languages: list[str] = []
    intensity: Intensity | None = None
    ending: Ending = "any"
    avoid: list[str] = []
    spoilers: bool = False
    # Time-aware picks: the longest film (or episode) that fits, from explicit words like "I have 90 minutes".
    max_minutes: int | None = Field(default=None, ge=10, le=600)
    # "hidden gems", "underrated", "lesser-known": prefer titles fewer people have found.
    hidden_gems: bool = False
    clarification: str | None = Field(
        default=None, description="One short question, only when the request is too vague to act on."
    )
    engine: Literal["llm", "rules"] = "rules"


# ---------------------------------------------------------------- Phase 4: catalogue enrichment

EMOTIONS = (
    "comfort", "romance", "nostalgia", "hopefulness", "happiness", "humour", "sadness", "heaviness",
    "suspense", "fear", "excitement", "inspiration", "tension", "warmth", "melancholy", "intensity",
    "pacing", "complexity",
)


class EmbedRequest(BaseModel):
    texts: list[str] = Field(min_length=1, max_length=64)


class EmbedResponse(BaseModel):
    model: str
    dims: int
    vectors: list[list[float]]


class TitleFacts(BaseModel):
    """Everything VibeAI may say about a title. It must not add plot facts beyond these."""
    id: str
    title: str
    year: int | None = None
    type: str
    genres: list[str] = []
    synopsis: str | None = Field(default=None, max_length=4000)
    traits: list[str] = []  # emotional traits from the profile, e.g. ["warm", "hopeful"]


class ProfileResponse(BaseModel):
    scores: dict[str, int]
    model: str


class ExplainRequest(BaseModel):
    want: str = Field(max_length=300)  # short summary of what the person asked for, e.g. "hopeful romance"
    items: list[TitleFacts] = Field(min_length=1, max_length=10)


class ExplainResponse(BaseModel):
    explanations: dict[str, str]
    model: str
