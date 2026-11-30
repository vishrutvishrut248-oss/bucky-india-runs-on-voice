import unittest

import intent_engine
from intent_engine import BuckyOfflineIntentEngine


def fresh_engine(name: str = "Bucky") -> BuckyOfflineIntentEngine:
    engine = BuckyOfflineIntentEngine(companion_name=name)
    engine.train()
    return engine


class TestRenameIsolation(unittest.TestCase):
    def test_normalizer_only_replaces_current_name(self):
        engine = fresh_engine()
        engine.set_companion_name("Zoro")
        self.assertEqual(engine._normalize_text("bucky zoro emergency"), "bucky __wake__ emergency")

    def test_old_name_is_an_ordinary_word_again_after_rename(self):
        engine = fresh_engine()
        engine.set_companion_name("Koko")
        engine.set_companion_name("Bucky")
        self.assertIn("koko", engine._normalize_text("koko ke saath bhai kaisa hai").split())

    def test_renaming_to_ordinary_word_does_not_poison_later_names(self):
        engine = fresh_engine()
        engine.set_companion_name("Hai")
        engine.set_companion_name("Bucky")
        res = engine.predict("emergency hai siren bajao")
        self.assertIn("hai", res["normalized_input"].split())
        self.assertEqual(res["intent"], "EMERGENCY_ALERT")

    def test_set_companion_name_trims_whitespace(self):
        engine = fresh_engine()
        engine.set_companion_name("  Zoro ")
        self.assertEqual(engine.companion_name, "Zoro")

    def test_set_companion_name_rejects_blocked_names_and_keeps_old_one(self):
        engine = fresh_engine()
        with self.assertRaises(ValueError):
            engine.set_companion_name("Emergency")
        self.assertEqual(engine.companion_name, "Bucky")

    def test_weak_common_word_name_still_routes_basic_intents(self):
        engine = fresh_engine()
        engine.set_companion_name("Bhai")
        self.assertEqual(engine.predict("Bhai Emergency")["intent"], "EMERGENCY_ALERT")
        self.assertEqual(engine.predict("Bhai kaisa hai")["intent"], "CASUAL_DOST_CHAT")


class TestValidateCompanionName(unittest.TestCase):
    def test_default_and_preset_names_are_great(self):
        for name in ["Bucky", "Zoro", "Koko", "Chiku"]:
            r = intent_engine.validate_companion_name(name)
            self.assertTrue(r["ok"], name)
            self.assertEqual(r["level"], "great", name)

    def test_intent_keywords_are_blocked(self):
        for name in ["Emergency", "sos", "Help", "Bachao", "Reel", "Instagram", "Siren", "cancel"]:
            r = intent_engine.validate_companion_name(name)
            self.assertFalse(r["ok"], name)
            self.assertEqual(r["level"], "blocked", name)

    def test_bad_length_or_characters_are_blocked(self):
        for name in ["", "   ", "B", "Ai", "Abcdefghijklmnop", "1234", "Buc#ky"]:
            r = intent_engine.validate_companion_name(name)
            self.assertFalse(r["ok"], repr(name))
            self.assertEqual(r["level"], "blocked", repr(name))

    def test_common_words_are_allowed_but_weak(self):
        for name in ["Bhai", "Dost", "Yaar"]:
            r = intent_engine.validate_companion_name(name)
            self.assertTrue(r["ok"], name)
            self.assertEqual(r["level"], "weak", name)

    def test_two_word_names_ok_three_word_names_blocked(self):
        self.assertTrue(intent_engine.validate_companion_name("Oye Bucky")["ok"])
        self.assertFalse(intent_engine.validate_companion_name("Oye Mere Bucky")["ok"])

    def test_every_result_carries_a_score_and_reasons(self):
        r = intent_engine.validate_companion_name("Emergency")
        self.assertEqual(r["score"], 0)
        self.assertTrue(r["reasons"])


if __name__ == "__main__":
    unittest.main()
