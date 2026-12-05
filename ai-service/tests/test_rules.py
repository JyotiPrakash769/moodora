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
