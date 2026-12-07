"""Making the small model's answers usable, and combining them with the rule-based reading."""
import re
from .schema import MoodInterpretation

LISTS = ("genres", "countries", "languages", "avoid")
CONTENT = {"movie", "series", "drama", "anime", "documentary", "any"}
CONTENT_ALIASES = {"film": "movie", "movies": "movie", "tv": "series", "show": "series", "tv series": "series",
                   "k-drama": "drama", "kdrama": "drama", "documentaries": "documentary"}
ENDINGS = {"happy", "bittersweet", "tragic", "ambiguous", "any"}
ENDING_ALIASES = {"positive": "happy", "uplifting": "happy", "hopeful": "happy", "sad": "tragic", "negative": "tragic",
                  "open": "ambiguous", "open-ended": "ambiguous", "unpredictable": "ambiguous", "twist": "ambiguous"}
INTENSITY_ALIASES = {"medium": "moderate", "mild": "low", "light": "low", "gentle": "low", "intense": "high", "strong": "high"}


def normalise(d: dict) -> dict:
    """Small models write null for empty lists, a bare string for a list, or near-synonyms for enum values."""
    out = dict(d)
    for k in LISTS:
        v = out.get(k)
        if v is None:
            out[k] = []
        elif isinstance(v, str):
            out[k] = [v] if v.strip() else []
        elif isinstance(v, list):
            out[k] = [str(x).strip() for x in v if x is not None and str(x).strip()]
    ct = str(out.get("content_type") or "any").lower().strip()
    out["content_type"] = ct if ct in CONTENT else CONTENT_ALIASES.get(ct, "any")
    en = str(out.get("ending") or "any").lower().strip()
    out["ending"] = en if en in ENDINGS else ENDING_ALIASES.get(en, "any")
    it = out.get("intensity")
    if it is not None:
        it = str(it).lower().strip()
        out["intensity"] = it if it in ("low", "moderate", "high") else INTENSITY_ALIASES.get(it)
    for k in ("current_mood", "desired_mood", "clarification"):
        if isinstance(out.get(k), str) and out[k].strip().lower() in ("", "null", "none", "n/a", "unknown", "neutral", "not stated"):
            out[k] = None
    out["countries"] = [c.upper() for c in out["countries"] if len(c) == 2]
    out["languages"] = [l.lower() for l in out["languages"] if 2 <= len(l) <= 3]
    if not isinstance(out.get("spoilers"), bool):
        out["spoilers"] = False
    return out


# Words that ground a country or language in what the person wrote. A code the model produces without
# one of these in the text is treated as a guess and dropped: hard filters must come from the person.
COUNTRY_WORDS = {
    "KR": ["korea"], "JP": ["japan", "anime"], "IN": ["india", "bollywood", "tollywood", "hindi", "odia", "tamil",
    "telugu", "malayalam", "kannada", "bengali", "marathi", "punjabi"], "CN": ["china", "chinese", "c-drama", "cdrama"],
    "TH": ["thai"], "TR": ["turk"], "FR": ["france", "french"], "ES": ["spain", "spanish"], "US": ["america", "usa",
    "hollywood", "u.s."], "GB": ["brit", "uk", "england", "english film", "scotland"], "MX": ["mexic"], "BR": ["brazil"],
    "DE": ["german"], "IT": ["ital"], "IR": ["iran", "persian"], "NG": ["nigeria", "nollywood"], "EG": ["egypt"],
    "PH": ["filipin", "philippin"], "ID": ["indonesia"], "AR": ["argentin"], "TW": ["taiwan"], "HK": ["hong kong"],
    "CA": ["canad"], "AU": ["austral"], "SE": ["swed"], "DK": ["danish", "denmark"], "NO": ["norw"],
}
LANGUAGE_WORDS = {
    "ko": ["korean"], "ja": ["japanese"], "hi": ["hindi", "bollywood"], "or": ["odia", "oriya", "ollywood"],
    "ta": ["tamil"], "te": ["telugu", "tollywood"], "ml": ["malayalam", "mollywood"], "kn": ["kannada"],
    "bn": ["bengali", "bangla"], "mr": ["marathi"], "pa": ["punjabi"], "zh": ["chinese", "mandarin", "cantonese"],
    "th": ["thai"], "tr": ["turkish"], "fr": ["french"], "es": ["spanish"], "de": ["german"], "it": ["italian"],
    "pt": ["portuguese"], "fa": ["persian", "farsi"], "ar": ["arabic"], "en": ["english"],
}
FORMAT_WORDS = {"movie": ["movie", "film"], "series": ["series", "show", "season"], "drama": ["drama"],
                "anime": ["anime"], "documentary": ["documentar", "docu"]}


