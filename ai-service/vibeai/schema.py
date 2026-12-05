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
    clarification: str | None = Field(
        default=None, description="One short question, only when the request is too vague to act on."
    )
    engine: Literal["llm", "rules"] = "rules"
