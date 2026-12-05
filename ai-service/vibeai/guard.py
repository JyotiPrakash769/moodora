"""Spoiler and invention checks for generated explanations (spec §4.4).

A generated sentence is used only if it passes; otherwise the backend's own
template explanation stands. Rejecting a good sentence costs little, letting
a spoiler through costs the experience, so the rules are deliberately strict.
"""
import re

MAX_CHARS = 200

# Words that tend to reveal how a story turns out, or claim knowledge of its later events.
SPOILER = re.compile(
    r"\b(dies|died|death of|killed|kills|murdered|twist|turns out|reveal(?:s|ed)?|in the end|ending|ends with|"
    r"eventually|finally|by the end|climax|survives?|sacrific\w*|betray\w*|reunite[sd]?|marr(?:y|ies|ied)|"
    r"the killer|is actually|secretly)\b",
    re.IGNORECASE,
)
DIAGNOSIS = re.compile(r"\b(depression|anxiety disorder|diagnos\w*|therapy|mental illness)\b", re.IGNORECASE)


def rejection(text: str) -> str | None:
    """Why a sentence can't be used, or None if it can. Reasons are logged as counts, never with the text."""
    t = text.strip()
    if len(t) < 20:
        return "too short"
    if len(t) > MAX_CHARS:
        return "too long"
    if SPOILER.search(t):
        return "spoiler words"
    if DIAGNOSIS.search(t):
        return "health language"
    return None


def acceptable(text: str, title: str = "") -> bool:
    return rejection(text) is None


def clean(text: str) -> str:
    t = re.sub(r"\s+", " ", text).strip().strip('"').strip()
    return t


def mix_up(text: str, own_title: str, all_titles: list[str]) -> str | None:
    """Small models sometimes attach one title's note to another: a note naming a different title is rejected."""
    t = text.lower()
    for other in all_titles:
        o = other.lower()
        if len(o) > 3 and o != own_title.lower() and o not in own_title.lower() and o in t:
            return "names another title"
    return None
