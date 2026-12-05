"""Deterministic fallback interpreter.

Used when no local model is reachable, so VibeAI degrades gracefully instead of failing.
It is intentionally conservative: it only fills fields it is confident about.
"""
import re

from .schema import MoodInterpretation

CURRENT = {
    "lonely": ["lonely", "alone", "isolated"],
    "sad": ["sad", "down", "terrible day", "bad day", "heartbroken", "upset"],
    "stressed": ["stressed", "anxious", "overwhelmed", "tired", "exhausted"],
    "bored": ["bored"],
    "happy": ["happy", "great day", "excited"],
}
DESIRED = {
    "comforted": ["comfort", "cosy", "cozy", "warm", "wholesome"],
    "hopeful": ["hope", "believe in love", "uplifting"],
    "motivated": ["motivat", "inspir"],
    "devastated": ["devastat", "cry", "tearjerker", "emotionally heavy"],
    "thrilled": ["suspense", "thrill", "edge of my seat", "unpredictable"],
    "nostalgic": ["nostalg", "as a child", "childhood"],
    "amused": ["laugh", "funny", "light-hearted", "lighthearted"],
}
GENRES = {
    "romance": ["romantic", "romance", "love"],
    "comedy": ["comedy", "funny", "laugh"],
    "thriller": ["thriller", "suspense"],
    "horror": ["horror", "scary"],
    "sci-fi": ["sci-fi", "science fiction", "space"],
    "animation": ["animated", "animation"],
    "drama": [" drama"],
}
COUNTRIES = {"KR": ["korean"], "JP": ["japanese"], "IN": ["indian", "bollywood", "hindi", "odia", "tamil", "telugu"],
             "CN": ["chinese"], "TH": ["thai"], "TR": ["turkish"], "FR": ["french"], "ES": ["spanish"]}
AVOID = {"depressing": ["not depressing", "nothing depressing", "don't want something depressing",
                        "dont want something depressing", "nothing sad"],
         "violence": ["no violence", "not violent"],
         "horror": ["not scary", "nothing scary"]}


def _match(text: str, table: dict[str, list[str]]) -> list[str]:
    return [k for k, words in table.items() if any(w in text for w in words)]


def interpret(raw: str) -> MoodInterpretation:
    text = " " + re.sub(r"\s+", " ", raw.lower()) + " "
    avoid = _match(text, AVOID)
    # Strip negated phrases before positive matching so "not depressing" doesn't read as "devastated".
    positive = text
    for k in avoid:
        for phrase in AVOID[k]:
            positive = positive.replace(phrase, " ")

    # "a happy ending" describes the film, not the person.
    current = _match(re.sub(r"(happy|sad) ending", " ", positive), CURRENT)
    desired = _match(positive, DESIRED)
    content_type = "any"
    if re.search(r"\b(movie|film)\b", positive):
        content_type = "movie"
    elif re.search(r"\b(k-?drama|c-?drama|drama series)\b", positive):
        content_type = "drama"
    elif re.search(r"\b(series|show)\b", positive):
        content_type = "series"
    elif "anime" in positive:
        content_type = "anime"

    ending = "any"
    if "happy ending" in positive:
        ending = "happy"
    elif "unpredictable ending" in positive or "twist" in positive:
        ending = "ambiguous"
    elif "depressing" in avoid:
        ending = "happy"

    intensity = None
    if re.search(r"light-?hearted|light|easy watch|easygoing|chill|cosy|cozy|gentle|nothing heavy", positive):
        intensity = "low"
    elif desired and desired[0] in ("devastated", "thrilled"):
        intensity = "high"
    elif desired and desired[0] in ("comforted", "amused", "hopeful"):
        intensity = "low" if "depressing" in avoid else "moderate"

    result = MoodInterpretation(
        current_mood=current[0] if current else None,
        desired_mood=desired[0] if desired else None,
        content_type=content_type,
        genres=_match(positive, GENRES),
        countries=_match(positive, COUNTRIES),
        intensity=intensity,
        ending=ending,
        avoid=avoid,
        engine="rules",
    )
    if not (result.desired_mood or result.genres or result.current_mood):
        result.clarification = "How would you like to feel by the end — comforted, thrilled, moved, or something else?"
    return result
