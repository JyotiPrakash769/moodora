from vibeai.guard import acceptable, mix_up


def test_feel_only_explanation_passes():
    assert acceptable("A gentle, hopeful story about connection that stays light even when it turns tender.", "Premalu")


def test_spoilers_are_rejected():
    assert not acceptable("A sweet romance where the couple finally marries after years apart.", "X")
    assert not acceptable("The twist reveals that the father was behind everything all along.", "X")
    assert not acceptable("Heartbreaking from the moment the hero dies in the second act onwards.", "X")


def test_no_diagnosis():
    assert not acceptable("Good for anyone dealing with depression who needs a lift tonight.", "X")


def test_naming_the_title_is_fine():
    assert acceptable("Experience the sunny side of love with Premalu's funny, heartwarming romance.", "Premalu")


def test_length_bounds():
    assert not acceptable("Nice.", "X")
    assert not acceptable("warm " * 80, "X")


def test_note_about_another_title_is_a_mix_up():
    titles = ["El problema final", "The Endgame"]
    assert mix_up("The Endgame feels thrillingly suspenseful.", "El problema final", titles)
    assert mix_up("The Endgame feels thrillingly suspenseful.", "The Endgame", titles) is None
