from vibeai import llm
from vibeai.schema import TitleFacts


def test_facts_are_one_line_each():
    t = TitleFacts(id="1", title="Premalu", year=2024, type="movie", genres=["comedy", "romance"], synopsis="Two friends.")
    assert llm._facts(t).split("\n") == ["Title: Premalu (2024)", "Format: movie", "Genres: comedy, romance",
                                         "Synopsis: Two friends."]
