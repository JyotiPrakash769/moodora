from vibeai.merge import combine, ground, normalise
from vibeai.rules import interpret as by_rules
from vibeai.schema import MoodInterpretation


def test_nulls_and_synonyms_become_valid():
    raw = {"current_mood": "lonely", "desired_mood": "hopeful", "content_type": "film", "genres": ["romantic"],
           "countries": None, "languages": None, "intensity": "medium", "ending": "positive", "avoid": None,
           "spoilers": None, "clarification": "null"}
    m = MoodInterpretation.model_validate({**normalise(raw), "engine": "llm"})
    assert (m.content_type, m.intensity, m.ending, m.avoid, m.clarification) == ("movie", "moderate", "happy", [], None)


def test_rules_fill_what_the_model_missed():
    text = "I'm lonely and want a hopeful romantic movie, nothing depressing"
    model = MoodInterpretation(current_mood="lonely", desired_mood="hopeful", content_type="movie",
                               genres=["romantic"], ending="tragic", engine="llm")
    m = combine(model, by_rules(text))
    assert "depressing" in m.avoid
    assert m.ending == "happy"
    assert m.engine == "llm"


def test_no_question_when_there_is_enough_to_go_on():
    model = MoodInterpretation(desired_mood="thrilled", clarification="What country?", engine="llm")
    assert combine(model, by_rules("something thrilling")).clarification is None


def test_light_hearted_means_low_intensity_and_neutral_is_no_mood():
    model = MoodInterpretation.model_validate({**normalise({"current_mood": "neutral", "intensity": "high",
                                                            "genres": ["comedy"]}), "engine": "llm"})
    m = combine(model, by_rules("A light-hearted Korean drama with a happy ending."))
    assert m.intensity == "low"
    assert m.current_mood is None


def test_invented_constraints_are_dropped():
    text = "I had a terrible day. I want something comforting."
    model = MoodInterpretation(current_mood="sad", desired_mood="comfortable", content_type="movie",
                               genres=["drama", "romance"], countries=["GB"], ending="happy", engine="llm")
    m = combine(model, by_rules(text), text)
    assert (m.countries, m.content_type, m.genres) == ([], "any", [])
    assert m.desired_mood == "comfortable"


def test_mentioned_constraints_stay():
    text = "A light-hearted Korean drama, something romantic"
    model = MoodInterpretation(content_type="drama", genres=["romance", "comedy"], countries=["KR"],
                               languages=["ko"], engine="llm")
    m = combine(model, by_rules(text), text)
    assert m.countries == ["KR"] and m.languages == ["ko"] and m.content_type == "drama"
    assert "romance" in m.genres and "comedy" not in m.genres


def test_show_me_is_not_a_tv_show():
    from vibeai.rules import interpret as by_rules
    text = "Show me some underrated gems that feel hopeful"
    invented = MoodInterpretation(desired_mood="hopeful", content_type="series", engine="llm")
    assert ground(invented, text).content_type == "any"
    assert by_rules(text).content_type == "any"
    assert by_rules("a funny show to unwind").content_type == "series"


def test_notes_in_clarification_are_never_shown():
    text = "hmm, not sure"
    model = MoodInterpretation(clarification="User gave nothing to go on; leaving fields null.", engine="llm")
    m = combine(model, by_rules(text), text)
    assert m.clarification and m.clarification.endswith("?")
    assert "User" not in m.clarification


def test_only_what_the_person_said_no_to_is_avoided():
    # "Cosy" is not a list of everything a cosy evening excludes.
    text = "Long week. I want something cosy and warm."
    model = MoodInterpretation(desired_mood="cosy", avoid=["dark", "horror", "comedy", "romance", "action"], engine="llm")
    assert combine(model, by_rules(text), text).avoid == []

    text = "I want to laugh, but nothing silly or scary"
    model = MoodInterpretation(desired_mood="amused", avoid=["silly", "horror", "romance"], engine="llm")
    assert combine(model, by_rules(text), text).avoid == ["silly", "horror"]

    # Not English: the English cues don't apply, so a short list is kept.
    text = "आज कुछ डरावना नहीं"
    model = MoodInterpretation(avoid=["horror", "violence", "gore", "sad"], engine="llm")
    assert combine(model, by_rules(text), text).avoid == ["horror", "violence", "gore"]
