from vibeai.rules import interpret


def test_lonely_romance_not_depressing():
    r = interpret("I am feeling lonely. I want a romantic movie, but I don't want something depressing. "
                  "Something that gives me hope.")
    assert r.current_mood == "lonely"
    assert r.desired_mood == "hopeful"
    assert r.content_type == "movie"
    assert "romance" in r.genres
    assert "depressing" in r.avoid
    assert r.ending == "happy"


def test_sad_user_can_want_sad_film():
    r = interpret("Give me something emotionally devastating.")
    assert r.desired_mood == "devastated"
    assert r.intensity == "high"


def test_vague_request_asks_once():
    assert interpret("hmm").clarification


def test_time_available_comes_only_from_explicit_words():
    from vibeai.rules import max_minutes
    assert max_minutes("I only have 90 minutes, something funny") == 90
    assert max_minutes("I've got an hour and a half") == 90
    assert max_minutes("under 2 hours please") == 120
    assert max_minutes("I have an hour before bed") == 60
    assert max_minutes("something short and sweet") == 100
    assert max_minutes("a two-hour epic would be great") is None   # a wish for length, not a limit
    assert max_minutes("I'm 25 and lonely") is None


def test_hidden_gems_wish():
    assert interpret("an underrated Korean thriller").hidden_gems
    assert interpret("some hidden gems that make me feel hopeful").hidden_gems
    assert not interpret("the most popular comedy right now").hidden_gems


def test_light_means_low_intensity():
    assert interpret("something light and funny").intensity == "low"