# Words that say the person doesn't want something. Without one, nothing was asked to be avoided.
NEGATIONS = re.compile(r"\b(no|not|nothing|none|without|avoid|don'?t|never|hate|skip|rather not|too|less|stay away)\b")
# What people say, for what models write in "avoid".
AVOID_WORDS = {
    "horror": ["scar", "fright", "creep", "horror", "spook", "terrif"],
    "violence": ["violen", "gore", "blood", "brutal", "gory"], "violent": ["violen", "gore", "blood", "brutal", "gory"],
    "gore": ["gore", "gory", "blood"],
    "depressing": ["depress", "sad", "heavy", "dark", "bleak", "cry", "tear"], "sad": ["sad", "depress", "cry", "tear", "bleak"],
    "dark": ["dark", "bleak", "grim"], "intense": ["intense", "stress", "heavy"], "slow": ["slow", "boring", "drag"],
}


def ground_avoid(avoid: list[str], text: str) -> list[str]:
    """
    Small models like to list everything a mood "wouldn't want" ("cosy" → avoid comedy, romance, action…). Keep only
    what the person said no to. Text without Latin letters is left alone, since the cues below are English.
    """
    if not re.search(r"[a-z]", text):
        return avoid[:3]
    if not NEGATIONS.search(text):
        return []
    kept = [a for a in avoid
            if a.lower()[:4] in text or any(w in text for w in AVOID_WORDS.get(a.lower(), []))]
    return kept


def _grounded(code: str, table: dict[str, list[str]], text: str) -> bool:
    return any(w in text for w in table.get(code, []))


def ground(model: MoodInterpretation, text: str) -> MoodInterpretation:
    """Drops hard constraints the person never mentioned (small models like to add a country or a format)."""
    t = text.lower()
    genres = [g for g in model.genres if g.lower()[:5] in t]
    formats = re.sub(r"\bshow (?:me|us)\b", " ", t)   # "show me something" asks for anything, not a TV show
    return model.model_copy(update={
        "countries": [c for c in model.countries if _grounded(c, COUNTRY_WORDS, t)],
        "languages": [l for l in model.languages if _grounded(l, LANGUAGE_WORDS, t)],
        "content_type": model.content_type if model.content_type == "any"
        or any(w in formats for w in FORMAT_WORDS.get(model.content_type, [])) else "any",
        # Genres are a soft signal, but an invented one still skews results: keep those the text supports.
        "genres": genres,
        "avoid": ground_avoid(model.avoid, t),
    })


def combine(model: MoodInterpretation, rules: MoodInterpretation, text: str = "") -> MoodInterpretation:
    if text:
        model = ground(model, text)
    """The model reads nuance; the rules never miss an explicit "nothing depressing". Keep both."""
    def union(a: list[str], b: list[str]) -> list[str]:
        return list(dict.fromkeys([*a, *b]))

    merged = model.model_copy(update={
        "avoid": union(model.avoid, rules.avoid),
        "genres": union(model.genres, rules.genres),
        "countries": union(model.countries, rules.countries),
        "current_mood": model.current_mood or rules.current_mood,
        "desired_mood": model.desired_mood or rules.desired_mood,
        "content_type": model.content_type if model.content_type != "any" else rules.content_type,
        "ending": model.ending if model.ending != "any" else rules.ending,
        # Words like "light-hearted" are explicit; the small model tends to call everything high intensity.
        "intensity": rules.intensity or model.intensity,
        # Explicit words only: the model must not invent a time limit or a hidden-gems wish.
        "max_minutes": rules.max_minutes,
        "hidden_gems": rules.hidden_gems,
    })
    # Asked to avoid something depressing, a tragic ending can't be what they want.
    if "depressing" in merged.avoid and merged.ending == "tragic":
        merged.ending = "happy"
    # Only ask a question when neither reading found anything to go on.
    if merged.clarification and (merged.desired_mood or merged.genres or merged.content_type != "any"):
        merged.clarification = None
    # Some models use the field for notes to themselves; only a question is ever shown to the person.
    if merged.clarification and not merged.clarification.rstrip().endswith("?"):
        merged.clarification = rules.clarification
    return merged
