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


_NUMBER_WORDS = {"one": 1, "an": 1, "a": 1, "two": 2, "three": 3, "half an": 0.5, "an hour and a half": 1.5}
_HIDDEN = re.compile(r"hidden gem|underrated|under-?the-?radar|lesser[- ]known|little[- ]known|not (?:too )?(?:mainstream|popular)"
                     r"|nobody(?:'s| has) (?:seen|heard)|something obscure|off the beaten")


def max_minutes(text: str) -> int | None:
    """The time someone has, from explicit phrases only: "90 minutes", "under 2 hours", "an hour and a half"."""
    t = text.lower()
    if re.search(r"an hour and a half|1\.5 ?h(?:ou)?rs?", t):
        return 90
    if re.search(r"half an hour", t):
        return 30
    m = re.search(r"(\d{2,3}) ?(?:min(?:ute)?s?|m)\b", t)
    if m:
        return max(10, min(600, int(m.group(1))))
    m = re.search(r"\b(\d(?:\.\d)?|one|two|three|an|a) ?(?:hours?|hrs?|h)\b", t)
    if m and re.search(r"\b(have|got|only|under|less than|within|max|at most|spare|fit|before)\b", t):
        v = m.group(1)
        hours = float(v) if v[0].isdigit() else _NUMBER_WORDS[v]
        return int(hours * 60)
    if re.search(r"\b(something short|quick watch|short film|short one|not too long|nothing long)\b", t):
        return 100
    return None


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
    elif re.search(r"\b(series|tv|shows?)\b(?! (?:me|us)\b)", positive):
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
    if re.search(r"light-?hearted|\blight\b|easy watch|easygoing|chill|cosy|cozy|gentle|nothing heavy", positive):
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
        max_minutes=max_minutes(raw),
        hidden_gems=bool(_HIDDEN.search(text)),
        engine="rules",
    )
    if not (result.desired_mood or result.genres or result.current_mood):
        result.clarification = "How would you like to feel by the end — comforted, thrilled, moved, or something else?"
    return result
